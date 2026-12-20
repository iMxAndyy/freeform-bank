package com.freeformbank;

import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Menu;
import net.runelite.api.MenuEntry;
import net.runelite.api.ScriptID;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

/**
 * Shows each vanilla bank tab as a Bank Tags "layout" page, so items can be placed on any square.
 * <p>
 * How it works: for every vanilla tab (1-9) we register a hidden bank tag whose contents are "whatever is
 * currently in that vanilla tab". When you open a vanilla tab, we open that tag instead, with a layout we keep
 * in sync with the tab. The items you see are still the game's real bank items, so withdrawing works normally.
 */
@Slf4j
@PluginDescriptor(
	name = "Freeform Bank",
	description = "Lay out each of your bank tabs freely, with gaps, using bank tag layouts",
	tags = {"bank", "layout", "tabs", "organize"}
)
@PluginDependency(BankTagsPlugin.class)
public class FreeformBankPlugin extends Plugin
{
	static final String TAG_PREFIX = "freeform tab ";
	private static final String ACCOUNT_SEPARATOR = " acct ";
	private static final int TAB_COUNT = 9;
	private static final int[] TAB_VARBITS = {
		VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3,
		VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5, VarbitID.BANK_TAB_6,
		VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9,
	};
	private static final int OPEN_OPTIONS = BankTagsService.OPTION_ALLOW_MODIFICATIONS | BankTagsService.OPTION_HIDE_TAG_NAME;
	private static final String UNSORTED_KEY_PREFIX = "unsorted_";
	private static final int FLASH_TICKS = 8;
	/** Not over a vanilla tab. (-1 is used by vanillaTabNumber for "a tab, but we can't tell which") */
	private static final int NO_TAB = -2;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private FreeformBankConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ItemManager itemManager;

	@Inject
	private BankTagsService bankTagsService;

	@Inject
	private TagManager tagManager;

	@Inject
	private LayoutManager layoutManager;

	@Inject
	private ChatboxPanelManager chatboxPanelManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private UnsortedOverlay unsortedOverlay;

	@Inject
	private GroupBoxOverlay groupBoxOverlay;

	@Inject
	private GroupBoxEditor groupBoxEditor;

	@Inject
	private GroupBoxStore groupBoxStore;

	@Inject
	private MouseManager mouseManager;

	/**
	 * Real bank item ids (including placeholders) in each vanilla tab. Index 0 is unused.
	 */
	@SuppressWarnings("unchecked")
	private final Set<Integer>[] tabItemIds = new Set[TAB_COUNT + 1];
	/**
	 * Canonical item ids in each vanilla tab, in vanilla order. Index 0 is unused.
	 */
	@SuppressWarnings("unchecked")
	private final List<Integer>[] tabCanonical = new List[TAB_COUNT + 1];

	/** The vanilla tab (1-9) the player is on, or 0 for "all items" */
	private int currentVanillaTab;
	/** Open the freeform view on the next client tick */
	private boolean pendingOpen;
	/** A "View tab" click is waiting to see whether the server changes the tab */
	private int awaitingTabTicks = -1;
	/** Set while we change the current tab varbit ourselves, so we ignore our own change */
	private boolean settingVarbit;

	private Widget toggleButton;

	/** An item being dragged in the freeform view (-1 if none), its tab, and the vanilla tab under the mouse */
	private int dragItemId = -1;
	private int dragFromTab;
	private int dragOverTab = NO_TAB;

	/** Game ticks left of flashing the Freeform button, to show where to turn freeform back on */
	private int flashTicks;

	/** Names of the tags we've registered with Bank Tags, so they can be unregistered on shutdown */
	private final Set<String> registeredTags = new HashSet<>();

	@Provides
	FreeformBankConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(FreeformBankConfig.class);
	}

	@Override
	protected void startUp()
	{
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			tabItemIds[t] = new HashSet<>();
			tabCanonical[t] = new ArrayList<>();
		}
		overlayManager.add(unsortedOverlay);
		overlayManager.add(groupBoxOverlay);
		mouseManager.registerMouseListener(groupBoxEditor);

		clientThread.invokeLater(() ->
		{
			if (isBankOpen())
			{
				currentVanillaTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
				pendingOpen = config.enabled();
			}
		});
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(unsortedOverlay);
		overlayManager.remove(groupBoxOverlay);
		mouseManager.unregisterMouseListener(groupBoxEditor);
		groupBoxEditor.setEditing(false);
		groupBoxStore.clearCache();
		clientThread.invokeLater(() ->
		{
			if (activeFreeformTab() > 0)
			{
				returnToVanilla();
			}
			if (toggleButton != null)
			{
				toggleButton.setHidden(true);
				toggleButton = null;
			}
			registeredTags.forEach(tagManager::unregisterTag);
			registeredTags.clear();
		});
		pendingOpen = false;
		awaitingTabTicks = -1;
	}

	// ---- Switching accounts ----

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			// Forget everything we knew about the previous account's bank
			groupBoxStore.clearCache();
			groupBoxEditor.setEditing(false);
			for (int t = 1; t <= TAB_COUNT; ++t)
			{
				tabItemIds[t] = new HashSet<>();
				tabCanonical[t] = new ArrayList<>();
			}
			currentVanillaTab = 0;
			pendingOpen = false;
			awaitingTabTicks = -1;
		}
	}

	// ---- Following the player's vanilla tab ----

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() != VarbitID.BANK_CURRENTTAB || settingVarbit)
		{
			return;
		}

		int tab = event.getValue();
		awaitingTabTicks = -1;
		if (tab >= 1 && tab <= TAB_COUNT)
		{
			currentVanillaTab = tab;
			pendingOpen = config.enabled();
		}
		else if (tab == 0)
		{
			currentVanillaTab = 0;
		}
	}

	// Runs after Bank Tags' own handler (priority -1), which closes the open tag when a vanilla tab is clicked.
	@Subscribe(priority = -2)
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		String option = event.getMenuOption();
		if (option.startsWith("View tab"))
		{
			// If the server changes the tab we hear about it via onVarbitChanged. If the player clicked the
			// tab the server already thinks is open, nothing changes, so we reopen that tab ourselves.
			awaitingTabTicks = 0;
		}
		else if (option.equals("View all items"))
		{
			currentVanillaTab = 0;
			pendingOpen = false;
			awaitingTabTicks = -1;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (flashTicks > 0)
		{
			--flashTicks;
			updateToggleButton();
		}

		if (awaitingTabTicks >= 0 && ++awaitingTabTicks >= 2)
		{
			awaitingTabTicks = -1;
			if (currentVanillaTab >= 1 && config.enabled())
			{
				pendingOpen = true;
			}
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (groupBoxEditor.isEditing() && activeFreeformTab() == 0)
		{
			// Left the freeform view (or closed the bank): stop editing boxes
			groupBoxEditor.setEditing(false);
		}

		String open = bankTagsService.getActiveTag();
		if (open != null && isFreeformTag(open) && activeFreeformTab() == 0 && isBankOpen())
		{
			// Bank Tags remembered a freeform tab from a different account: close it and open this account's one
			bankTagsService.closeBankTag();
			currentVanillaTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
			pendingOpen = config.enabled();
		}

		if (!pendingOpen)
		{
			return;
		}
		if (!isBankOpen())
		{
			return;
		}
		pendingOpen = false;

		String active = bankTagsService.getActiveTag();
		if (active != null && !isFreeformTag(active))
		{
			// The player has one of their own Bank Tags tabs open, leave it alone
			return;
		}
		if (config.enabled() && currentVanillaTab >= 1 && currentVanillaTab <= TAB_COUNT)
		{
			openFreeform(currentVanillaTab);
		}
	}

	private void openFreeform(int tab)
	{
		String tag = tagName(tab);
		if (tag == null)
		{
			return;
		}
		if (registeredTags.add(tag))
		{
			tagManager.registerTag(tag, itemId -> tabItemIds[tab].contains(itemId));
		}

		rebuildTabMembership();
		syncSavedLayout(tag, tab);

		// Like Bank Tags does for its own tabs: show the bank as "all items" filtered down to our tag
		setCurrentTabVarbit(0);
		bankTagsService.openBankTag(tag, OPEN_OPTIONS);
	}

	private void returnToVanilla()
	{
		// Go back to the tab whose freeform page is open, so switching the view off keeps you on the same tab
		int open = activeFreeformTab();
		if (open > 0)
		{
			currentVanillaTab = open;
		}
		setCurrentTabVarbit(currentVanillaTab);
		bankTagsService.closeBankTag();
	}

	private void setCurrentTabVarbit(int value)
	{
		settingVarbit = true;
		try
		{
			client.setVarbit(VarbitID.BANK_CURRENTTAB, value);
		}
		finally
		{
			settingVarbit = false;
		}
	}

	/**
	 * Freeform layouts always mirror the vanilla tab, so remove the Bank Tags options for editing a layout by hand
	 * (duplicating items, removing squares, removing the hidden tag). These are client-side RuneLite options only.
	 */
	@Subscribe(priority = -10)
	public void onMenuOpened(MenuOpened event)
	{
		if (activeFreeformTab() <= 0)
		{
			return;
		}

		Menu menu = client.getMenu();
		MenuEntry[] entries = menu.getMenuEntries();
		MenuEntry[] kept = Arrays.stream(entries)
			.filter(e -> !(e.getParam1() == InterfaceID.Bankmain.ITEMS && isLayoutEditOption(e.getOption())))
			.toArray(MenuEntry[]::new);
		if (kept.length != entries.length)
		{
			menu.setMenuEntries(kept);
		}

		groupBoxEditor.addMenuEntries(activeFreeformTab());
	}

	private static boolean isLayoutEditOption(String option)
	{
		String o = Text.removeTags(option);
		return o.equals("Duplicate-item") || o.equals("Remove-layout") || o.startsWith("Remove-tag");
	}

	// ---- Moving items between tabs ----

	/**
	 * Watch for an item from the freeform view being dropped on a vanilla tab. Bank Tags blocks that drop, since the
	 * item isn't at its real bank position, so instead we turn the freeform view off for the player to make the move
	 * in the normal bank. We follow the whole drag, remembering which tab is under the mouse, and act when it ends.
	 */
	@Subscribe(priority = 1)
	public void onBeforeRender(BeforeRender event)
	{
		Widget dragged = client.getDraggedWidget();
		int fromTab = activeFreeformTab();
		boolean draggingItem = client.isDraggingWidget() && dragged != null && fromTab > 0
			&& dragged.getId() == InterfaceID.Bankmain.ITEMS && dragged.getItemId() > 0;

		if (draggingItem)
		{
			if (dragItemId == -1)
			{
				log.debug("Drag started: item {} in freeform tab {}", dragged.getItemId(), fromTab);
			}
			dragItemId = dragged.getItemId();
			dragFromTab = fromTab;
			Widget tab = vanillaTabUnderMouse();
			dragOverTab = tab == null ? NO_TAB : vanillaTabNumber(tab);
			return;
		}

		if (dragItemId == -1)
		{
			return;
		}

		// The drag just ended
		int overTab = dragOverTab;
		int from = dragFromTab;
		log.debug("Drag ended: item {}, over tab {} (from tab {})", dragItemId, overTab, from);
		dragItemId = -1;
		dragOverTab = NO_TAB;

		if (overTab == NO_TAB)
		{
			logTabsUnderMouse();
			return;
		}
		if (overTab == from)
		{
			return;
		}

		exitFreeform("Items can't be moved between tabs in the freeform view.");
	}

	/**
	 * Debug help: describe the tab bar widgets under the mouse, so a drop that wasn't recognised can be diagnosed.
	 */
	private void logTabsUnderMouse()
	{
		if (!log.isDebugEnabled())
		{
			return;
		}
		Widget tabs = client.getWidget(InterfaceID.Bankmain.TABS);
		net.runelite.api.Point m = client.getMouseCanvasPosition();
		if (tabs == null)
		{
			log.debug("No tab bar widget");
			return;
		}
		log.debug("Tab bar bounds {}, mouse {},{}", tabs.getBounds(), m.getX(), m.getY());
		for (Widget[] children : new Widget[][]{tabs.getDynamicChildren(), tabs.getStaticChildren(), tabs.getNestedChildren()})
		{
			if (children == null)
			{
				continue;
			}
			for (Widget w : children)
			{
				if (w != null && w.getBounds().contains(m.getX(), m.getY()))
				{
					log.debug("  under mouse: id {} index {} hidden {} name '{}' actions {}",
						w.getId(), w.getIndex(), w.isHidden(), w.getName(), Arrays.toString(w.getActions()));
				}
			}
		}
	}

	/**
	 * Turn the freeform view off so the player can do something it doesn't support in the normal bank, and point
	 * them at the button to turn it back on.
	 */
	private void exitFreeform(String why)
	{
		groupBoxEditor.setEditing(false);
		flashTicks = FLASH_TICKS;
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
			why + " Freeform view turned off so you can do this in the normal bank."
				+ " Click the Freeform button on the bank to turn it back on.", null);
		// After the drag has finished; onConfigChanged switches back to the vanilla view
		clientThread.invokeLater(() -> config.enabled(false));
	}

	/**
	 * @return the vanilla tab button under the mouse, if any
	 */
	@Nullable
	Widget vanillaTabUnderMouse()
	{
		Widget tabs = client.getWidget(InterfaceID.Bankmain.TABS);
		if (tabs == null || tabs.isHidden())
		{
			return null;
		}

		net.runelite.api.Point m = client.getMouseCanvasPosition();
		Widget fallback = null;
		for (Widget[] children : new Widget[][]{tabs.getDynamicChildren(), tabs.getStaticChildren(), tabs.getNestedChildren()})
		{
			if (children == null)
			{
				continue;
			}
			for (Widget w : children)
			{
				if (w == null || w.isHidden() || !w.getBounds().contains(m.getX(), m.getY()))
				{
					continue;
				}
				if (hasAction(w))
				{
					return w;
				}
				if (fallback == null)
				{
					fallback = w;
				}
			}
		}
		// Part of the tab bar with no options of its own (e.g. a tab's icon): still counts as dropping on a tab
		return fallback;
	}

	private static boolean hasAction(Widget w)
	{
		String[] actions = w.getActions();
		if (actions == null)
		{
			return false;
		}
		for (String a : actions)
		{
			if (a != null && !a.isEmpty())
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * @return 1-9 for a numbered tab, 0 for the "all items" tab, or -1 if unknown
	 */
	static int vanillaTabNumber(Widget w)
	{
		String[] actions = w.getActions();
		if (actions == null)
		{
			return -1;
		}
		for (String a : actions)
		{
			if (a == null)
			{
				continue;
			}
			String action = Text.removeTags(a);
			if (action.equals("View all items"))
			{
				return 0;
			}
			if (action.startsWith("View tab"))
			{
				String digits = action.replaceAll("[^0-9]", "");
				if (!digits.isEmpty())
				{
					return Integer.parseInt(digits);
				}
			}
		}
		return -1;
	}

	// ---- Keeping layouts in sync with the vanilla tabs ----

	// Higher priority than Bank Tags, so we update the layout before it gets drawn. Otherwise Bank Tags would add
	// any new items to the bottom of the layout itself before we get a chance to put them in the unsorted row.
	@Subscribe(priority = 10)
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() == ScriptID.BANKMAIN_BUILD)
		{
			// bankmain_build decides which items are shown by asking our tag which items it contains, so the
			// tab contents must be up to date before it runs. Otherwise an item that just turned into a
			// placeholder (or just arrived) would be filtered out, and Bank Tags would draw a "layout ghost".
			rebuildTabMembership();
			return;
		}
		if (event.getScriptId() != ScriptID.BANKMAIN_FINISHBUILDING)
		{
			return;
		}

		int tab = activeFreeformTab();
		Layout active = bankTagsService.getActiveLayout();
		if (tab <= 0 || active == null)
		{
			return;
		}

		rebuildTabMembership();
		LayoutSync.Result result = LayoutSync.sync(active.getLayout(), getUnsortedRows(tab), tabCanonical[tab], this::matchKey);
		if (result.isChanged())
		{
			applyTo(active, result.getLayout());
			layoutManager.saveLayout(active);
			setUnsortedRows(tab, result.getUnsortedRows());
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() != ScriptID.BANKMAIN_FINISHBUILDING)
		{
			return;
		}

		int tab = activeFreeformTab();
		if (tab > 0)
		{
			Widget title = client.getWidget(InterfaceID.Bankmain.TITLE);
			if (title != null)
			{
				title.setText("Tab " + tab + " <col=ff981f>(freeform)</col>");
			}
		}
		updateToggleButton();
	}

	/**
	 * Make sure the saved layout for a tab exists and matches the tab's contents, before it gets opened.
	 */
	private void syncSavedLayout(String tag, int tab)
	{
		Layout saved = layoutManager.loadLayout(tag);
		if (saved == null)
		{
			int[] initial = LayoutSync.initial(tabCanonical[tab]);
			layoutManager.saveLayout(new Layout(tag, initial));
			setUnsortedRows(tab, 0);
			return;
		}

		LayoutSync.Result result = LayoutSync.sync(saved.getLayout(), getUnsortedRows(tab), tabCanonical[tab], this::matchKey);
		if (result.isChanged())
		{
			layoutManager.saveLayout(new Layout(tag, result.getLayout()));
			setUnsortedRows(tab, result.getUnsortedRows());
		}
	}

	private static void applyTo(Layout layout, int[] items)
	{
		layout.resize(items.length);
		for (int i = 0; i < items.length; ++i)
		{
			layout.setItemAtPos(items[i], i);
		}
	}

	/**
	 * Work out which items are in which vanilla tab. The bank container lists tab 1's items first, then tab 2's,
	 * and so on, with untabbed items last; the BANK_TAB_n varbits say how many items each tab has.
	 */
	private void rebuildTabMembership()
	{
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		if (bank == null)
		{
			return;
		}

		Item[] items = bank.getItems();
		int idx = 0;
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			int count = client.getVarbitValue(TAB_VARBITS[t - 1]);
			Set<Integer> ids = new HashSet<>();
			List<Integer> canonical = new ArrayList<>();
			for (int i = idx; i < idx + count && i < items.length; ++i)
			{
				int id = items[i].getId();
				if (id < 0)
				{
					continue;
				}
				ids.add(id);
				canonical.add(itemManager.canonicalize(id));
			}
			tabItemIds[t] = ids;
			tabCanonical[t] = canonical;
			idx += count;
		}
	}

	/**
	 * Items that are variants of each other (e.g. different charges of the same jewellery) count as the same item,
	 * so they keep their square in the layout when they change.
	 */
	private int matchKey(int itemId)
	{
		return ItemVariationMapping.map(itemManager.canonicalize(itemId));
	}

	int getActiveUnsortedRows()
	{
		int tab = activeFreeformTab();
		return tab > 0 ? getUnsortedRows(tab) : 0;
	}

	private int getUnsortedRows(int tab)
	{
		Integer rows = configManager.getRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_KEY_PREFIX + tab, Integer.class);
		return rows == null ? 0 : rows;
	}

	private void setUnsortedRows(int tab, int rows)
	{
		if (rows == 0)
		{
			configManager.unsetRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_KEY_PREFIX + tab);
		}
		else
		{
			configManager.setRSProfileConfiguration(FreeformBankConfig.GROUP, UNSORTED_KEY_PREFIX + tab, rows);
		}
	}

	// ---- The on/off button ----

	private void updateToggleButton()
	{
		Widget parent = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		if (parent == null)
		{
			return;
		}

		if (toggleButton == null || parent.getChild(toggleButton.getIndex()) != toggleButton)
		{
			toggleButton = parent.createChild(-1, WidgetType.TEXT);
			toggleButton.setFontId(FontID.PLAIN_11);
			toggleButton.setTextShadowed(true);
			toggleButton.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
			toggleButton.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
			toggleButton.setOriginalX(30);
			toggleButton.setOriginalY(10);
			toggleButton.setOriginalWidth(90);
			toggleButton.setOriginalHeight(14);
			toggleButton.setXTextAlignment(WidgetTextAlignment.LEFT);
			toggleButton.setHasListener(true);
			toggleButton.setOnOpListener((JavaScriptCallback) e ->
			{
				switch (e.getOp())
				{
					case 2:
						confirmResetLayout();
						break;
					case 3:
						toggleBoxEditing();
						break;
					default:
						toggle();
						break;
				}
			});
		}

		toggleButton.setAction(0, "Toggle freeform view");
		toggleButton.setAction(1, "Reset tab layout");
		toggleButton.setAction(2, groupBoxEditor.isEditing() ? "Stop editing group boxes" : "Edit group boxes");

		boolean on = config.enabled();
		toggleButton.setName("Freeform view");
		toggleButton.setText(on ? "Freeform: ON" : "Freeform: OFF");
		boolean flashOn = flashTicks > 0 && flashTicks % 2 == 0;
		toggleButton.setTextColor(flashOn ? 0xffffff : on ? 0x00ff00 : 0xff981f);
		toggleButton.setHidden(false);
		toggleButton.revalidate();
	}

	private void toggleBoxEditing()
	{
		if (activeFreeformTab() <= 0)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Open a tab in the freeform view to edit its group boxes.", null);
			return;
		}
		groupBoxEditor.setEditing(!groupBoxEditor.isEditing());
		updateToggleButton();
	}

	/**
	 * Throw away the open tab's freeform layout and rebuild it in vanilla order, after asking first.
	 */
	private void confirmResetLayout()
	{
		int tab = activeFreeformTab();
		if (tab <= 0)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Open a tab in the freeform view to reset its layout.", null);
			return;
		}

		chatboxPanelManager.openTextMenuInput("Reset tab " + tab + "'s freeform layout to match the vanilla tab?")
			.option("1. Reset", () -> clientThread.invoke(() -> resetLayout(tab)))
			.option("2. Cancel", () -> { })
			.build();
	}

	private void resetLayout(int tab)
	{
		String tag = tagName(tab);
		if (tag == null || activeFreeformTab() != tab)
		{
			return;
		}

		rebuildTabMembership();
		layoutManager.saveLayout(new Layout(tag, LayoutSync.initial(tabCanonical[tab])));
		setUnsortedRows(tab, 0);
		// Reopen so Bank Tags loads the fresh layout
		openFreeform(tab);
	}

	private void toggle()
	{
		config.enabled(!config.enabled());
		// onConfigChanged does the rest
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!event.getGroup().equals(FreeformBankConfig.GROUP) || !event.getKey().equals("enabled"))
		{
			return;
		}

		clientThread.invokeLater(() ->
		{
			if (!isBankOpen())
			{
				return;
			}
			if (config.enabled())
			{
				if (currentVanillaTab == 0)
				{
					currentVanillaTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
				}
				pendingOpen = true;
			}
			else if (activeFreeformTab() > 0)
			{
				returnToVanilla();
			}
			updateToggleButton();
		});
	}

	// ---- Helpers ----

	/**
	 * The hidden tag (and so the saved layout) for a vanilla tab on the logged in account. Each account gets its own,
	 * so accounts sharing a RuneLite profile don't share layouts.
	 *
	 * @return the tag name, or null if no account is logged in
	 */
	@Nullable
	private String tagName(int tab)
	{
		String suffix = accountSuffix();
		return suffix == null ? null : TAG_PREFIX + tab + suffix;
	}

	@Nullable
	private String accountSuffix()
	{
		long hash = client.getAccountHash();
		return hash == -1 ? null : ACCOUNT_SEPARATOR + Long.toHexString(hash);
	}

	private static boolean isFreeformTag(String tag)
	{
		return tag.startsWith(TAG_PREFIX);
	}

	/**
	 * @return the vanilla tab whose freeform view is open, or 0 if none
	 */
	int activeFreeformTab()
	{
		String tag = bankTagsService.getActiveTag();
		String suffix = accountSuffix();
		if (tag == null || suffix == null || !isFreeformTag(tag) || !tag.endsWith(suffix))
		{
			return 0;
		}
		try
		{
			return Integer.parseInt(tag.substring(TAG_PREFIX.length(), tag.length() - suffix.length()));
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	private boolean isBankOpen()
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		return items != null && !items.isHidden();
	}
}
