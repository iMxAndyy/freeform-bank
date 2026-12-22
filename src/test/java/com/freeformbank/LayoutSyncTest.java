package com.freeformbank;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntUnaryOperator;
import org.junit.Test;

public class LayoutSyncTest
{
	private static final int E = LayoutSync.EMPTY;
	private static final IntUnaryOperator ID = i -> i;
	// 101-104 are versions of the same item (like potion doses): they share key 100
	private static final IntUnaryOperator VARIANTS = i -> i >= 100 ? 100 : i;

	private static List<Integer> tab(Integer... ids)
	{
		return Arrays.asList(ids);
	}

	@Test
	public void initialKeepsVanillaOrder()
	{
		assertArrayEquals(new int[]{5, 3, 9}, LayoutSync.initial(tab(5, 3, 9)));
	}

	@Test
	public void initialKeepsEveryVersionOfAnItem()
	{
		assertArrayEquals(new int[]{1, 104, 2, 103}, LayoutSync.initial(tab(1, 104, 2, 103)));
	}

	@Test
	public void nothingChanged()
	{
		int[] layout = {1, E, 2, E, E, E, E, E, 3};
		LayoutSync.Result r = LayoutSync.sync(layout, tab(1, 2, 3), ID);
		assertFalse(r.isChanged());
		assertArrayEquals(layout, r.getLayout());
		assertTrue(r.getAdded().isEmpty());
	}

	@Test
	public void newItemTakesTheFirstFreeSquare()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, E, 2}, tab(1, 2, 7), ID);
		assertTrue(r.isChanged());
		assertArrayEquals(new int[]{1, 7, 2}, r.getLayout());
		assertEquals(Collections.singletonList(7), r.getAdded());
	}

	@Test
	public void newItemsGoOnTheEndWhenThereAreNoGaps()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 2}, tab(1, 2, 7, 8), ID);
		assertArrayEquals(new int[]{1, 2, 7, 8}, r.getLayout());
		assertEquals(Arrays.asList(7, 8), r.getAdded());
	}

	@Test
	public void newItemsFillGapsThenTheEnd()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{E, 1, E, 2}, tab(1, 2, 7, 8, 9), ID);
		assertArrayEquals(new int[]{7, 1, 8, 2, 9}, r.getLayout());
	}

	@Test
	public void itemThatLeftTheTabIsCleared()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 2, 3}, tab(1, 3), ID);
		assertTrue(r.isChanged());
		assertArrayEquals(new int[]{1, E, 3}, r.getLayout());
	}

	@Test
	public void emptySquaresAtTheEndAreTrimmed()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 2, 3}, tab(1), ID);
		assertArrayEquals(new int[]{1}, r.getLayout());
	}

	@Test
	public void variantKeepsItsSquare()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 101}, tab(1, 102), VARIANTS);
		// The new version takes over the old version's square, and isn't counted as new
		assertArrayEquals(new int[]{1, 102}, r.getLayout());
		assertTrue(r.getAdded().isEmpty());
	}

	@Test
	public void twoVersionsInOneTabBothKeepTheirSquares()
	{
		int[] layout = {104, E, 103, 1};
		LayoutSync.Result r = LayoutSync.sync(layout, tab(104, 103, 1), VARIANTS);
		assertFalse(r.isChanged());
		assertArrayEquals(layout, r.getLayout());
	}

	@Test
	public void exactMatchWinsOverVersionMatch()
	{
		// 104 was used up and became 103, which already had its own square: 104's square is cleared
		LayoutSync.Result r = LayoutSync.sync(new int[]{104, 103}, tab(103), VARIANTS);
		assertArrayEquals(new int[]{E, 103}, r.getLayout());
	}

	@Test
	public void swapExchangesSquares()
	{
		assertArrayEquals(new int[]{3, 2, 1}, LayoutSync.move(new int[]{1, 2, 3}, 0, 2, false));
	}

	@Test
	public void moveIntoAGap()
	{
		assertArrayEquals(new int[]{E, 2, 1}, LayoutSync.move(new int[]{1, 2, E}, 0, 2, false));
		assertArrayEquals(new int[]{E, 2, 1}, LayoutSync.move(new int[]{1, 2, E}, 0, 2, true));
	}

	@Test
	public void moveBeyondTheEndGrowsTheLayout()
	{
		assertArrayEquals(new int[]{E, 2, E, E, 1}, LayoutSync.move(new int[]{1, 2}, 0, 4, false));
	}

	@Test
	public void insertForwardShufflesBackToTheGap()
	{
		// Moving 1 to where 4 is: 2..4 shift back, the gap at index 4 is untouched
		assertArrayEquals(new int[]{2, 3, 4, 1, E, 5}, LayoutSync.move(new int[]{1, 2, 3, 4, E, 5}, 0, 3, true));
	}

	@Test
	public void insertBackwardShufflesForwardToTheGap()
	{
		// Moving 5 to index 0: items shift forward only as far as the first gap
		assertArrayEquals(new int[]{5, 1, 2, E, 4, E}, LayoutSync.move(new int[]{1, 2, E, E, 4, 5}, 5, 0, true));
	}

	@Test
	public void duplicatesAreKept()
	{
		int[] layout = {1, 2, 1, E, 1};
		LayoutSync.Result r = LayoutSync.sync(layout, Arrays.asList(1, 2), id -> id);
		assertArrayEquals(layout, r.getLayout());
		assertFalse(r.isChanged());
	}

	@Test
	public void allCopiesOfAnItemThatLeftAreCleared()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 2, 1}, Arrays.asList(2), id -> id);
		assertArrayEquals(new int[]{E, 2}, r.getLayout());
	}

	@Test
	public void aNewVersionTakesOverEveryCopy()
	{
		// 10 and 11 are versions of the same item
		LayoutSync.Result r = LayoutSync.sync(new int[]{10, 2, 10}, Arrays.asList(2, 11), id -> id / 10);
		assertArrayEquals(new int[]{11, 2, 11}, r.getLayout());
		assertTrue(r.getAdded().isEmpty());
	}

	@Test
	public void copyGoesInTheNextFreeSquare()
	{
		assertArrayEquals(new int[]{1, 2, 1, 3}, LayoutSync.addCopy(new int[]{1, 2, E, 3}, 0));
		assertArrayEquals(new int[]{1, 2, 2}, LayoutSync.addCopy(new int[]{1, 2}, 1));
	}

	@Test
	public void copiesOfOtherTabsItemsAreLeftAlone()
	{
		int other = LayoutSync.linked(5);
		int[] layout = {1, other, E, 2};
		LayoutSync.Result r = LayoutSync.sync(layout, Arrays.asList(1, 2, 3), id -> id);
		// The new item takes the empty square, not the copy's
		assertArrayEquals(new int[]{1, other, 3, 2}, r.getLayout());
		assertEquals(5, LayoutSync.itemOf(other));
		assertTrue(LayoutSync.isLinked(other));
		assertFalse(LayoutSync.isLinked(5));
	}

	@Test
	public void copiesInOtherTabsFollowTheirItemsVersion()
	{
		List<int[]> layouts = Arrays.asList(new int[]{1, 101}, new int[]{2, LayoutSync.linked(101)});
		// 101 is now 102
		assertEquals(Collections.singletonMap(101, 102), LayoutSync.newVersions(layouts, tab(1, 102, 2), VARIANTS));
		// Still there, or gone altogether: nothing to follow
		assertTrue(LayoutSync.newVersions(layouts, tab(1, 101, 102, 2), VARIANTS).isEmpty());
		assertTrue(LayoutSync.newVersions(layouts, tab(1, 2), VARIANTS).isEmpty());
	}

	@Test
	public void copiesFollowTheVersionThatJustAppeared()
	{
		// 103 already had its own square, so 101 must have become 104
		List<int[]> layouts = Arrays.asList(new int[]{103, 101}, new int[]{LayoutSync.linked(101)});
		assertEquals(Collections.singletonMap(101, 104), LayoutSync.newVersions(layouts, tab(103, 104), VARIANTS));
		// With no new version, any other will do
		assertEquals(Collections.singletonMap(101, 103), LayoutSync.newVersions(layouts, tab(103), VARIANTS));
	}

	@Test
	public void placeUsesTheSquareOrTheNextFreeOne()
	{
		assertArrayEquals(new int[]{1, 9, 2}, LayoutSync.place(new int[]{1, E, 2}, 1, 9));
		assertArrayEquals(new int[]{1, E, 2, 9}, LayoutSync.place(new int[]{1, E, 2}, 2, 9));
		assertArrayEquals(new int[]{1, E, 2, E, E, 9}, LayoutSync.place(new int[]{1, E, 2}, 5, 9));
		assertArrayEquals(new int[]{1, 9, 2}, LayoutSync.place(new int[]{1, E, 2}, -1, 9));
	}

	@Test
	public void repeatsOfANonStackingItemAreDistinct()
	{
		int second = LayoutSync.repeat(4151, 1);
		int third = LayoutSync.repeat(4151, 2);
		assertEquals(4151, LayoutSync.repeat(4151, 0));
		assertTrue(second != third && second != 4151);
		assertEquals(4151, LayoutSync.itemOf(second));
		assertEquals(4151, LayoutSync.itemOf(third));
		assertTrue(LayoutSync.isRepeat(second));
		assertFalse(LayoutSync.isLinked(second));
		assertFalse(LayoutSync.isRepeat(LayoutSync.linked(4151)));

		// Each has its own square, and moving one leaves the other alone
		int[] layout = {4151, E, second};
		LayoutSync.Result r = LayoutSync.sync(layout, Arrays.asList(4151, second), id -> id);
		assertArrayEquals(layout, r.getLayout());
		assertArrayEquals(new int[]{4151, second, E}, LayoutSync.move(layout, 2, 1, false));
	}

	@Test
	public void newItemsSkipReservedSquares()
	{
		// Squares 1 and 2 are inside a box; 4 and 5 are too, past the end of the layout
		java.util.function.IntPredicate inBox = pos -> pos == 1 || pos == 2 || pos == 4 || pos == 5;
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, E, E, E}, Arrays.asList(1, 7, 8), id -> id, inBox);
		assertArrayEquals(new int[]{1, E, E, 7, E, E, 8}, r.getLayout());
		assertEquals(Arrays.asList(7, 8), r.getAdded());
	}
}
