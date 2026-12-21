package com.freeformbank;

import static org.junit.Assert.assertEquals;
import java.awt.Rectangle;
import org.junit.Test;

public class ImageFitTest
{
	// A wide box, and a square image
	private static final Rectangle BOX = new Rectangle(10, 20, 200, 100);

	@Test
	public void fillCoversTheBoxAndCrops()
	{
		assertEquals(new Rectangle(10, -30, 200, 200), ImageFit.FILL.place(50, 50, BOX));
	}

	@Test
	public void stretchMatchesTheBox()
	{
		assertEquals(BOX, ImageFit.STRETCH.place(50, 50, BOX));
	}

	@Test
	public void wholeImageFitsInsideWithSpaceAtTheSides()
	{
		assertEquals(new Rectangle(60, 20, 100, 100), ImageFit.FIT.place(50, 50, BOX));
	}
}
