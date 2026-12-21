package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Area;
import org.junit.Test;

public class BoxLabelTest
{
	private static final BankGrid GRID = new BankGrid(1, new Rectangle(0, 0, 400, 400), 0);

	private static Area box(GroupBox.Part... parts)
	{
		GroupBox box = new GroupBox();
		for (GroupBox.Part p : parts)
		{
			box.getParts().add(p);
		}
		return GRID.outline(box);
	}

	@Test
	public void startsInTheTopLeftSquare()
	{
		Area outline = box(new GroupBox.Part(0, 0, 1, 2));
		Rectangle first = GRID.boxBounds(0, 0, 0, 0);
		Rectangle r = BoxLabel.place(outline, first, null, 30, 12);
		assertEquals(first.x + BoxLabel.INSET, r.x);
		assertEquals(first.y + BoxLabel.INSET, r.y);
	}

	@Test
	public void savedSpotIsUsed()
	{
		Area outline = box(new GroupBox.Part(0, 0, 1, 2));
		Rectangle b = outline.getBounds();
		Rectangle r = BoxLabel.place(outline, GRID.boxBounds(0, 0, 0, 0), new Point(40, 30), 30, 12);
		assertEquals(b.x + 40, r.x);
		assertEquals(b.y + 30, r.y);
	}

	@Test
	public void draggingPastTheEdgeStopsInside()
	{
		Area outline = box(new GroupBox.Part(0, 0, 1, 2));
		Rectangle b = outline.getBounds();
		Rectangle r = BoxLabel.fit(outline, new Point(b.x + 1000, b.y - 50), 30, 12);
		assertEquals(b.x + b.width - BoxLabel.INSET - 30, r.x);
		assertEquals(b.y + BoxLabel.INSET, r.y);
	}

	@Test
	public void notInTheNotchOfAnLShape()
	{
		// Top row three squares wide, then only the first column below it
		Area outline = box(new GroupBox.Part(0, 0, 0, 2), new GroupBox.Part(1, 0, 2, 0));
		Rectangle notch = GRID.boxBounds(2, 2, 2, 2);
		assertNull(BoxLabel.fit(outline, new Point(notch.x + 5, notch.y + 5), 20, 12));
	}

	@Test
	public void aSavedSpotNoLongerInTheBoxFallsBackToTheDefault()
	{
		// The box was cut down since the name was moved
		Area outline = box(new GroupBox.Part(0, 0, 0, 2), new GroupBox.Part(1, 0, 2, 0));
		Rectangle b = outline.getBounds();
		Rectangle notch = GRID.boxBounds(2, 2, 2, 2);
		Rectangle first = GRID.boxBounds(0, 0, 0, 0);
		Rectangle r = BoxLabel.place(outline, first, new Point(notch.x - b.x + 5, notch.y - b.y + 5), 20, 12);
		assertEquals(first.x + BoxLabel.INSET, r.x);
	}
}
