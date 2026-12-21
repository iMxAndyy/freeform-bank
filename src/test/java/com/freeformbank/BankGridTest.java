package com.freeformbank;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import org.junit.Test;

public class BankGridTest
{
	private static final Rectangle AREA = new Rectangle(100, 200, 440, 300);

	@Test
	public void centreOfSquareMapsToThatSquare()
	{
		BankGrid grid = new BankGrid(1, AREA, 0);
		for (int row = 0; row < 5; ++row)
		{
			for (int col = 0; col < 8; ++col)
			{
				Rectangle r = grid.boxBounds(row, col, row, col);
				Point centre = new Point((int) r.getCenterX(), (int) r.getCenterY());
				assertArrayEquals(new int[]{row, col}, grid.cellAt(centre));
			}
		}
	}

	@Test
	public void scrollIsAccountedFor()
	{
		BankGrid grid = new BankGrid(1, AREA, 2 * BankGrid.CELL_H);
		Rectangle r = grid.boxBounds(4, 2, 4, 2);
		// Row 4, scrolled down 2 rows, is at screen row 2
		assertEquals(AREA.y + 2 * BankGrid.CELL_H - 2, r.y);
		assertArrayEquals(new int[]{4, 2}, grid.cellAt(new Point((int) r.getCenterX(), (int) r.getCenterY())));
	}

	@Test
	public void pointsLeftOfTheGridSnapToFirstColumn()
	{
		BankGrid grid = new BankGrid(1, AREA, 0);
		assertEquals(0, grid.cellAt(new Point(AREA.x + 2, AREA.y + 5))[1]);
	}

	@Test
	public void sectionsStackDownTheItemArea()
	{
		// Two rows of tab 10, then the gap, then tab 3
		int second = 2 * BankGrid.CELL_H + Section.GAP;
		BankGrid top = new BankGrid(new Section(10, 0, 2, second), AREA, 0);
		BankGrid below = new BankGrid(new Section(3, second, 1, 0), AREA, 0);

		Rectangle r = below.boxBounds(0, 4, 0, 4);
		assertEquals(AREA.y + second - 2, r.y);
		Point centre = new Point((int) r.getCenterX(), (int) r.getCenterY());
		assertSame(below, BankGrid.at(Arrays.asList(top, below), centre));
		assertFalse(top.inGrid(centre));
		assertArrayEquals(new int[]{0, 4}, below.cellAt(centre));
	}

	@Test
	public void theGapBelowASectionIsItsNextRow()
	{
		int second = 2 * BankGrid.CELL_H + Section.GAP;
		BankGrid top = new BankGrid(new Section(10, 0, 2, second), AREA, 0);
		Point inGap = new Point(AREA.x + 100, AREA.y + 2 * BankGrid.CELL_H + Section.GAP / 2);
		assertTrue(top.inGrid(inGap));
		assertEquals(2, top.cellAt(inGap)[0]);
	}
}
