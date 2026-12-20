package com.freeformbank;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;

public class BankGridTest
{
	private static final Rectangle AREA = new Rectangle(100, 200, 440, 300);

	@Test
	public void centreOfSquareMapsToThatSquare()
	{
		BankGrid grid = new BankGrid(1, AREA, 0, 0);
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
	public void scrollAndUnsortedRowsAreAccountedFor()
	{
		BankGrid grid = new BankGrid(1, AREA, 2 * BankGrid.CELL_H, 1);
		Rectangle r = grid.boxBounds(3, 2, 3, 2);
		// Sorted row 3 is display row 4; scrolled down 2 rows puts it at screen row 2
		assertEquals(AREA.y + 2 * BankGrid.CELL_H - 2, r.y);
		assertArrayEquals(new int[]{3, 2}, grid.cellAt(new Point((int) r.getCenterX(), (int) r.getCenterY())));
	}

	@Test
	public void pointsLeftOfTheGridSnapToFirstColumn()
	{
		BankGrid grid = new BankGrid(1, AREA, 0, 0);
		assertEquals(0, grid.cellAt(new Point(AREA.x + 2, AREA.y + 5))[1]);
	}
}
