package com.freeformbank;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;

/**
 * Saves each tab's freeform layout in the logged in account's RuneLite profile, so every account has its own.
 * <p>
 * A layout is a list of item ids, 8 per row, with -1 for an empty square. Early versions of the plugin kept layouts
 * in Bank Tags' settings; those are copied over the first time a tab is loaded.
 */
@Slf4j
@Singleton
class LayoutStore
{
	private static final String LAYOUT_PREFIX = "layout_";
	private static final String UNSORTED_PREFIX = "unsorted_";

	// Where early versions kept layouts
	private static final String LEGACY_GROUP = "banktags";
	private static final String LEGACY_KEY = "layout_freeform tab %d acct %s";

	private final Client client;
	private final ConfigManager configManager;
	private final Map<Integer, int[]> cache = new HashMap<>();

	@Inject
	LayoutStore(Client client, ConfigManager configManager)
	{
		this.client = client;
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
		int[] layout = csv == null ? migrateLegacy(tab) : parse(csv);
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
	 * How many "unsorted" rows a tab had in early versions, which put new items in rows at the top. Only used to
	 * move old group boxes to match; see {@link FreeformBankPlugin}.
	 */
	int getUnsortedRows(int tab)
	{
		Integer rows = configManager.getRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_PREFIX + tab, Integer.class);
		return rows == null ? 0 : rows;
	}

	void setUnsortedRows(int tab, int rows)
	{
		if (rows == 0)
		{
			configManager.unsetRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_PREFIX + tab);
		}
		else
		{
			configManager.setRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_PREFIX + tab, rows);
		}
	}

	/**
	 * Forget cached layouts, e.g. when the account changes.
	 */
	void clearCache()
	{
		cache.clear();
	}

	/**
	 * Copy a layout saved by an early version (in Bank Tags' settings) into our own settings, and remove the old copy.
	 */
	@Nullable
	private int[] migrateLegacy(int tab)
	{
		long hash = client.getAccountHash();
		if (hash == -1)
		{
			return null;
		}

		String key = Text.standardize(String.format(LEGACY_KEY, tab, Long.toHexString(hash)));
		String csv = configManager.getConfiguration(LEGACY_GROUP, key);
		if (csv == null)
		{
			return null;
		}

		int[] layout = parse(csv);
		if (layout != null)
		{
			log.debug("Moved tab {}'s layout out of Bank Tags' settings", tab);
			setLayout(tab, layout);
		}
		configManager.unsetConfiguration(LEGACY_GROUP, key);
		return layout;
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
