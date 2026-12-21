package com.freeformbank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import lombok.Value;

/**
 * Pure layout bookkeeping, kept free of RuneLite client classes so it can be unit tested.
 * <p>
 * A layout is an array of item ids, 8 per row, where -1 is an empty square. The first
 * {@code unsortedRows} rows are the "unsorted" area that newly arrived items are put in.
 */
final class LayoutSync
{
	static final int ROW = 8;
	static final int EMPTY = -1;

	private LayoutSync()
	{
	}

	@Value
	static class Result
	{
		int[] layout;
		int unsortedRows;
		boolean changed;
	}

	/**
	 * Build a brand new layout from the items in a vanilla tab, in their vanilla order.
	 */
	static int[] initial(List<Integer> tabItems)
	{
		return new LinkedHashSet<>(tabItems).stream()
			.mapToInt(Integer::intValue)
			.toArray();
	}

	/**
	 * Bring a saved layout up to date with what is actually in the vanilla tab.
	 * <p>
	 * Each item in the tab is matched to one square: first to a square holding exactly that item, then to a square
	 * holding another version of it (e.g. a glory with a different number of charges), which is updated in place.
	 * Squares left with no match are cleared, and items left with no square are new and go in the unsorted rows.
	 *
	 * @param layout       the saved layout
	 * @param unsortedRows how many rows at the top are the unsorted area
	 * @param tabItems     the (canonical) item ids currently in the vanilla tab, in vanilla order
	 * @param variantKey   maps an item id to a key shared by all versions of that item
	 */
	static Result sync(int[] layout, int unsortedRows, List<Integer> tabItems, IntUnaryOperator variantKey)
	{
		int unsortedSize = unsortedRows * ROW;
		int[] l = layout.length >= unsortedSize ? layout.clone() : pad(layout, unsortedSize);
		boolean changed = l.length != layout.length;

		// Tab items that don't have a square yet, in vanilla order
		Set<Integer> unplaced = new LinkedHashSet<>(tabItems);

		// 1. Exact matches
		List<Integer> unmatchedSquares = new ArrayList<>();
		for (int i = 0; i < l.length; ++i)
		{
			if (l[i] == EMPTY)
			{
				continue;
			}
			if (!unplaced.remove(l[i]))
			{
				unmatchedSquares.add(i);
			}
		}

		// 2. Another version of the same item takes over the square; otherwise the item has left the tab
		for (int i : unmatchedSquares)
		{
			int k = variantKey.applyAsInt(l[i]);
			Integer match = null;
			for (int id : unplaced)
			{
				if (variantKey.applyAsInt(id) == k)
				{
					match = id;
					break;
				}
			}

			if (match != null)
			{
				unplaced.remove(match);
				l[i] = match;
			}
			else
			{
				l[i] = EMPTY;
			}
			changed = true;
		}

		Collection<Integer> newItems = unplaced;

		// 3. Put new items in the unsorted rows at the top, adding rows (and pushing everything else down) as needed.
		if (!newItems.isEmpty())
		{
			int free = 0;
			for (int i = 0; i < unsortedRows * ROW; ++i)
			{
				if (l[i] == EMPTY)
				{
					++free;
				}
			}

			int missing = newItems.size() - free;
			if (missing > 0)
			{
				int addRows = (missing + ROW - 1) / ROW;
				l = insertRows(l, unsortedRows, addRows);
				unsortedRows += addRows;
			}

			int pos = 0;
			for (int id : newItems)
			{
				while (l[pos] != EMPTY)
				{
					++pos;
				}
				l[pos] = id;
			}
			changed = true;
		}

		// 4. Remove unsorted rows that have been emptied, shuffling everything back up.
		for (int row = unsortedRows - 1; row >= 0; --row)
		{
			if (rowEmpty(l, row))
			{
				l = removeRow(l, row);
				--unsortedRows;
				changed = true;
			}
		}

		return new Result(l, unsortedRows, changed);
	}

	/**
	 * Move the item at one square to another, the way the bank's own Swap / Insert setting works.
	 * <p>
	 * Swap exchanges the two squares. Insert puts the item at the target and shuffles the items in between along
	 * by one, stopping at the first gap, so gaps elsewhere in the layout are kept.
	 *
	 * @return the new layout (longer than before if the target is past the end)
	 */
	static int[] move(int[] layout, int from, int to, boolean insert)
	{
		int[] l = layout.length > Math.max(from, to) ? layout.clone() : pad(layout, Math.max(from, to) + 1);
		if (from == to || l[from] == EMPTY)
		{
			return l;
		}

		if (!insert)
		{
			int item = l[from];
			l[from] = l[to];
			l[to] = item;
			return l;
		}

		int item = l[from];
		if (from < to)
		{
			// Shift items between back by one, up to the nearest gap before the target
			int i = to;
			while (i > from && l[i] != EMPTY)
			{
				--i;
			}
			l[from] = EMPTY;
			System.arraycopy(l, i + 1, l, i, to - i);
		}
		else
		{
			// Shift items between forward by one, up to the nearest gap after the target
			int i = to;
			while (i < from && l[i] != EMPTY)
			{
				++i;
			}
			l[from] = EMPTY;
			System.arraycopy(l, to, l, to + 1, i - to);
		}
		l[to] = item;
		return l;
	}

	private static boolean rowEmpty(int[] l, int row)
	{
		for (int i = row * ROW; i < (row + 1) * ROW && i < l.length; ++i)
		{
			if (l[i] != EMPTY)
			{
				return false;
			}
		}
		return true;
	}

	private static int[] pad(int[] l, int size)
	{
		int[] n = Arrays.copyOf(l, size);
		Arrays.fill(n, l.length, size, EMPTY);
		return n;
	}

	private static int[] insertRows(int[] l, int atRow, int rows)
	{
		int at = Math.min(atRow * ROW, l.length);
		int add = rows * ROW;
		int[] n = new int[l.length + add];
		System.arraycopy(l, 0, n, 0, at);
		Arrays.fill(n, at, at + add, EMPTY);
		System.arraycopy(l, at, n, at + add, l.length - at);
		return n;
	}

	private static int[] removeRow(int[] l, int row)
	{
		int from = row * ROW;
		if (from >= l.length)
		{
			return l;
		}
		int to = Math.min(from + ROW, l.length);
		int[] n = new int[l.length - (to - from)];
		System.arraycopy(l, 0, n, 0, from);
		System.arraycopy(l, to, n, from, l.length - to);
		return n;
	}
}
