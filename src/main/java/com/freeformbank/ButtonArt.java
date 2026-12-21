package com.freeformbank;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Draws the Freeform button's background from scratch as a stone button: a thin dark outline, a speckled stone face
 * and a raised bevel (light top-left edges, dark bottom-right edges), with a small grid icon in the middle. The "on"
 * version is pressed in: the bevel is reversed, the stone is darker and the icon sits a pixel lower and to the right.
 * Pure image code, so it can be unit tested.
 */
final class ButtonArt
{
	static final Color OUTLINE = new Color(16, 14, 11);
	static final Color STONE = new Color(92, 86, 77);
	static final Color PRESSED_STONE = new Color(70, 65, 58);
	static final Color ICON = new Color(214, 204, 182);
	static final Color ICON_SHADOW = new Color(0, 0, 0, 160);

	/** How much brighter/darker the bevel's two rings are than the stone */
	private static final double[] LIGHT_BEVEL = {1.55, 1.25};
	private static final double[] DARK_BEVEL = {0.45, 0.7};

	/** How big the icon is */
	static final int ICON_SQUARE = 2;
	static final int ICON_GAP = 1;
	static final int ICON_SIZE = ICON_SQUARE * 3 + ICON_GAP * 2;

	private ButtonArt()
	{
	}

	/**
	 * @return {normal image, pressed-in image}
	 */
	static BufferedImage[] build(int width, int height)
	{
		return new BufferedImage[]{draw(width, height, false), draw(width, height, true)};
	}

	private static BufferedImage draw(int w, int h, boolean pressed)
	{
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Color stone = pressed ? PRESSED_STONE : STONE;

		for (int y = 0; y < h; ++y)
		{
			for (int x = 0; x < w; ++x)
			{
				if (x == 0 || y == 0 || x == w - 1 || y == h - 1)
				{
					img.setRGB(x, y, OUTLINE.getRGB());
					continue;
				}

				// Which bevel ring (0 outer, 1 inner) this pixel is on, if any, and which side
				int ring = Math.min(Math.min(x - 1, y - 1), Math.min(w - 2 - x, h - 2 - y));
				double light;
				if (ring <= 1)
				{
					// Top/left edges are lit, bottom/right are shaded (the other way round when pressed in).
					// Along the diagonal corners, the bottom/right side wins.
					boolean topLeft = (x - 1 == ring || y - 1 == ring) && !(w - 2 - x == ring || h - 2 - y == ring);
					boolean lit = topLeft != pressed;
					light = lit ? LIGHT_BEVEL[ring] : DARK_BEVEL[ring];
				}
				else
				{
					light = 1.0;
				}

				// Speckled stone: small random light and dark flecks, the same every time
				light += (noise(x, y) - 0.5) * 0.16;
				img.setRGB(x, y, shade(stone, light));
			}
		}

		drawIcon(img, pressed ? 1 : 0);
		return img;
	}

	/**
	 * A small 3x3 grid in the middle of the button, with a one-pixel shadow.
	 */
	private static void drawIcon(BufferedImage img, int nudge)
	{
		int x0 = (img.getWidth() - (ICON_SIZE + 1)) / 2 + nudge;
		int y0 = (img.getHeight() - (ICON_SIZE + 1)) / 2 + nudge;
		for (int pass = 0; pass < 2; ++pass)
		{
			int offset = pass == 0 ? 1 : 0;
			int rgb = pass == 0 ? ICON_SHADOW.getRGB() : ICON.getRGB();
			for (int r = 0; r < 3; ++r)
			{
				for (int c = 0; c < 3; ++c)
				{
					int sx = x0 + c * (ICON_SQUARE + ICON_GAP) + offset;
					int sy = y0 + r * (ICON_SQUARE + ICON_GAP) + offset;
					for (int y = sy; y < sy + ICON_SQUARE; ++y)
					{
						for (int x = sx; x < sx + ICON_SQUARE; ++x)
						{
							img.setRGB(x, y, blend(img.getRGB(x, y), rgb));
						}
					}
				}
			}
		}
	}

	private static int shade(Color c, double f)
	{
		return new Color(clamp(c.getRed() * f), clamp(c.getGreen() * f), clamp(c.getBlue() * f)).getRGB();
	}

	private static int clamp(double v)
	{
		return (int) Math.max(0, Math.min(255, Math.round(v)));
	}

	/** Repeatable pseudo-random value from 0 to 1 */
	private static double noise(int x, int y)
	{
		int h = x * 73856093 ^ y * 19349663;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return (h & 0xFFFF) / 65535.0;
	}

	/** Draw a (possibly see-through) colour over a pixel */
	private static int blend(int under, int over)
	{
		int a = over >>> 24;
		if (a == 255)
		{
			return over;
		}
		int r = (((over >> 16) & 255) * a + ((under >> 16) & 255) * (255 - a)) / 255;
		int g = (((over >> 8) & 255) * a + ((under >> 8) & 255) * (255 - a)) / 255;
		int b = ((over & 255) * a + (under & 255) * (255 - a)) / 255;
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}
}
