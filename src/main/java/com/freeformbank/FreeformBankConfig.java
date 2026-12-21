package com.freeformbank;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(FreeformBankConfig.GROUP)
public interface FreeformBankConfig extends Config
{
	String GROUP = "freeformbank";

	// Switched with the Freeform button on the bank; kept here (hidden) so it's remembered between sessions
	@ConfigItem(
		keyName = "enabled",
		name = "Use freeform view",
		description = "Show bank tabs in the freeform layout view. Switched with the Freeform button on the bank.",
		hidden = true
	)
	default boolean enabled()
	{
		return true;
	}

	@ConfigItem(
		keyName = "enabled",
		name = "",
		description = ""
	)
	void enabled(boolean enabled);

	@ConfigItem(
		keyName = "highlightNewItems",
		name = "Highlight new items",
		description = "Outline items newly added to a tab (they go in the first free square) until you move them",
		position = 1
	)
	default boolean highlightNewItems()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "newItemColor",
		name = "New item highlight colour",
		description = "Colour of the outline around new items",
		position = 2
	)
	default Color newItemColor()
	{
		return new Color(255, 152, 31, 220);
	}

	@Alpha
	@ConfigItem(
		keyName = "newBoxColor",
		name = "New group box colour",
		description = "Colour given to newly drawn group boxes (hold Ctrl and drag over the bank). "
			+ "Each box's colour can be changed by holding Ctrl and right-clicking it.",
		position = 3
	)
	default Color boxColor()
	{
		// A dull grey: a plain, subtle starting point to customise from
		return new Color(112, 112, 112);
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "boxImageOpacity",
		name = "Box image opacity",
		description = "How strongly background images behind group boxes are shown",
		position = 4
	)
	default int boxImageOpacity()
	{
		return 60;
	}

	@ConfigItem(
		keyName = "boxImageFit",
		name = "Box image fit",
		description = "How background images fit their box: fill it and crop the edges, stretch to the box's shape, "
			+ "or show the whole image with clear space above/below or at the sides",
		position = 5
	)
	default ImageFit boxImageFit()
	{
		return ImageFit.FILL;
	}

	@ConfigItem(
		keyName = "newBoxBorderStyle",
		name = "Box border style",
		description = "The border new group boxes get, and boxes that haven't been given their own. "
			+ "Change a box's border by holding Ctrl and right-clicking it.",
		position = 6
	)
	default BorderStyle defaultBorderStyle()
	{
		return BorderStyle.SIMPLE;
	}

	@ConfigItem(
		keyName = "allItemsMode",
		name = "All items tab",
		description = "Normal: the game's own all-items view. Separate tab: only the items at the top of all-items "
			+ "(the ones not in any tab), laid out freely like any other tab. Combined view: those items, then every tab's "
			+ "freeform layout below them, with a divider between each.",
		position = 7
	)
	default AllItemsMode allItemsMode()
	{
		return AllItemsMode.SEPARATE;
	}

	@ConfigItem(
		keyName = "showBankFillers",
		name = "Show bank fillers",
		description = "Show bank fillers in freeform, each on its own square that you can move like any item. "
			+ "When off, they're hidden: freeform layouts have real gaps, so fillers aren't needed.",
		position = 8
	)
	default boolean showBankFillers()
	{
		return false;
	}

	@ConfigItem(
		keyName = "allowDuplicates",
		name = "Duplicate items",
		description = "Offer Duplicate-item when right-clicking an item in freeform, to show it on more than one square. "
			+ "Every copy is the same bank item: withdrawing from any of them withdraws it.",
		position = 9
	)
	default boolean allowDuplicates()
	{
		return true;
	}
}
