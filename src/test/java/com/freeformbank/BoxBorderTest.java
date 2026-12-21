package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class BoxBorderTest
{
	private static final Area L_SHAPE = new Area(new Rectangle(0, 0, 96, 36));

	static
	{
		L_SHAPE.add(new Area(new Rectangle(0, 36, 48, 72)));
	}

	@Test
	public void everyStyleDrawsAlongTheEdgeAndLeavesTheMiddleClear()
	{
		for (BorderStyle style : BorderStyle.values())
		{
			BufferedImage img = BoxBorder.render(L_SHAPE, Color.RED, style);
			int edge = 0;
			for (int x = 0; x < 96; ++x)
			{
				for (int y = BoxBorder.GAP; y < BoxBorder.GAP + 2; ++y)
				{
					if ((img.getRGB(x, y) >>> 24) != 0)
					{
						++edge;
					}
				}
			}
			assertTrue(style + " draws along the top edge", edge > 40);
			// Middle of the box, and the gap at the very edge, stay clear
			assertEquals(style + " middle", 0, img.getRGB(24, 50) >>> 24);
			assertEquals(style + " gap", 0, img.getRGB(30, 0) >>> 24);
			// Outside the L (the missing corner) stays clear
			assertEquals(style + " outside", 0, img.getRGB(80, 80) >>> 24);
		}
	}

	@Test
	public void edgesGoAllTheWayRoundAnLShape()
	{
		// The L is 96 wide at the top, 48 at the bottom and 108 tall: its perimeter is 2 * (96 + 108)
		int length = 0;
		for (int[] e : BoxBorder.edges(L_SHAPE))
		{
			length += Math.abs(e[2] - e[0]) + Math.abs(e[3] - e[1]);
		}
		assertEquals(2 * (96 + 108), length);
	}

	@Test
	public void colourOpacityFadesTheWholeBorder()
	{
		for (BorderStyle style : BorderStyle.values())
		{
			BufferedImage half = BoxBorder.render(L_SHAPE, new Color(255, 0, 0, 128), style);
			BufferedImage none = BoxBorder.render(L_SHAPE, new Color(255, 0, 0, 0), style);
			int maxHalf = 0;
			int maxNone = 0;
			for (int y = 0; y < half.getHeight(); ++y)
			{
				for (int x = 0; x < half.getWidth(); ++x)
				{
					maxHalf = Math.max(maxHalf, half.getRGB(x, y) >>> 24);
					maxNone = Math.max(maxNone, none.getRGB(x, y) >>> 24);
				}
			}
			assertTrue(style + " half opacity", maxHalf > 0 && maxHalf <= 128);
			assertEquals(style + " invisible", 0, maxNone);
		}
	}
}
