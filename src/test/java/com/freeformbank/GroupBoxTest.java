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
}
