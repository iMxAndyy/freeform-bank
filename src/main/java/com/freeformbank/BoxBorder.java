package com.freeformbank;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws a group box's border (rope, chain, ...; see {@link BorderStyle}) along the inside of the box's outline,
 * whatever its size or shape. The material is gently tinted with the box's colour so boxes can be told apart.
 * <p>
 * The border is drawn into an image once and reused. Pure image code, so it can be unit tested.
 */
final class BoxBorder
{
	/** How thick the rope is, in pixels */
	static final int THICKNESS = 4;
	/** Gap between the box's edge and the rope, so neighbouring boxes' ropes don't touch */
	static final int GAP = 1;

	private BoxBorder()
	{
	}

	/**
	 * @param outline the box's shape (union of its squares), in any coordinates
	 * @param tint    the box's colour
	 * @param style   the border's look
	 * @return the border image, to be drawn at the outline's bounding rectangle's top-left
	 */
	static BufferedImage render(Area outline, Color tint, BorderStyle style)
	{
		Rectangle b = outline.getBounds();
		BufferedImage img = new BufferedImage(Math.max(1, b.width), Math.max(1, b.height), BufferedImage.TYPE_INT_ARGB);
		List<int[]> edges = edges(outline);
		Color base = mix(style.getBase(), tint, style.getTint());
		// The colour's opacity fades the whole border, whatever the style
		int opacity = tint.getAlpha();

		for (int y = 0; y < b.height; ++y)
		{
			for (int x = 0; x < b.width; ++x)
			{
				double px = b.x + x + 0.5;
				double py = b.y + y + 0.5;
				if (!outline.contains(px, py))
				{
					continue;
				}

				// Distance in from the nearest edge, and position along it
				double best = Double.MAX_VALUE;
				double along = 0;
				for (int[] e : edges)
				{
					double d;
					double u;
					if (e[1] == e[3])
					{
						// Horizontal edge
						double cx = Math.max(Math.min(e[0], e[2]), Math.min(Math.max(e[0], e[2]), px));
						d = Math.hypot(px - cx, py - e[1]);
						u = px;
					}
					else
					{
						// Vertical edge
						double cy = Math.max(Math.min(e[1], e[3]), Math.min(Math.max(e[1], e[3]), py));
						d = Math.hypot(px - e[0], py - cy);
						u = py;
					}
					if (d < best)
					{
						best = d;
						along = u;
					}
				}

				double v = best - GAP;
				if (v < 0 || v >= THICKNESS)
				{
					continue;
				}
				img.setRGB(x, y, fade(style.pixel(base, (int) Math.floor(along), (int) v, b.x + x, b.y + y), opacity));
			}
		}
		return img;
	}

	/**
	 * @return the pixel with its opacity scaled by {@code opacity} (0-255)
	 */
	static int fade(int argb, int opacity)
	{
		int alpha = (argb >>> 24) * opacity / 255;
		return (alpha << 24) | (argb & 0xFFFFFF);
	}

	private static Color mix(Color a, Color b, float amount)
	{
		return new Color(
			clamp(a.getRed() + (b.getRed() - a.getRed()) * amount),
			clamp(a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
			clamp(a.getBlue() + (b.getBlue() - a.getBlue()) * amount));
	}

	private static int clamp(double v)
	{
		return (int) Math.max(0, Math.min(255, Math.round(v)));
	}

	/**
	 * @return the straight edges of the outline, as {x1, y1, x2, y2}
	 */
	static List<int[]> edges(Area outline)
	{
		List<int[]> edges = new ArrayList<>();
		double[] c = new double[6];
		double startX = 0;
		double startY = 0;
		double lastX = 0;
		double lastY = 0;
		for (PathIterator it = outline.getPathIterator(null); !it.isDone(); it.next())
		{
			switch (it.currentSegment(c))
			{
				case PathIterator.SEG_MOVETO:
					startX = lastX = c[0];
					startY = lastY = c[1];
					break;
				case PathIterator.SEG_LINETO:
					edges.add(new int[]{(int) Math.round(lastX), (int) Math.round(lastY), (int) Math.round(c[0]), (int) Math.round(c[1])});
					lastX = c[0];
					lastY = c[1];
					break;
				case PathIterator.SEG_CLOSE:
					if (lastX != startX || lastY != startY)
					{
						edges.add(new int[]{(int) Math.round(lastX), (int) Math.round(lastY), (int) Math.round(startX), (int) Math.round(startY)});
					}
					lastX = startX;
					lastY = startY;
					break;
				default:
					break;
			}
		}
		return edges;
	}
}
