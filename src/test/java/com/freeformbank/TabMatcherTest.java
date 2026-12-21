package com.freeformbank;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class TabMatcherTest
{
	/** Tabs 1..n; each argument is one tab's items */
	@SafeVarargs
	private static List<Set<Integer>> tabs(List<Integer>... contents)
	{
		List<Set<Integer>> l = new ArrayList<>();
		l.add(Collections.emptySet());
		for (List<Integer> c : contents)
		{
			l.add(new HashSet<>(c));
		}
		return l;
	}

	private static final List<Integer> A = Arrays.asList(1, 2, 3);
	private static final List<Integer> B = Arrays.asList(10, 11, 12, 13);
	private static final List<Integer> C = Arrays.asList(20, 21);
	private static final List<Integer> NONE = Collections.emptyList();

	@Test
	public void unchangedTabsAreNotAMove()
	{
		assertNull(TabMatcher.match(tabs(A, B, C), tabs(A, B, C)));
	}

	@Test
	public void itemMovedBetweenTabsIsNotAMove()
	{
		// 3 moved from tab 1 to tab 2
		assertNull(TabMatcher.match(tabs(A, B, C), tabs(Arrays.asList(1, 2), Arrays.asList(10, 11, 12, 13, 3), C)));
	}

	@Test
	public void swapTwoTabs()
	{
		int[] source = TabMatcher.match(tabs(A, B, C), tabs(B, A, C));
		assertArrayEquals(new int[]{0, 2, 1, 3}, source);
		assertTrue(TabMatcher.emptied(source).isEmpty());
	}

	@Test
	public void insertTabFurtherAlongShiftsOthers()
	{
		// Tab 1 moved to position 3: tabs 2 and 3 shift left
		int[] source = TabMatcher.match(tabs(A, B, C), tabs(B, C, A));
		assertArrayEquals(new int[]{0, 2, 3, 1}, source);
	}

	@Test
	public void emptiedTabShiftsLaterTabsDown()
	{
		// Tab 1 emptied: B and C move down, tab 3 ends up empty
		int[] source = TabMatcher.match(tabs(A, B, C), tabs(B, C, NONE));
		assertArrayEquals(new int[]{0, 2, 3, 0}, source);
		assertEquals(Collections.singleton(3), TabMatcher.emptied(source));
	}

	@Test
	public void swapWithSmallChangesStillMatches()
	{
		// Swapped, and one item in B became something else (e.g. a placeholder id)
		int[] source = TabMatcher.match(tabs(A, B), tabs(Arrays.asList(10, 11, 12, 99), A));
		assertArrayEquals(new int[]{0, 2, 1}, source);
	}
}
