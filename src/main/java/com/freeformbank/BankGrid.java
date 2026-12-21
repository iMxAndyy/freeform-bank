package com.freeformbank;

import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEMS_PER_ROW;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_HEIGHT;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_START_X;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_WIDTH;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_X_PADDING;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_Y_PADDING;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.util.List;
import lombok.Value;

/**
 * Converts between screen positions and bank squares, using the same spacing Bank Tags lays items out with.
 * One grid covers one {@link Section}: a whole freeform tab, or one tab's part of the combined all-items view.
 * Snapshots are taken on the client thread each frame so the mouse listener can use them from the Swing thread.
 */
@Value
class BankGrid
{
	static final int CELL_W = BANK_ITEM_WIDTH + BANK_ITEM_X_PADDING;
	static final int CELL_H = BANK_ITEM_HEIGHT + BANK_ITEM_Y_PADDING;
	/** Where the first column starts, inside the bank's item area */
	static final int START_X = BANK_ITEM_START_X;

	/** The part of the item area this grid covers */
	Section section;
	/** Where the bank's item area is on screen */
	Rectangle bounds;
	int scrollY;

	/**
	 * A grid filling the whole item area.
	 */
	BankGrid(int tab, Rectangle bounds, int scrollY)
	{
		this(Section.whole(tab), bounds, scrollY);
	}

	BankGrid(Section section, Rectangle bounds, int scrollY)
	{
		this.section = section;
		this.bounds = bounds;
		this.scrollY = scrollY;
	}

	/**
	 * @return the first grid in a list that a point is over, or null
	 */
	static BankGrid at(List<BankGrid> grids, Point p)
	{
		for (BankGrid g : grids)
		{
			if (g.inGrid(p))
			{
				return g;
			}
		}
		return null;
	}

	/** The tab this grid is for */
	int getTab()
	{
		return section.getTab();
	}

	/** Where the top of the section's first row is on screen */
	private int top()
	{
		return bounds.y - scrollY + section.getOriginY();
	}

	/**
	 * @return the square under a point as {row, col}. In a section with a set number of rows, points below its last
	 * row (in the gap before the next section) give the row just after it, so items and boxes can be put in a new row.
	 */
	int[] cellAt(Point p)
	{
		int col = Math.floorDiv(p.x - bounds.x - BANK_ITEM_START_X + BANK_ITEM_X_PADDING / 2, CELL_W);
		int row = Math.floorDiv(p.y - top() + BANK_ITEM_Y_PADDING / 2, CELL_H);
		col = Math.max(0, Math.min(BANK_ITEMS_PER_ROW - 1, col));
		row = Math.max(0, row);
		if (section.getRows() > 0)
		{
			row = Math.min(section.getRows(), row);
		}
		return new int[]{row, col};
	}

	/**
	 * @return whether a point is over this grid's squares (not, e.g., the tag tabs down the left side, or another
	 * section)
	 */
	boolean inGrid(Point p)
	{
		if (!bounds.contains(p) || p.x < bounds.x + START_X - BANK_ITEM_X_PADDING / 2)
		{
			return false;
		}
		int y = p.y - top() + BANK_ITEM_Y_PADDING / 2;
		return y >= 0 && (section.getSpan() <= 0 || y < section.getSpan());
	}

	/**
	 * @return the on-screen rectangle around a block of squares
	 */
	Rectangle boxBounds(int row1, int col1, int row2, int col2)
	{
		int left = bounds.x + BANK_ITEM_START_X + col1 * CELL_W - BANK_ITEM_X_PADDING / 2;
		int right = bounds.x + BANK_ITEM_START_X + col2 * CELL_W + BANK_ITEM_WIDTH + BANK_ITEM_X_PADDING / 2;
		int top = top() + row1 * CELL_H - BANK_ITEM_Y_PADDING / 2;
		int bottom = top() + row2 * CELL_H + BANK_ITEM_HEIGHT + BANK_ITEM_Y_PADDING / 2;
		return new Rectangle(left, top, right - left, bottom - top);
	}

	/**
	 * @return the outline of a box: the union of all its parts, which may be L-shaped or similar
	 */
	Area outline(GroupBox box)
	{
		Area area = new Area();
		for (GroupBox.Part p : box.getParts())
		{
			area.add(new Area(boxBounds(p.getRow1(), p.getCol1(), p.getRow2(), p.getCol2())));
		}
		return area;
	}
}
