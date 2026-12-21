package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class ButtonArtTest
{
	private static int brightness(int argb)
	{
		Color c = new Color(argb);
		return c.getRed() + c.getGreen() + c.getBlue();
	}

	private static int[] iconBounds(BufferedImage img)
	{
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = -1;
		int maxY = -1;
		for (int y = 0; y < img.getHeight(); ++y)
		{
			for (int x = 0; x < img.getWidth(); ++x)
			{
				if (img.getRGB(x, y) == ButtonArt.ICON.getRGB())
				{
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}
		return new int[]{minX, minY, maxX, maxY};
	}

	@Test
	public void sizeOutlineAndRaisedBevel()
	{
		BufferedImage normal = ButtonArt.build(78, 22)[0];
		assertEquals(78, normal.getWidth());
		assertEquals(22, normal.getHeight());
		assertEquals(ButtonArt.OUTLINE.getRGB(), normal.getRGB(0, 0));
		// Lit along the top, shaded along the bottom
		assertTrue(brightness(normal.getRGB(40, 1)) > brightness(normal.getRGB(40, 20)));
	}

	@Test
	public void pressedIsSunkenDarkerAndNudged()
	{
		BufferedImage[] art = ButtonArt.build(78, 22);
		// Shaded along the top, lit along the bottom
		assertTrue(brightness(art[1].getRGB(40, 1)) < brightness(art[1].getRGB(40, 20)));
		// Darker stone, on average (sampled above the icon)
		long normal = 0;
		long pressed = 0;
		for (int x = 30; x < 70; ++x)
		{
			normal += brightness(art[0].getRGB(x, 4));
			pressed += brightness(art[1].getRGB(x, 4));
		}
		assertTrue(pressed < normal);
		assertEquals(iconBounds(art[0])[0] + 1, iconBounds(art[1])[0]);
		assertEquals(iconBounds(art[0])[1] + 1, iconBounds(art[1])[1]);
	}

	@Test
	public void iconIsCentred()
	{
		for (int h = 18; h <= 28; ++h)
		{
			int[] b = iconBounds(ButtonArt.build(h, h)[0]);
			assertEquals(ButtonArt.ICON_SIZE, b[2] - b[0] + 1);
			double centreX = (b[0] + b[2] + 1) / 2.0;
			double centreY = (b[1] + b[3] + 1) / 2.0;
			assertTrue(h + ": " + centreX, Math.abs(centreX - (h - 1) / 2.0) <= 1);
			assertTrue(h + ": " + centreY, Math.abs(centreY - (h - 1) / 2.0) <= 1);
		}
	}
}
