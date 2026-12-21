package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class GroupBoxTest
{
	private static GroupBox.Part part(int r1, int c1, int r2, int c2)
	{
		return new GroupBox.Part(r1, c1, r2, c2);
	}

	@Test
	public void separateRectanglesMakeSeparateBoxes()
	{
		List<GroupBox> boxes = new ArrayList<>();
		assertNotNull(GroupBox.add(boxes, part(0, 0, 1, 1), 1));
		assertNotNull(GroupBox.add(boxes, part(0, 3, 1, 4), 1));
		assertEquals(2, boxes.size());
	}

	@Test
	public void touchingButNotOverlappingStaysSeparate()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		assertNotNull(GroupBox.add(boxes, part(0, 2, 1, 3), 1));
		assertEquals(2, boxes.size());
	}

	@Test
	public void overlappingRectangleGrowsTheExistingBox()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox first = GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		first.setLabel("Teleports");

		// An L shape: extends the box down from its bottom-left square
		assertNull(GroupBox.add(boxes, part(1, 0, 3, 0), 2));
		assertEquals(1, boxes.size());
		assertSame(first, boxes.get(0));
		assertEquals("Teleports", first.getLabel());
		assertTrue(first.contains(3, 0));
		assertTrue(!first.contains(3, 1));
	}

	@Test
	public void rectangleOverlappingTwoBoxesMergesThem()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox a = GroupBox.add(boxes, part(0, 0, 0, 1), 1);
		GroupBox b = GroupBox.add(boxes, part(0, 4, 0, 5), 2);
		assertNull(GroupBox.add(boxes, part(0, 1, 0, 4), 3));
		assertEquals(1, boxes.size());
		assertSame(a, boxes.get(0));
		assertTrue(a.contains(0, 5));
		assertEquals(1, a.getColor());
	}

	@Test
	public void labelGoesOnTopLeftSquare()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(2, 3, 4, 5), 1);
		GroupBox.add(boxes, part(1, 4, 2, 6), 1);
		assertEquals(1, box.labelCell()[0]);
		assertEquals(4, box.labelCell()[1]);
	}

	private static int cellCount(GroupBox box)
	{
		int n = 0;
		for (int row = 0; row < 20; ++row)
		{
			for (int col = 0; col < 8; ++col)
			{
				if (box.contains(row, col))
				{
					++n;
				}
			}
		}
		return n;
	}

	@Test
	public void rectangleInsideABoxCutsItsSquaresOut()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(0, 0, 2, 2), 1);

		// Cut the middle square out, leaving a ring
		assertNull(GroupBox.add(boxes, part(1, 1, 1, 1), 1));
		assertEquals(1, boxes.size());
		assertEquals(8, cellCount(box));
		assertTrue(!box.contains(1, 1));
		assertTrue(box.contains(0, 0) && box.contains(1, 0) && box.contains(1, 2) && box.contains(2, 2));
	}

	@Test
	public void cuttingACornerOfAnLShape()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		GroupBox.add(boxes, part(1, 0, 3, 0), 1);
		// Overlapping parts: the box covers 4 + 2 squares
		assertEquals(6, cellCount(box));

		GroupBox.add(boxes, part(1, 0, 2, 0), 1);
		// The square at the bottom of the L is cut off from the rest, so it goes too
		assertEquals(3, cellCount(box));
		assertTrue(!box.contains(1, 0) && !box.contains(2, 0) && !box.contains(3, 0));
		assertTrue(box.contains(0, 0) && box.contains(1, 1));
	}

	@Test
	public void cuttingAllSquaresRemovesTheBox()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		assertNull(GroupBox.add(boxes, part(0, 0, 1, 1), 1));
		assertTrue(boxes.isEmpty());
	}

	@Test
	public void rectangleOnlyPartlyInsideStillGrowsTheBox()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		GroupBox.add(boxes, part(1, 1, 2, 2), 1);
		assertEquals(7, cellCount(box));
	}

	@Test
	public void cutThatSplitsABoxKeepsTheLargerPiece()
	{
		List<GroupBox> boxes = new ArrayList<>();
		// 5 rows x 2 columns
		GroupBox box = GroupBox.add(boxes, part(0, 0, 4, 1), 1);

		// Cut row 1: leaves row 0 (2 squares) and rows 2-4 (6 squares)
		GroupBox.add(boxes, part(1, 0, 1, 1), 1);
		assertEquals(6, cellCount(box));
		assertTrue(!box.contains(0, 0) && !box.contains(0, 1));
		assertTrue(box.contains(2, 0) && box.contains(4, 1));
	}

	@Test
	public void squaresTouchingOnlyAtACornerAreNotConnected()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(0, 0, 1, 1), 1);
		// Cut the top-right and bottom-left squares: the two left touch only diagonally
		GroupBox.add(boxes, part(0, 1, 0, 1), 1);
		GroupBox.add(boxes, part(1, 0, 1, 0), 1);
		assertEquals(1, cellCount(box));
		// Equal-sized pieces: the top-left one is kept
		assertTrue(box.contains(0, 0));
	}

	@Test
	public void ringStaysWhole()
	{
		List<GroupBox> boxes = new ArrayList<>();
		GroupBox box = GroupBox.add(boxes, part(0, 0, 2, 2), 1);
		GroupBox.add(boxes, part(1, 1, 1, 1), 1);
		assertEquals(8, cellCount(box));
	}

	@Test
	public void piecesAtTheRowEdgesDontWrapAround()
	{
		List<GroupBox> boxes = new ArrayList<>();
		// Column 7 of row 0 and column 0 of row 1 are next to each other in numbering, but not on screen
		GroupBox box = GroupBox.add(boxes, part(0, 6, 1, 7), 1);
		GroupBox.add(boxes, part(1, 0, 1, 0), 1);
		GroupBox.add(boxes, part(0, 6, 1, 6), 1);
		// Column 7, rows 0-1 is all that's left of the first box
		assertEquals(2, cellCount(box));
	}
}
