package com.freeformbank;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;
import org.junit.Test;

public class LayoutSyncTest
{
	private static final int E = LayoutSync.EMPTY;
	private static final IntUnaryOperator ID = i -> i;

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
	public void nothingChanged()
	{
		int[] layout = {1, E, 2, E, E, E, E, E, 3};
		LayoutSync.Result r = LayoutSync.sync(layout, 0, tab(1, 2, 3), ID);
		assertFalse(r.isChanged());
		assertArrayEquals(layout, r.getLayout());
		assertEquals(0, r.getUnsortedRows());
	}

	@Test
	public void newItemPushesEverythingDownARow()
	{
		int[] layout = {1, E, 2};
		LayoutSync.Result r = LayoutSync.sync(layout, 0, tab(1, 2, 7), ID);
		assertTrue(r.isChanged());
		assertEquals(1, r.getUnsortedRows());
		assertArrayEquals(new int[]{7, E, E, E, E, E, E, E, 1, E, 2}, r.getLayout());
	}

	@Test
	public void secondNewItemJoinsExistingUnsortedRow()
	{
		int[] layout = {7, E, E, E, E, E, E, E, 1, E, 2};
		LayoutSync.Result r = LayoutSync.sync(layout, 1, tab(1, 2, 7, 8), ID);
		assertEquals(1, r.getUnsortedRows());
		assertArrayEquals(new int[]{7, 8, E, E, E, E, E, E, 1, E, 2}, r.getLayout());
	}

	@Test
	public void manyNewItemsUseMultipleRows()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1}, 0, tab(1, 10, 11, 12, 13, 14, 15, 16, 17, 18), ID);
		assertEquals(2, r.getUnsortedRows());
		assertArrayEquals(new int[]{10, 11, 12, 13, 14, 15, 16, 17, 18, E, E, E, E, E, E, E, 1}, r.getLayout());
	}

	@Test
	public void emptiedUnsortedRowIsRemoved()
	{
		// The player dragged 7 from the unsorted row down next to 2
		int[] layout = {E, E, E, E, E, E, E, E, 1, 7, 2};
		LayoutSync.Result r = LayoutSync.sync(layout, 1, tab(1, 2, 7), ID);
		assertTrue(r.isChanged());
		assertEquals(0, r.getUnsortedRows());
		assertArrayEquals(new int[]{1, 7, 2}, r.getLayout());
	}

	@Test
	public void unsortedRowStaysWhileNotEmpty()
	{
		int[] layout = {E, E, 8, E, E, E, E, E, 1, 7, 2};
		LayoutSync.Result r = LayoutSync.sync(layout, 1, tab(1, 2, 7, 8), ID);
		assertFalse(r.isChanged());
		assertEquals(1, r.getUnsortedRows());
	}

	@Test
	public void itemThatLeftTheTabIsCleared()
	{
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 2, 3}, 0, tab(1, 3), ID);
		assertTrue(r.isChanged());
		assertArrayEquals(new int[]{1, E, 3}, r.getLayout());
	}

	@Test
	public void variantKeepsItsSquare()
	{
		// 101 and 102 are charge variants of the same item: they share key 100
		IntUnaryOperator key = i -> i >= 100 ? 100 : i;
		LayoutSync.Result r = LayoutSync.sync(new int[]{1, 101}, 0, tab(1, 102), key);
		// The new version takes over the old version's square, instead of going to the unsorted row
		assertArrayEquals(new int[]{1, 102}, r.getLayout());
		assertEquals(0, r.getUnsortedRows());
	}

	@Test
	public void lastUnsortedItemWithdrawnRemovesRow()
	{
		int[] layout = {7, E, E, E, E, E, E, E, 1};
		LayoutSync.Result r = LayoutSync.sync(layout, 1, tab(1), ID);
		assertEquals(0, r.getUnsortedRows());
		assertArrayEquals(new int[]{1}, r.getLayout());
	}

	// 101-104 are versions of the same item (like potion doses): they share key 100
	private static final IntUnaryOperator VARIANTS = i -> i >= 100 ? 100 : i;

	@Test
	public void initialKeepsEveryVersionOfAnItem()
	{
		assertArrayEquals(new int[]{1, 104, 2, 103}, LayoutSync.initial(tab(1, 104, 2, 103)));
	}

	@Test
	public void twoVersionsInOneTabBothKeepTheirSquares()
	{
		int[] layout = {104, E, 103, 1};
		LayoutSync.Result r = LayoutSync.sync(layout, 0, tab(104, 103, 1), VARIANTS);
		assertFalse(r.isChanged());
		assertArrayEquals(layout, r.getLayout());
	}

	@Test
	public void exactMatchWinsOverVersionMatch()
	{
		// 104 was used up and became 103, which already had its own square: 104's square is cleared
		LayoutSync.Result r = LayoutSync.sync(new int[]{104, 103}, 0, tab(103), VARIANTS);
		assertArrayEquals(new int[]{E, 103}, r.getLayout());
		assertEquals(0, r.getUnsortedRows());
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
}
