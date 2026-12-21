package com.freeformbank;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/**
 * Saves each tab's freeform layout in the logged in account's RuneLite profile, so every account has its own.
 * <p>
 * A layout is a list of item ids, 8 per row, with -1 for an empty square.
 */
@Slf4j
@Singleton
class LayoutStore
{
	private static final String LAYOUT_PREFIX = "layout_";
	private static final String BACKGROUND_PREFIX = "background_";

	private final ConfigManager configManager;
	private final Map<Integer, int[]> cache = new HashMap<>();

	@Inject
	LayoutStore(ConfigManager configManager)
	{
		this.configManager = configManager;
	}

	/**
	 * @return the tab's saved layout, or null if it has none yet
	 */
	@Nullable
	int[] getLayout(int tab)
	{
		if (cache.containsKey(tab))
		{
			int[] l = cache.get(tab);
			return l == null ? null : l.clone();
		}

		String csv = configManager.getRSProfileConfiguration(FreeformBankConfig.GROUP, LAYOUT_PREFIX + tab);
		int[] layout = csv == null ? null : parse(csv);
		cache.put(tab, layout);
		return layout == null ? null : layout.clone();
	}

	void setLayout(int tab, @Nullable int[] layout)
	{
		if (layout == null)
		{
			cache.put(tab, null);
			configManager.unsetRSProfileConfiguration(FreeformBankConfig.GROUP, LAYOUT_PREFIX + tab);
			return;
		}

		cache.put(tab, layout.clone());
		StringBuilder sb = new StringBuilder(layout.length * 5);
		for (int i = 0; i < layout.length; ++i)
		{
			if (i > 0)
			{
				sb.append(',');
			}
			sb.append(layout[i]);
		}
		configManager.setRSProfileConfiguration(FreeformBankConfig.GROUP, LAYOUT_PREFIX + tab, sb.toString());
	}

	/**
	 * @return the file name of the image shown behind the whole tab, or null for none
	 */
	@Nullable
	String getBackground(int tab)
	{
		String name = configManager.getRSProfileConfiguration(FreeformBankConfig.GROUP, BACKGROUND_PREFIX + tab);
		return name == null || name.isEmpty() ? null : name;
	}

	void setBackground(int tab, @Nullable String name)
	{
		if (name == null || name.isEmpty())
		{
			configManager.unsetRSProfileConfiguration(FreeformBankConfig.GROUP, BACKGROUND_PREFIX + tab);
		}
		else
		{
			configManager.setRSProfileConfiguration(FreeformBankConfig.GROUP, BACKGROUND_PREFIX + tab, name);
		}
	}

	/**
	 * Forget cached layouts, e.g. when the account changes.
	 */
	void clearCache()
	{
		cache.clear();
	}

	@Nullable
	private static int[] parse(String csv)
	{
		if (csv.isEmpty())
		{
			return new int[0];
		}
		try
		{
			String[] parts = csv.split(",");
			int[] layout = new int[parts.length];
			for (int i = 0; i < parts.length; ++i)
			{
				layout[i] = Integer.parseInt(parts[i].trim());
			}
			return layout;
		}
		catch (NumberFormatException e)
		{
			log.debug("Unreadable layout: {}", csv, e);
			return null;
		}
	}
}
