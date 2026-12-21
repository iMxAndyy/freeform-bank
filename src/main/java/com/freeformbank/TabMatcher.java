package com.freeformbank;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Works out whether vanilla tabs were moved (swapped, inserted elsewhere, or shifted along when a tab was emptied),
 * by comparing what each tab holds now with what each tab held before. Pure logic, so it can be unit tested.
 */
final class TabMatcher
{
	private TabMatcher()
	{
	}

	/**
	 * Match each tab to the tab whose items it now holds.
	 * <p>
	 * Tab t is matched to old tab o when most of t's items came from o, and most of o's items are now in t. Tabs
	 * don't share items, so each tab can match at most one old tab.
	 *
	 * @param before item ids in each tab before, index 1 to n (index 0 unused)
	 * @param after  item ids in each tab now, same indexing
	 * @return for each tab now, the tab its items came from (0 if none), or null if no tab moved
	 */
	static int[] match(List<Set<Integer>> before, List<Set<Integer>> after)
	{
		int n = after.size() - 1;
		int[] source = new int[n + 1];
		boolean moved = false;

		for (int t = 1; t <= n; ++t)
		{
			Set<Integer> now = after.get(t);
			if (now.isEmpty())
			{
				continue;
			}

			for (int o = 1; o < before.size(); ++o)
			{
				Set<Integer> old = before.get(o);
				if (old.isEmpty())
				{
					continue;
				}

				int overlap = overlap(now, old);
				if (overlap * 2 > now.size() && overlap * 2 > old.size())
				{
					source[t] = o;
					moved |= o != t;
					break;
				}
			}
		}

		return moved ? source : null;
	}

	/**
	 * @return the tabs whose saved data should be cleared: their own items moved to another tab and nothing
	 * replaced them (e.g. the last tab after the tabs shifted down to fill a gap)
	 */
	static Set<Integer> emptied(int[] source)
	{
		Set<Integer> movedAway = new HashSet<>();
		for (int t = 1; t < source.length; ++t)
		{
			if (source[t] != 0 && source[t] != t)
			{
				movedAway.add(source[t]);
			}
		}

		Set<Integer> emptied = new HashSet<>();
		for (int t = 1; t < source.length; ++t)
		{
			if (source[t] == 0 && movedAway.contains(t))
			{
				emptied.add(t);
			}
		}
		return emptied;
	}

	private static int overlap(Set<Integer> a, Set<Integer> b)
	{
		Set<Integer> small = a.size() <= b.size() ? a : b;
		Set<Integer> large = small == a ? b : a;
		int n = 0;
		for (int id : small)
		{
			if (large.contains(id))
			{
				++n;
			}
		}
		return n;
	}
}
