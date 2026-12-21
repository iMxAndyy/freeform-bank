package com.freeformbank;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/**
 * Saves each tab's group boxes in the logged in account's RuneLite profile, so every account has its own.
 */
@Slf4j
@Singleton
class GroupBoxStore
{
	private static final String KEY_PREFIX = "boxes_";

	private final ConfigManager configManager;
	private final Gson gson;
	private final Map<Integer, List<GroupBox>> cache = new HashMap<>();

	@Inject
	GroupBoxStore(ConfigManager configManager, Gson gson)
	{
		this.configManager = configManager;
		this.gson = gson;
	}

	List<GroupBox> get(int tab)
	{
		return cache.computeIfAbsent(tab, this::load);
	}

	void save(int tab)
	{
		List<GroupBox> boxes = get(tab);
		if (boxes.isEmpty())
		{
			configManager.unsetRSProfileConfiguration(FreeformBankConfig.GROUP, KEY_PREFIX + tab);
		}
		else
		{
			configManager.setRSProfileConfiguration(FreeformBankConfig.GROUP, KEY_PREFIX + tab, gson.toJson(boxes));
		}
	}

	/**
	 * Replace a tab's boxes, e.g. when the tab has moved to another position.
	 */
	void set(int tab, List<GroupBox> boxes)
	{
		cache.put(tab, new ArrayList<>(boxes));
		save(tab);
	}

	/**
	 * Forget cached boxes, e.g. when the account changes.
	 */
	void clearCache()
	{
		cache.clear();
	}

	private List<GroupBox> load(int tab)
	{
		String json = configManager.getRSProfileConfiguration(FreeformBankConfig.GROUP, KEY_PREFIX + tab);
		if (json == null || json.isEmpty())
		{
			return new ArrayList<>();
		}
		try
		{
			GroupBox[] boxes = gson.fromJson(json, GroupBox[].class);
			List<GroupBox> list = boxes == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(boxes));
			// Boxes saved by early test versions had no parts; they can't be drawn or edited, so drop them
			list.removeIf(b -> b.getParts() == null || b.getParts().isEmpty());
			return list;
		}
		catch (JsonParseException e)
		{
			log.debug("Unable to read group boxes for tab {}", tab, e);
			return new ArrayList<>();
		}
	}
}
