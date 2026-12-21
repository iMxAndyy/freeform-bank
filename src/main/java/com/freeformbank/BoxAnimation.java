package com.freeformbank;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/**
 * An animated GIF shown behind a group box: its frames, ready to draw, and how long each is shown.
 * <p>
 * GIF frames often hold only the part of the picture that changed, so each frame is drawn over the ones before it
 * (following the GIF's own rules for clearing between frames) to get the whole picture. Frames are shrunk to a
 * modest size, and very long animations keep only some of their frames, since every frame is held in memory
 * uncompressed. Pure image code, so it can be unit tested.
 */
final class BoxAnimation
{
	/** Frames shorter than this are shown for {@link #DEFAULT_DELAY_MS} instead, as browsers do */
	private static final int MIN_DELAY_MS = 20;
	private static final int DEFAULT_DELAY_MS = 100;

	private final BufferedImage[] frames;
	/** When each frame ends, from the start of the animation */
	private final long[] ends;

	private BoxAnimation(List<BufferedImage> frames, List<Integer> delays)
	{
		this.frames = frames.toArray(new BufferedImage[0]);
		this.ends = new long[delays.size()];
		long t = 0;
		for (int i = 0; i < ends.length; ++i)
		{
			t += delays.get(i);
			ends[i] = t;
		}
	}

	int frameCount()
	{
		return frames.length;
	}

	long duration()
	{
		return ends[ends.length - 1];
	}

	/**
	 * @return the frame to show at a moment in time (the animation loops)
	 */
	BufferedImage frameAt(long millis)
	{
		long t = Math.floorMod(millis, duration());
		for (int i = 0; i < ends.length; ++i)
		{
			if (t < ends[i])
			{
				return frames[i];
			}
		}
		return frames[frames.length - 1];
	}

	/**
	 * Read an animated GIF.
	 *
	 * @param in        the file, read entirely from memory (no temporary files)
	 * @param maxSize   frames are shrunk so their longest side is at most this
	 * @param maxFrames longer animations keep this many frames, spread evenly, each shown for longer
	 * @return the animation, or null if the GIF has only one frame (it's then shown as a still image)
	 */
	@Nullable
	static BoxAnimation read(ImageInputStream in, int maxSize, int maxFrames) throws IOException
	{
		Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
		if (!readers.hasNext())
		{
			return null;
		}
		ImageReader reader = readers.next();
		try
		{
			reader.setInput(in, false, false);
			int count = reader.getNumImages(true);
			if (count <= 1)
			{
				return null;
			}

			int width = 0;
			int height = 0;
			IIOMetadata stream = reader.getStreamMetadata();
			Node screen = stream == null ? null : child(stream.getAsTree(stream.getNativeMetadataFormatName()), "LogicalScreenDescriptor");
			if (screen != null)
			{
				width = intAttr(screen, "logicalScreenWidth", 0);
				height = intAttr(screen, "logicalScreenHeight", 0);
			}
			if (width <= 0 || height <= 0)
			{
				width = reader.getWidth(0);
				height = reader.getHeight(0);
			}

			double scale = Math.min(1.0, (double) maxSize / Math.max(width, height));
			int outW = Math.max(1, (int) Math.round(width * scale));
			int outH = Math.max(1, (int) Math.round(height * scale));
			// Which frames to keep, and the frame each kept one's time runs until
			int step = (count + maxFrames - 1) / maxFrames;

			BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
			List<BufferedImage> frames = new ArrayList<>();
			List<Integer> delays = new ArrayList<>();
			int delaySinceKept = 0;
			for (int i = 0; i < count; ++i)
			{
				BufferedImage raw = reader.read(i);
				Node root = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
				Node desc = child(root, "ImageDescriptor");
				Node control = child(root, "GraphicControlExtension");
				int x = desc == null ? 0 : intAttr(desc, "imageLeftPosition", 0);
				int y = desc == null ? 0 : intAttr(desc, "imageTopPosition", 0);
				int delay = control == null ? 0 : intAttr(control, "delayTime", 0) * 10;
				String disposal = control == null ? "none" : attr(control, "disposalMethod", "none");

				BufferedImage before = "restoreToPrevious".equals(disposal) ? copy(canvas) : null;
				Graphics2D g = canvas.createGraphics();
				g.drawImage(raw, x, y, null);
				g.dispose();

				delaySinceKept += delay < MIN_DELAY_MS ? DEFAULT_DELAY_MS : delay;
				if ((i + 1) % step == 0 || i == count - 1)
				{
					frames.add(scaled(canvas, outW, outH));
					delays.add(delaySinceKept);
					delaySinceKept = 0;
				}

				// Clear up after the frame, ready for the next
				if ("restoreToBackgroundColor".equals(disposal))
				{
					Graphics2D c = canvas.createGraphics();
					c.setComposite(AlphaComposite.Clear);
					c.fillRect(x, y, raw.getWidth(), raw.getHeight());
					c.dispose();
				}
				else if (before != null)
				{
					canvas = before;
				}
			}
			return new BoxAnimation(frames, delays);
		}
		finally
		{
			reader.dispose();
		}
	}

	private static BufferedImage copy(BufferedImage img)
	{
		BufferedImage c = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = c.createGraphics();
		g.drawImage(img, 0, 0, null);
		g.dispose();
		return c;
	}

	private static BufferedImage scaled(BufferedImage img, int w, int h)
	{
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(img, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	@Nullable
	private static Node child(Node node, String name)
	{
		for (Node c = node == null ? null : node.getFirstChild(); c != null; c = c.getNextSibling())
		{
			if (name.equals(c.getNodeName()))
			{
				return c;
			}
		}
		return null;
	}

	private static String attr(Node node, String name, String fallback)
	{
		Node a = node.getAttributes() == null ? null : node.getAttributes().getNamedItem(name);
		return a == null ? fallback : a.getNodeValue();
	}

	private static int intAttr(Node node, String name, int fallback)
	{
		try
		{
			return Integer.parseInt(attr(node, name, String.valueOf(fallback)));
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}
}
