package com.freeformbank;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Area;

/**
 * Where a box's name goes: inside the box, inside its border. It starts in the box's top-left square, and can be
 * dragged anywhere else inside the box (with Ctrl held) so it doesn't hide an item. Its spot is saved as an offset
 * from the box's top-left corner, so it stays put as the bank scrolls.
 * Pure geometry, so it can be unit tested.
 */
final class BoxLabel
{
	/** How far in from the box's edge a name must stay: clear of the border */
	static final int INSET = BoxBorder.GAP + BoxBorder.THICKNESS + 1;
	/** Space around the text, inside its dark background */
	static final int PAD = 3;

	private BoxLabel()
	{
	}

	/**
	 * @param outline   the box's shape on screen
	 * @param firstCell the box's top-left square on screen, where a name goes by default
	 * @param offset    the name's saved spot, from the box's top-left corner, or null for the default
	 * @param w         the name's width, with its background
	 * @param h         the name's height
	 * @return where to draw the name: its saved spot if that's still inside the box, otherwise the default
	 */
	static Rectangle place(Area outline, Rectangle firstCell, Point offset, int w, int h)
	{
		if (offset != null)
		{
			Rectangle b = outline.getBounds();
			Rectangle r = fit(outline, new Point(b.x + offset.x, b.y + offset.y), w, h);
			if (r != null)
			{
				return r;
			}
		}
		return new Rectangle(firstCell.x + INSET, firstCell.y + INSET, w, h);
	}

	/**
	 * @param wanted where the name's top-left corner is wanted, e.g. while it's being dragged
	 * @return the name at that spot, pushed back inside the box's edges; or null if it still isn't inside the box
	 * (it's in the notch of an L-shaped box, say)
	 */
	static Rectangle fit(Area outline, Point wanted, int w, int h)
	{
		Rectangle b = outline.getBounds();
		int x = Math.max(b.x + INSET, Math.min(b.x + b.width - INSET - w, wanted.x));
		int y = Math.max(b.y + INSET, Math.min(b.y + b.height - INSET - h, wanted.y));
		// Clear of the border all the way round, including round the inside corner of an L shape
		boolean inside = outline.contains(x - INSET, y - INSET, w + 2 * INSET, h + 2 * INSET);
		return inside ? new Rectangle(x, y, w, h) : null;
	}
}
