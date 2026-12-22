package com.freeformbank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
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
	/** Item ids are below this */
	private static final int ITEM_SPAN = 1_000_000;
	/**
	 * A duplicate of an item that's in another tab is kept in a layout as this minus the item's id (so it can never
	 * clash with a real item, an empty square or a filler)
	 */
	private static final int LINKED = -ITEM_SPAN;
	/**
	 * Some items don't stack, so the bank can hold the same item in more than one slot. The first is kept in a layout
	 * by its id, the n-th after it as this minus n * {@link #ITEM_SPAN} minus its id, so each has its own square.
	 */
	private static final int REPEAT = -10 * ITEM_SPAN;

	/**
	 * @return how the n-th repeat (1 for the second slot holding it) of a non-stacking item is kept in a layout
	 */
	static int repeat(int itemId, int n)
	{
		return n <= 0 ? itemId : REPEAT - n * ITEM_SPAN - itemId;
	}

	static boolean isRepeat(int id)
	{
		return id <= REPEAT;
	}

	/**
	 * @return how a duplicate of an item from another tab is kept in a layout
	 */
	static int linked(int itemId)
	{
		return LINKED - itemId;
	}

	/**
	 * @return whether a square holds a duplicate of an item from another tab
	 */
	static boolean isLinked(int id)
	{
		return id <= LINKED && id > REPEAT;
	}

	/**
	 * @return the item a square stands for: itself, or the item a duplicate from another tab or a repeat is of
	 */
	static int itemOf(int id)
	{
		if (isRepeat(id))
		{
			return (REPEAT - id) % ITEM_SPAN;
		}
		return isLinked(id) ? LINKED - id : id;
	}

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
		return sync(layout, tabItems, variantKey, pos -> false);
	}

	/**
	 * As {@link #sync(int[], List, IntUnaryOperator)}, but new items skip the squares {@code reserved} says no (e.g.
	 * squares inside a group box, so new items never land in a category until they're put there).
	 */
	static Result sync(int[] layout, List<Integer> tabItems, IntUnaryOperator variantKey, IntPredicate reserved)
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
			if (l[i] == EMPTY || isLinked(l[i]))
			{
				// Duplicates of other tabs' items are looked after by the plugin, which knows the whole bank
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

		// 3. New items fill the first empty squares that aren't reserved, then go on the end (past any reserved
		// squares there too)
		List<Integer> added = new ArrayList<>(unplaced);
		int pos = 0;
		for (int id : added)
		{
			while ((pos < l.length && l[pos] != EMPTY) || reserved.test(pos))
			{
				++pos;
			}
			if (pos >= l.length)
			{
				l = pad(l, pos + 1);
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
	 * Find what duplicates in other tabs should become when their item has turned into another version of itself (e.g.
	 * a glory with a different number of charges), so they follow it like the item's own square does. A version with no
	 * square in any layout is preferred, as that's the one that has just appeared: so run this before any
	 * {@link #sync}.
	 *
	 * @param layouts    every tab's saved layout
	 * @param bankItems  the layout ids of everything in the bank
	 * @param variantKey maps an item id to a key shared by all versions of that item
	 * @return the item each duplicate is now of, by the item it was of; only those that have changed
	 */
	static Map<Integer, Integer> newVersions(Collection<int[]> layouts, Collection<Integer> bankItems,
		IntUnaryOperator variantKey)
	{
		Set<Integer> inBank = new LinkedHashSet<>(bankItems);
		Set<Integer> gone = new LinkedHashSet<>();
		Set<Integer> haveSquare = new HashSet<>();
		for (int[] layout : layouts)
		{
			for (int id : layout)
			{
				if (!isLinked(id))
				{
					haveSquare.add(id);
				}
				else if (!inBank.contains(itemOf(id)))
				{
					gone.add(itemOf(id));
				}
			}
		}

		Map<Integer, Integer> versions = new HashMap<>();
		for (int old : gone)
		{
			int key = variantKey.applyAsInt(old);
			for (int id : inBank)
			{
				// Negative ids are fillers and repeats, which duplicates are never of
				if (id < 0 || variantKey.applyAsInt(id) != key)
				{
					continue;
				}
				if (!haveSquare.contains(id))
				{
					versions.put(old, id);
					break;
				}
				versions.putIfAbsent(old, id);
			}
		}
		return versions;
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
	 * Put an item on a square if it's free, otherwise on the next free square after it (or on the end).
	 *
	 * @param at the square wanted, or -1 for the first free square
	 * @return the new layout
	 */
	static int[] place(int[] layout, int at, int id)
	{
		int pos = Math.max(0, at);
		while (pos < layout.length && layout[pos] != EMPTY)
		{
			++pos;
		}
		int[] l = pos < layout.length ? layout.clone() : pad(layout, pos + 1);
		l[pos] = id;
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
