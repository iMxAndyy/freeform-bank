package com.freeformbank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import lombok.Value;

/**
 * Pure layout bookkeeping, kept free of RuneLite client classes so it can be unit tested.
 * <p>
 * A layout is an array of item ids, 8 per row, where -1 is an empty square.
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
		/** Items that were new to the tab and have just been given a square, in vanilla order */
		List<Integer> added;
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
	 * Each item in the tab keeps the squares holding exactly that item (more than one if it has been duplicated). Squares
	 * holding an item that has left the tab are taken over by another version of it still in the tab, if any (e.g. a
	 * glory with a different number of charges), and otherwise cleared. Items left with no square are new: each goes in the first empty
	 * square, or on the end if there isn't one, so nothing else moves.
	 *
	 * @param layout     the saved layout
	 * @param tabItems   the (canonical) item ids currently in the vanilla tab, in vanilla order
	 * @param variantKey maps an item id to a key shared by all versions of that item
	 */
	static Result sync(int[] layout, List<Integer> tabItems, IntUnaryOperator variantKey)
	{
		int[] l = layout.clone();
		boolean changed = false;

		// Tab items that don't have a square yet, in vanilla order
		Set<Integer> inTab = new HashSet<>(tabItems);
		Set<Integer> unplaced = new LinkedHashSet<>(tabItems);

		// 1. Exact matches (an item and any duplicates of it)
		List<Integer> unmatchedSquares = new ArrayList<>();
		for (int i = 0; i < l.length; ++i)
		{
			if (l[i] == EMPTY)
			{
				continue;
			}
			if (inTab.contains(l[i]))
			{
				unplaced.remove(l[i]);
			}
			else
			{
				unmatchedSquares.add(i);
			}
		}

		// 2. Another version of the same item takes over the squares (all of them, if it was duplicated); otherwise
		// the item has left the tab
		Map<Integer, Integer> replacements = new HashMap<>();
		for (int i : unmatchedSquares)
		{
			int old = l[i];
			Integer replacement = replacements.get(old);
			if (replacement == null)
			{
				replacement = EMPTY;
				int k = variantKey.applyAsInt(old);
				for (int id : unplaced)
				{
					if (variantKey.applyAsInt(id) == k)
					{
						replacement = id;
						break;
					}
				}
				unplaced.remove(replacement);
				replacements.put(old, replacement);
			}
			l[i] = replacement;
			changed = true;
		}

		// 3. New items fill the first empty squares, then go on the end
		List<Integer> added = new ArrayList<>(unplaced);
		int pos = 0;
		for (int id : added)
		{
			while (pos < l.length && l[pos] != EMPTY)
			{
				++pos;
			}
			if (pos >= l.length)
			{
				l = pad(l, l.length + 1);
			}
			l[pos] = id;
			changed = true;
		}

		// 4. Trim empty squares off the end
		int last = l.length - 1;
		while (last >= 0 && l[last] == EMPTY)
		{
			--last;
		}
		if (last + 1 != l.length)
		{
			l = Arrays.copyOf(l, last + 1);
			changed = true;
		}

		return new Result(l, added, changed);
	}

	/**
	 * Duplicate the item at a square: the copy goes in the first empty square after it, or on the end.
	 *
	 * @return the new layout
	 */
	static int[] addCopy(int[] layout, int pos)
	{
		if (pos < 0 || pos >= layout.length || layout[pos] == EMPTY)
		{
			return layout;
		}
		int at = pos + 1;
		while (at < layout.length && layout[at] != EMPTY)
		{
			++at;
		}
		int[] l = at < layout.length ? layout.clone() : pad(layout, at + 1);
		l[at] = layout[pos];
		return l;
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


	private static int[] pad(int[] l, int size)
	{
		int[] n = Arrays.copyOf(l, size);
		Arrays.fill(n, l.length, size, EMPTY);
		return n;
	}


}
