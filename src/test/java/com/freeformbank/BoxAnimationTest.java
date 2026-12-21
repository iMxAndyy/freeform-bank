package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.Test;

public class BoxAnimationTest
{
	private static final Color[] COLOURS = {Color.RED, Color.GREEN, Color.BLUE};

	/** A GIF with one solid-coloured frame per colour, each shown for the default time */
	private static byte[] gif(int size, Color... colours) throws IOException
	{
		ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes))
		{
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			for (Color c : colours)
			{
				BufferedImage frame = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
				for (int y = 0; y < size; ++y)
				{
					for (int x = 0; x < size; ++x)
					{
						frame.setRGB(x, y, c.getRGB());
					}
				}
				writer.writeToSequence(new IIOImage(frame, null, null), null);
			}
			writer.endWriteSequence();
		}
		writer.dispose();
		return bytes.toByteArray();
	}

	private static BoxAnimation read(byte[] gif, int maxSize, int maxFrames) throws IOException
	{
		return BoxAnimation.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(gif)), maxSize, maxFrames);
	}

	private static int colourAt(BoxAnimation a, long t)
	{
		return a.frameAt(t).getRGB(2, 2) & 0xFFFFFF;
	}

	@Test
	public void playsEachFrameInTurnAndLoops() throws IOException
	{
		BoxAnimation a = read(gif(8, COLOURS), 256, 60);
		assertEquals(3, a.frameCount());
		assertEquals(300, a.duration());
		assertEquals(0xFF0000, colourAt(a, 0));
		assertEquals(0x00FF00, colourAt(a, 150));
		assertEquals(0x0000FF, colourAt(a, 250));
		assertEquals(0xFF0000, colourAt(a, 320));
	}

	@Test
	public void longAnimationsKeepFewerFramesForTheSameTime() throws IOException
	{
		BoxAnimation a = read(gif(8, COLOURS), 256, 2);
		assertEquals(2, a.frameCount());
		assertEquals(300, a.duration());
	}

	@Test
	public void framesAreShrunk() throws IOException
	{
		BoxAnimation a = read(gif(40, COLOURS), 10, 60);
		assertEquals(10, a.frameAt(0).getWidth());
		assertEquals(10, a.frameAt(0).getHeight());
	}

	@Test
	public void aSingleFrameIsNotAnAnimation() throws IOException
	{
		assertNull(read(gif(8, Color.RED), 256, 60));
	}
}
