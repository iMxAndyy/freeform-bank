package com.freeformbank;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lombok.Data;

/**
 * A box drawn around a group of bank squares, optionally named. A box is made of one or more rectangular parts, so
 * drawing a new rectangle that overlaps a box grows that box (into an L shape, for example) instead of making a
 * second, overlapping box. Rows and columns are the tab's layout squares.
 */
@Data
class GroupBox
{
	/** Squares per bank row */
	private static final int ROW = LayoutSync.ROW;

	private List<Part> parts = new ArrayList<>();
	/** The box's name, shown inside it ("" for none) */
	private String label = "";
	/**
	 * Where the name sits, from the box's top-left corner in pixels; null until it's been moved (then it goes in the
	 * box's top-left square)
	 */
	private Integer labelX;
	private Integer labelY;
	private int color;
	/** File name of an image to show behind the box (from the plugin's folder), or null for none */
	private String image;
	/** The border's look ({@link BorderStyle} name), or null to use the default from the settings */
	private String border;

	BorderStyle borderStyle(BorderStyle fallback)
	{
		if (border != null)
		{
			try
			{
				return BorderStyle.valueOf(border);
			}
			catch (IllegalArgumentException e)
			{
				// A style that no longer exists: use the default
			}
		}
		return fallback;
	}

	@Data
	static class Part
	{
		private int row1;
		private int col1;
		private int row2;
		private int col2;

		Part()
		{
		}

		Part(int rowA, int colA, int rowB, int colB)
		{
			this.row1 = Math.min(rowA, rowB);
			this.row2 = Math.max(rowA, rowB);
			this.col1 = Math.min(colA, colB);
			this.col2 = Math.max(colA, colB);
		}

		boolean contains(int row, int col)
		{
			return row >= row1 && row <= row2 && col >= col1 && col <= col2;
		}

		boolean overlaps(Part o)
		{
			return row1 <= o.row2 && o.row1 <= row2 && col1 <= o.col2 && o.col1 <= col2;
		}
	}

	boolean contains(int row, int col)
	{
		return parts.stream().anyMatch(p -> p.contains(row, col));
	}

	boolean overlaps(Part part)
	{
		return parts.stream().anyMatch(p -> p.overlaps(part));
	}

	/**
	 * @return the box that covers every square of the rectangle, or null if none does
	 */
	static GroupBox enclosing(List<GroupBox> boxes, Part part)
	{
		for (GroupBox box : boxes)
		{
			if (box.containsAll(part))
			{
				return box;
			}
		}
		return null;
	}

	boolean containsAll(Part part)
	{
		for (int row = part.row1; row <= part.row2; ++row)
		{
			for (int col = part.col1; col <= part.col2; ++col)
			{
				if (!contains(row, col))
				{
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Remove a rectangle's squares from this box. Each part it overlaps is split into up to four smaller
	 * rectangles around the hole.
	 */
	void subtract(Part cut)
	{
		List<Part> result = new ArrayList<>();
		for (Part p : parts)
		{
			if (!p.overlaps(cut))
			{
				result.add(p);
				continue;
			}

			// Strip above the cut
			if (p.row1 < cut.row1)
			{
				result.add(new Part(p.row1, p.col1, cut.row1 - 1, p.col2));
			}
			// Strip below the cut
			if (p.row2 > cut.row2)
			{
				result.add(new Part(cut.row2 + 1, p.col1, p.row2, p.col2));
			}
			// Strips left and right of the cut, between those
			int top = Math.max(p.row1, cut.row1);
			int bottom = Math.min(p.row2, cut.row2);
			if (p.col1 < cut.col1)
			{
				result.add(new Part(top, p.col1, bottom, cut.col1 - 1));
			}
			if (p.col2 > cut.col2)
			{
				result.add(new Part(top, cut.col2 + 1, bottom, p.col2));
			}
		}
		parts = result;
	}

	/**
	 * A box must be one connected shape. After a cut, keep only the largest connected piece (squares joined by a
	 * side, not just a corner) and drop any islands. On a tie, the piece nearest the top-left wins.
	 */
	void keepLargestPiece()
	{
		// Every square in the box, as row * ROW + col, in top-left first order
		TreeSet<Integer> cells = new TreeSet<>();
		for (Part p : parts)
		{
			for (int row = p.row1; row <= p.row2; ++row)
			{
				for (int col = p.col1; col <= p.col2; ++col)
				{
					cells.add(row * ROW + col);
				}
			}
		}

		Set<Integer> best = new HashSet<>();
		Set<Integer> seen = new HashSet<>();
		for (int start : cells)
		{
			if (!seen.add(start))
			{
				continue;
			}

			Set<Integer> piece = new HashSet<>();
			Deque<Integer> todo = new ArrayDeque<>();
			todo.add(start);
			piece.add(start);
			while (!todo.isEmpty())
			{
				int c = todo.poll();
				int col = Math.floorMod(c, ROW);
				int[] neighbours = {
					c - ROW, c + ROW,
					col > 0 ? c - 1 : Integer.MIN_VALUE,
					col < ROW - 1 ? c + 1 : Integer.MIN_VALUE,
				};
				for (int n : neighbours)
				{
					if (n != Integer.MIN_VALUE && cells.contains(n) && piece.add(n))
					{
						seen.add(n);
						todo.add(n);
					}
				}
			}

			// Strictly larger only, so an equal piece found later (further down/right) doesn't win
			if (piece.size() > best.size())
			{
				best = piece;
			}
		}

		if (best.size() == cells.size())
		{
			return;
		}

		// Rebuild the parts from the kept squares, one part per run of squares in a row
		List<Part> result = new ArrayList<>();
		TreeSet<Integer> kept = new TreeSet<>(best);
		Integer runStart = null;
		Integer prev = null;
		for (int c : kept)
		{
			boolean continues = prev != null && c == prev + 1 && Math.floorDiv(c, ROW) == Math.floorDiv(prev, ROW);
			if (!continues && runStart != null)
			{
				result.add(new Part(Math.floorDiv(runStart, ROW), Math.floorMod(runStart, ROW), Math.floorDiv(prev, ROW), Math.floorMod(prev, ROW)));
				runStart = null;
			}
			if (runStart == null)
			{
				runStart = c;
			}
			prev = c;
		}
		if (runStart != null)
		{
			result.add(new Part(Math.floorDiv(runStart, ROW), Math.floorMod(runStart, ROW), Math.floorDiv(prev, ROW), Math.floorMod(prev, ROW)));
		}
		parts = result;
	}

	/**
	 * @return the top-left square of the box, as {row, col}, where its label goes
	 */
	int[] labelCell()
	{
		int[] best = null;
		for (Part p : parts)
		{
			if (best == null || p.row1 < best[0] || (p.row1 == best[0] && p.col1 < best[1]))
			{
				best = new int[]{p.row1, p.col1};
			}
		}
		return best;
	}

	/**
	 * Add a newly drawn rectangle to a tab's boxes. If it lies entirely inside a box, its squares are cut out of that
	 * box (and a box left with no squares is removed). If it overlaps any existing boxes, it joins the first of them
	 * (and any other boxes it overlaps are merged in too). Otherwise it becomes a new box.
	 *
	 * @return the new box, or null if the rectangle was cut out of or merged into an existing box
	 */
	static GroupBox add(List<GroupBox> boxes, Part part, int color)
	{
		// A rectangle drawn entirely inside a box cuts those squares out of it
		GroupBox enclosing = enclosing(boxes, part);
		if (enclosing != null)
		{
			enclosing.subtract(part);
			enclosing.keepLargestPiece();
			if (enclosing.parts.isEmpty())
			{
				boxes.remove(enclosing);
			}
			return null;
		}

		GroupBox target = null;
		for (GroupBox box : new ArrayList<>(boxes))
		{
			if (!box.overlaps(part))
			{
				continue;
			}

			if (target == null)
			{
				target = box;
			}
			else
			{
				target.parts.addAll(box.parts);
				boxes.remove(box);
			}
		}

		if (target != null)
		{
			target.parts.add(part);
			return null;
		}

		GroupBox box = new GroupBox();
		box.parts.add(part);
		box.color = color;
		boxes.add(box);
		return box;
	}
}
