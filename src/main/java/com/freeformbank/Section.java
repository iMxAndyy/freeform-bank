package com.freeformbank;

import lombok.Value;

/**
 * Where one tab's freeform layout sits in the bank's item area. A normal freeform tab is one section filling the whole
 * area. The combined all-items view stacks several, one per tab, with a divider between them.
 */
@Value
class Section
{
	/** Space between two sections, where the divider is drawn */
	static final int GAP = 14;

	/** The tab whose layout and boxes this is (1-9, or {@link FreeformBankPlugin#ALL_ITEMS}) */
	int tab;
	/** How far down the item area (unscrolled) the section's first row starts */
	int originY;
	/** How many rows the section has, or 0 for no limit */
	int rows;
	/** How tall a strip of the item area belongs to the section (its rows and the gap below), or 0 for no limit */
	int span;

	/**
	 * @return a section filling the whole item area
	 */
	static Section whole(int tab)
	{
		return new Section(tab, 0, 0, 0);
	}
}
