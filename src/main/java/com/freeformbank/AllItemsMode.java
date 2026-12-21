package com.freeformbank;

import lombok.RequiredArgsConstructor;

/**
 * How the bank's "all items" tab works with freeform. Public because RuneLite reads it for the settings panel.
 */
@RequiredArgsConstructor
public enum AllItemsMode
{
	/** The game's own all-items view, untouched */
	NORMAL("Normal"),
	/**
	 * Only the items at the top of all-items (those not in any of tabs 1-9), laid out freely like any other tab.
	 * The other tabs' sections are hidden.
	 */
	SEPARATE("Separate tab"),
	/**
	 * The items not in any tab, then each tab's own freeform layout below them, one after another with a divider
	 * between each.
	 */
	COMBINED("Combined view");

	private final String name;

	@Override
	public String toString()
	{
		return name;
	}
}
