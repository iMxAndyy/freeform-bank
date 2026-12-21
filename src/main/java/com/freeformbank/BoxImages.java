package com.freeformbank;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;

/**
 * Loads the images people put behind their group boxes, from the plugin's folder
 * (.runelite/plugin-data/freeform-bank). Files are read in the background, never on the client thread.
 */
@Slf4j
@Singleton
class BoxImages
{
	/** Big images are shrunk on load: Java keeps every image fully decoded in memory */
	private static final int MAX_SIZE = 512;
	/** Animated GIFs keep every frame in memory, so they're shrunk further, and long ones keep only some frames */
	private static final int MAX_ANIMATION_SIZE = 256;
	private static final int MAX_ANIMATION_FRAMES = 60;
	/** Files bigger than this aren't read */
	private static final int MAX_FILE_BYTES = 20 * 1024 * 1024;
	/** Tried in turn when a file name is typed without its extension */
	private static final String[] EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".bmp"};

	private final ScheduledExecutorService executor;

	/** The plugin's folder, or null until it's been set up */
	@Getter
	@Nullable
	private volatile Filepath directory;

	/** Loaded images by file name. A file that couldn't be loaded maps to {@link #MISSING} */
	private final Map<String, BufferedImage> images = new ConcurrentHashMap<>();
	private final Map<String, Boolean> loading = new ConcurrentHashMap<>();
	/** Animated GIFs by file name: {@link #images} holds their first frame */
	private final Map<String, BoxAnimation> animations = new ConcurrentHashMap<>();
	private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

	@Inject
	BoxImages(ScheduledExecutorService executor)
	{
		this.executor = executor;
	}

	void setDirectory(@Nullable Filepath directory)
	{
		this.directory = directory;
		clear();
	}

	void clear()
	{
		images.clear();
		animations.clear();
		loading.clear();
	}

	/**
	 * @return the image, or null if it isn't loaded (yet), in which case loading is started
	 */
	@Nullable
	BufferedImage get(String name)
	{
		BufferedImage img = images.get(name);
		if (img == null)
		{
			load(name, null);
			return null;
		}
		BoxAnimation animation = animations.get(name);
		if (animation != null)
		{
			// Animations play in step with the clock, so every box showing the same GIF shows the same frame
			return animation.frameAt(System.currentTimeMillis());
		}
		return img == MISSING ? null : img;
	}

	/**
	 * Load (or reload) an image, then report whether it worked.
	 *
	 * @param done called on a background thread with the file name actually found (e.g. with ".png" added) and
	 *             null, or with null and an error message
	 */
	void load(String name, @Nullable BiConsumer<String, String> done)
	{
		if (done == null && loading.putIfAbsent(name, true) != null)
		{
			return;
		}

		executor.execute(() ->
		{
			String error = null;
			String found = null;
			try
			{
				found = resolve(name);
				BoxAnimation animation = readAnimation(found);
				BufferedImage img = animation != null ? animation.frameAt(0) : read(found);
				if (animation != null)
				{
					animations.put(name, animation);
					animations.put(found, animation);
				}
				else
				{
					animations.remove(name);
					animations.remove(found);
				}
				images.put(name, img);
				images.put(found, img);
			}
			catch (IOException | IllegalArgumentException e)
			{
				log.debug("Couldn't load box image {}", name, e);
				images.put(name, MISSING);
				error = e.getMessage();
			}
			finally
			{
				loading.remove(name);
			}
			if (done != null)
			{
				done.accept(found, error);
			}
		});
	}

	/**
	 * @return the name of the file in the plugin's folder: the name as typed, or with an image extension added
	 */
	private String resolve(String name) throws IOException
	{
		Filepath dir = directory;
		if (dir == null)
		{
			throw new IOException("the plugin's folder isn't ready");
		}

		// joinSegment refuses anything that isn't a plain file name inside the folder
		if (dir.joinSegment(name).isFile())
		{
			return name;
		}
		for (String ext : EXTENSIONS)
		{
			if (dir.joinSegment(name + ext).isFile())
			{
				return name + ext;
			}
		}
		throw new IOException("there's no file called " + name + " in " + dir);
	}

	/**
	 * @return the file as an animation if it's an animated GIF, otherwise null
	 */
	@Nullable
	private BoxAnimation readAnimation(String name) throws IOException
	{
		if (!name.toLowerCase().endsWith(".gif"))
		{
			return null;
		}
		Filepath dir = directory;
		if (dir == null)
		{
			throw new IOException("the plugin's folder isn't ready");
		}
		Filepath file = dir.joinSegment(name);
		if (file.size() > MAX_FILE_BYTES)
		{
			throw new IOException(name + " is too big (over 20 MB)");
		}
		try (InputStream in = file.openInputStream();
			ImageInputStream stream = new MemoryCacheImageInputStream(in))
		{
			BoxAnimation animation = BoxAnimation.read(stream, MAX_ANIMATION_SIZE, MAX_ANIMATION_FRAMES);
			if (animation != null)
			{
				log.debug("Loaded animated box image {}: {} frames, {} ms", name, animation.frameCount(), animation.duration());
			}
			return animation;
		}
	}

	/**
	 * Read a still image, from memory so no temporary files are made. (ImageIO closes the stream itself, so it mustn't
	 * be closed again here.)
	 */
	@Nullable
	static BufferedImage readStill(InputStream in) throws IOException
	{
		return ImageIO.read(new MemoryCacheImageInputStream(in));
	}

	private BufferedImage read(String name) throws IOException
	{
		Filepath dir = directory;
		if (dir == null)
		{
			throw new IOException("the plugin's folder isn't ready");
		}
		Filepath file = dir.joinSegment(name);

		BufferedImage img;
		try (InputStream in = file.openInputStream())
		{
			img = readStill(in);
		}
		if (img == null)
		{
			throw new IOException(name + " isn't an image (try a .png or .jpg)");
		}

		int largest = Math.max(img.getWidth(), img.getHeight());
		if (largest > MAX_SIZE)
		{
			float scale = (float) MAX_SIZE / largest;
			img = ImageUtil.resizeImage(img, Math.max(1, Math.round(img.getWidth() * scale)), Math.max(1, Math.round(img.getHeight() * scale)));
		}
		return img;
	}
}
