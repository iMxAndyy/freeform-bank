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
import lombok.Value;

/**
 * Converts between screen positions and bank squares, using the same spacing Bank Tags lays items out with.
 * A snapshot is taken on the client thread each frame so the mouse listener can use it from the Swing thread.
 */
@Value
class BankGrid
{
	static final int CELL_W = BANK_ITEM_WIDTH + BANK_ITEM_X_PADDING;
	static final int CELL_H = BANK_ITEM_HEIGHT + BANK_ITEM_Y_PADDING;
	/** Where the first column starts, inside the bank's item area */
	static final int START_X = BANK_ITEM_START_X;

	/** The tab this snapshot is for */
	int tab;
	/** Where the bank's item area is on screen */
	Rectangle bounds;
	int scrollY;
	int unsortedRows;

	/**
	 * @return the square under a point as {row, col}, with row counted in the sorted area (may be negative when
	 * over the unsorted rows)
	 */
	int[] cellAt(Point p)
	{
		int col = Math.floorDiv(p.x - bounds.x - BANK_ITEM_START_X + BANK_ITEM_X_PADDING / 2, CELL_W);
		int row = Math.floorDiv(p.y - bounds.y + scrollY + BANK_ITEM_Y_PADDING / 2, CELL_H);
		col = Math.max(0, Math.min(BANK_ITEMS_PER_ROW - 1, col));
		row = Math.max(0, row);
		return new int[]{row - unsortedRows, col};
	}

	/**
	 * @return whether a point is over the grid of squares (not, e.g., the tag tabs down the left side)
	 */
	boolean inGrid(Point p)
	{
		return bounds.contains(p) && p.x >= bounds.x + START_X - BANK_ITEM_X_PADDING / 2;
	}

	/**
	 * @return the on-screen rectangle around a block of squares (rows counted in the sorted area)
	 */
	Rectangle boxBounds(int row1, int col1, int row2, int col2)
	{
		int left = bounds.x + BANK_ITEM_START_X + col1 * CELL_W - BANK_ITEM_X_PADDING / 2;
		int right = bounds.x + BANK_ITEM_START_X + col2 * CELL_W + BANK_ITEM_WIDTH + BANK_ITEM_X_PADDING / 2;
		int top = bounds.y + (row1 + unsortedRows) * CELL_H - scrollY - BANK_ITEM_Y_PADDING / 2;
		int bottom = bounds.y + (row2 + unsortedRows) * CELL_H - scrollY + BANK_ITEM_HEIGHT + BANK_ITEM_Y_PADDING / 2;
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
