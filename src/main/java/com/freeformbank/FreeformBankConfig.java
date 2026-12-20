package com.freeformbank;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(FreeformBankConfig.GROUP)
public interface FreeformBankConfig extends Config
{
	String GROUP = "freeformbank";

	@ConfigItem(
		keyName = "enabled",
		name = "Use freeform view",
		description = "Show bank tabs in the freeform layout view. Also toggled by the button on the bank.",
		position = 0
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
		keyName = "highlightUnsorted",
		name = "Outline unsorted items",
		description = "Draw a box around the unsorted row(s) where newly added items appear",
		position = 1
	)
	default boolean highlightUnsorted()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "unsortedColor",
		name = "Unsorted box colour",
		description = "Colour of the box around unsorted items",
		position = 2
	)
	default Color unsortedColor()
	{
		return new Color(255, 152, 31, 200);
	}

	@ConfigItem(
		keyName = "boxColor",
		name = "New group box colour",
		description = "Colour given to newly drawn group boxes. Each box's colour can be changed by right-clicking it in edit mode.",
		position = 3
	)
	default Color boxColor()
	{
		return new Color(80, 200, 255);
	}

	@ConfigItem(
		keyName = "fillBoxes",
		name = "Shade group boxes",
		description = "Lightly fill group boxes with their colour, as well as drawing the outline",
		position = 4
	)
	default boolean fillBoxes()
	{
		return true;
	}
}
