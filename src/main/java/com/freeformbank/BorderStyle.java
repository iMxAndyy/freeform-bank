package com.freeformbank;

import java.awt.Color;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The look of a group box's border. Each style is drawn pixel by pixel along the inside of the box's outline, so it
 * works for any size or shape, and is tinted with the box's colour. Public because RuneLite reads it for the settings
 * panel.
 */
@RequiredArgsConstructor
public enum BorderStyle
{
	ROPE("Rope", new Color(196, 162, 108), 0.35f),
	CHAIN("Chain", new Color(168, 168, 176), 0.35f),
	WOOD("Wooden frame", new Color(128, 88, 52), 0.3f),
	STONE("Stone", new Color(146, 140, 128), 0.3f),
	GILDED("Gilded", new Color(214, 176, 64), 0.3f),
	SIMPLE("Simple line", Color.WHITE, 1f);

	private final String name;
	/** The material's own colour, before tinting */
	@Getter
	private final Color base;
	/** How much of the box's colour is mixed in: subtle for the textured styles, all of it for the plain line */
	@Getter
	private final float tint;

	@Override
	public String toString()
	{
		return name;
	}

	/**
	 * @param tinted the material colour, already tinted with the box's colour
	 * @param along  position along the border, in pixels
	 * @param across 0 (the box's edge) to {@link BoxBorder#THICKNESS} (inside)
	 * @param x      the pixel's position, for texture noise that doesn't repeat along the border
	 * @param y      the pixel's position
	 * @return the pixel's colour (ARGB), or 0 to leave it clear
	 */
	int pixel(Color tinted, int along, int across, int x, int y)
	{
		switch (this)
		{
			case ROPE:
				return rope(tinted, along, across);
			case CHAIN:
				return chain(tinted, along, across);
			case WOOD:
				return wood(tinted, along, across, x, y);
			case STONE:
				return stone(tinted, along, across, x, y);
			case GILDED:
				return gilded(tinted, along, across);
			case SIMPLE:
			default:
				return simple(tinted, across);
		}
	}

	private static final int T = BoxBorder.THICKNESS;

	/** Diagonal strands, each lit in its middle with a dark groove between, darker towards the edges so it's round */
	private static int rope(Color c, int along, int across)
	{
		double t = (across + 0.5) / T;
		int twist = 6;
		double phase = (((along + across * 1.5) % twist) + twist) % twist / twist;
		double strand = 0.5 + 0.5 * Math.cos(2 * Math.PI * phase);
		double round = Math.sin(Math.PI * t);
		double light = 0.45 + 0.4 * strand * round + 0.2 * round;
		if (phase > 0.42 && phase < 0.58)
		{
			light *= 0.6;
		}
		return shade(c, light);
	}

	/** Alternating links: one seen face on (a ring you can see through), one side on (a bar) */
	private static int chain(Color c, int along, int across)
	{
		int link = 8;
		int a = Math.floorMod(along, link);
		boolean ringEdge = a <= 4 && (across == 0 || across == T - 1 || a == 0 || a == 4);
		boolean bar = a >= 4 && (across == 1 || across == 2);
		if (!ringEdge && !bar)
		{
			return 0;
		}
		// Lit from above: top of the link brighter, bottom darker
		double light = across == 0 ? 1.15 : across == T - 1 ? 0.6 : 0.9;
		if (bar)
		{
			light = across == 1 ? 1.05 : 0.75;
		}
		return shade(c, light);
	}

	/**
	 * A wooden moulding: grain lines running along its length that wander gently, the odd darker streak and knot, and
	 * a lit top edge and shaded bottom edge
	 */
	private static int wood(Color c, int along, int across, int x, int y)
	{
		// Grain runs along the wood: each line drifts slowly across it, rather than slanting
		double drift = 0.7 * Math.sin(along * 0.09) + 0.5 * Math.sin(along * 0.031 + 1.3);
		double grain = Math.sin((across + drift) * 2.4);
		double light = 0.86 + 0.12 * grain;
		// Darker streaks of varying length along a line of grain
		if (noise(Math.floorDiv(along + across * 5, 13), across) < 0.22)
		{
			light *= 0.88;
		}
		int knot = Math.floorMod(along, 41);
		if (knot >= 18 && knot <= 22 && across >= 1 && across <= 2)
		{
			// A small knot: an oval stretched along the grain, darkest in the middle
			light *= knot == 20 ? 0.62 : knot == 19 || knot == 21 ? 0.75 : 0.88;
		}
		if (across == 0)
		{
			light *= 1.15;
		}
		else if (across == T - 1)
		{
			light *= 0.7;
		}
		return shade(c, light + (noise(x, y) - 0.5) * 0.06);
	}

	/** Small stone blocks with dark mortar joints, each block a slightly different shade, lit from above */
	private static int stone(Color c, int along, int across, int x, int y)
	{
		int block = 9;
		int a = Math.floorMod(along, block);
		if (a == 0)
		{
			return shade(c, 0.45);
		}
		int index = Math.floorDiv(along, block);
		double light = 0.85 + 0.25 * noise(index, 7);
		if (across == 0)
		{
			light *= 1.15;
		}
		else if (across == T - 1)
		{
			light *= 0.7;
		}
		return shade(c, light + (noise(x, y) - 0.5) * 0.12);
	}

	/** Gold trim: dark rims either side of a row of shiny beads */
	private static int gilded(Color c, int along, int across)
	{
		if (across == 0 || across == T - 1)
		{
			return shade(c, across == 0 ? 0.8 : 0.55);
		}
		int a = Math.floorMod(along, 4);
		boolean bead = a == 1 || a == 2;
		double light = bead ? (across == 1 ? 1.3 : 1.0) : 0.7;
		return shade(c, light);
	}

	/** A plain line in the box's colour with a dark shadow inside it */
	private static int simple(Color c, int across)
	{
		if (across == 0)
		{
			return c.getRGB();
		}
		if (across == 1)
		{
			return new Color(0, 0, 0, 150).getRGB();
		}
		return 0;
	}

	private static int shade(Color c, double f)
	{
		return new Color(clamp(c.getRed() * f), clamp(c.getGreen() * f), clamp(c.getBlue() * f)).getRGB();
	}

	private static int clamp(double v)
	{
		return (int) Math.max(0, Math.min(255, Math.round(v)));
	}

	/** Repeatable pseudo-random value from 0 to 1 */
	private static double noise(int x, int y)
	{
		int h = x * 73856093 ^ y * 19349663;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return (h & 0xFFFF) / 65535.0;
	}
}
