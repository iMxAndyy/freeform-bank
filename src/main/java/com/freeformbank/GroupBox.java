package com.freeformbank;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * A labelled box drawn around a group of bank squares. A box is made of one or more rectangular parts, so drawing a
 * new rectangle that overlaps a box grows that box (into an L shape, for example) instead of making a second,
 * overlapping box.
 * <p>
 * Rows are counted from the top of the tab's sorted area, so boxes move down together with the items when unsorted
 * rows are added above them.
 */
@Data
class GroupBox
{
	private List<Part> parts = new ArrayList<>();
	private String label = "";
	private int color;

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
	 * Add a newly drawn rectangle to a tab's boxes. If it overlaps any existing boxes, it joins the first of them (and
	 * any other boxes it overlaps are merged in too). Otherwise it becomes a new box.
	 *
	 * @return the new box, or null if the rectangle was merged into an existing box
	 */
	static GroupBox add(List<GroupBox> boxes, Part part, int color)
	{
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
