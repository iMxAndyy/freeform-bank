package com.freeformbank;

import com.google.inject.Provides;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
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
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Lets each vanilla bank tab be laid out freely, with gaps.
 * <p>
 * How it works: the bank stays on the real vanilla tab, so every item is still the game's own item in its own bank
 * slot. Each time the bank is drawn, we just move each item to its square in the freeform layout. Because the game
 * still knows exactly which item each one is, withdrawing, placeholders and dragging items onto other tabs all work
 * as normal. Only drags within the tab are kept from the game: those change the freeform layout instead of the
 * game's own order.
 */
@Slf4j
@PluginDescriptor(
	name = "Freeform Bank",
	description = "Lay out each of your bank tabs freely, with gaps",
	tags = {"bank", "layout", "tabs", "organize"}
)
public class FreeformBankPlugin extends Plugin
{
	private static final int TAB_COUNT = 9;
	private static final int[] TAB_VARBITS = {
		VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3,
		VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5, VarbitID.BANK_TAB_6,
		VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9,
	};
	private static final long DISK_SAVE_DELAY_MS = 1000;
	/** bankmain_finishbuilding's scroll height argument, counted from the end of the int stack */
	private static final int SCROLL_HEIGHT_ARG_FROM_END = 9;
	private static final String LEGACY_BANKTAGS_GROUP = "banktags";
	private static final String LEGACY_LAST_TAB_KEY = "tab";
	private static final String LEGACY_TAG_PREFIX = "freeform tab ";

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
	private ChatboxPanelManager chatboxPanelManager;

	@Inject
	private BankSearch bankSearch;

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
	private LayoutStore layoutStore;

	@Inject
	private MouseManager mouseManager;

	@Inject
	private ScheduledExecutorService executor;

	private ScheduledFuture<?> pendingDiskSave;

	/** Canonical item ids in each vanilla tab, in vanilla order. Index 0 is unused. */
	@SuppressWarnings("unchecked")
	private final List<Integer>[] tabCanonical = new List[TAB_COUNT + 1];
	/** The bank slot each vanilla tab starts at. Index 0 is unused. */
	private final int[] tabStart = new int[TAB_COUNT + 1];

	/** The tab the freeform layout was applied to when the bank was last drawn, or 0 */
	private int appliedTab;
	/** The unsorted rows of that tab */
	private int appliedUnsortedRows;

	private Widget toggleButton;

	/** The item being dragged within a freeform tab (-1 if none), and where the mouse last was */
	private int dragItemId = -1;
	private Point dragMouse;

	/** What each tab (and the whole bank) held at the last rebuild, to spot tabs being moved. Null until known */
	private List<Set<Integer>> lastTabContents;
	private Set<Integer> lastBankItems;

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
			tabCanonical[t] = new ArrayList<>();
		}
		overlayManager.add(unsortedOverlay);
		overlayManager.add(groupBoxOverlay);
		mouseManager.registerMouseListener(groupBoxEditor);

		// Early versions opened hidden Bank Tags tags. If Bank Tags remembers one as the last open tab, it would
		// reopen an empty view, so forget it.
		String lastTag = configManager.getConfiguration(LEGACY_BANKTAGS_GROUP, LEGACY_LAST_TAB_KEY);
		if (lastTag != null && lastTag.startsWith(LEGACY_TAG_PREFIX))
		{
			configManager.setConfiguration(LEGACY_BANKTAGS_GROUP, LEGACY_LAST_TAB_KEY, "");
		}

		clientThread.invokeLater(this::redrawBank);
	}

	@Override
	protected void shutDown()
	{
		synchronized (this)
		{
			if (pendingDiskSave != null)
			{
				// Write any change still waiting right away, rather than dropping it
				pendingDiskSave.cancel(false);
				pendingDiskSave = null;
				executor.execute(configManager::sendConfig);
			}
		}
		overlayManager.remove(unsortedOverlay);
		overlayManager.remove(groupBoxOverlay);
		mouseManager.unregisterMouseListener(groupBoxEditor);
		groupBoxEditor.setEditing(false);
		groupBoxStore.clearCache();
		layoutStore.clearCache();
		appliedTab = 0;
		dragItemId = -1;
		clientThread.invokeLater(() ->
		{
			if (toggleButton != null)
			{
				toggleButton.setHidden(true);
				toggleButton = null;
			}
			// Put the items back in the game's own order
			redrawBank();
		});
	}

	// ---- Switching accounts ----

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			// Forget everything we knew about the previous account's bank
			groupBoxStore.clearCache();
			layoutStore.clearCache();
			groupBoxEditor.setEditing(false);
			lastTabContents = null;
			lastBankItems = null;
			appliedTab = 0;
			for (int t = 1; t <= TAB_COUNT; ++t)
			{
				tabCanonical[t] = new ArrayList<>();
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
	}

	// ---- Laying out the tab ----

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() == ScriptID.BANKMAIN_BUILD)
		{
			rebuildTabMembership();
			detectTabMoves();
		}
		else if (event.getScriptId() == ScriptID.BANKMAIN_FINISHBUILDING)
		{
			// The game has just placed the items in its own order; move them to their freeform squares
			appliedTab = 0;
			if (config.enabled())
			{
				applyLayout();
			}
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() != ScriptID.BANKMAIN_FINISHBUILDING)
		{
			return;
		}

		if (appliedTab > 0)
		{
			Widget title = client.getWidget(InterfaceID.Bankmain.TITLE);
			if (title != null)
			{
				title.setText("Tab " + appliedTab + " <col=ff981f>(freeform)</col>");
			}
		}
		updateToggleButton();
	}

	/**
	 * Move the open tab's items to their squares in its freeform layout. Runs just before bankmain_finishbuilding,
	 * after the game has placed the items itself.
	 */
	private void applyLayout()
	{
		int tab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (tab < 1 || tab > TAB_COUNT || bank == null || itemsWidget == null || client.getAccountHash() == -1)
		{
			return;
		}

		// The tab's items are its own bank slots, one widget per slot
		int start = tabStart[tab];
		int count = client.getVarbitValue(TAB_VARBITS[tab - 1]);
		Map<Integer, Widget> widgets = new HashMap<>();
		for (int slot = start; slot < start + count; ++slot)
		{
			Widget w = itemsWidget.getChild(slot);
			Item item = bank.getItem(slot);
			if (w == null || item == null)
			{
				return;
			}
			if (w.isHidden())
			{
				// Some of the tab is hidden, e.g. by a bank search: leave the game's own view alone
				return;
			}
			if (w.getItemId() != item.getId())
			{
				// Never move an item unless we're certain which bank slot it is
				log.debug("Slot {} shows item {} but holds {}; not applying the freeform layout", slot, w.getItemId(), item.getId());
				return;
			}
			widgets.put(itemManager.canonicalize(item.getId()), w);
			// Decide what happens to a drop at the moment the mouse is released, before the game acts on it
			w.setOnDragCompleteListener((JavaScriptCallback) this::onItemDragComplete);
		}

		int[] saved = layoutStore.getLayout(tab);
		int unsortedRows = layoutStore.getUnsortedRows(tab);
		int[] layout;
		if (saved == null)
		{
			layout = LayoutSync.initial(tabCanonical[tab]);
			unsortedRows = 0;
			layoutStore.setLayout(tab, layout);
			layoutStore.setUnsortedRows(tab, 0);
		}
		else
		{
			LayoutSync.Result result = LayoutSync.sync(saved, unsortedRows, tabCanonical[tab], this::matchKey);
			layout = result.getLayout();
			if (result.isChanged())
			{
				unsortedRows = result.getUnsortedRows();
				layoutStore.setLayout(tab, layout);
				layoutStore.setUnsortedRows(tab, unsortedRows);
			}
		}

		for (int pos = 0; pos < layout.length; ++pos)
		{
			if (layout[pos] == LayoutSync.EMPTY)
			{
				continue;
			}
			Widget w = widgets.remove(layout[pos]);
			if (w == null)
			{
				continue;
			}
			w.setOriginalX(BankGrid.START_X + (pos % LayoutSync.ROW) * BankGrid.CELL_W);
			w.setOriginalY((pos / LayoutSync.ROW) * BankGrid.CELL_H);
			w.revalidate();
		}
		if (!widgets.isEmpty())
		{
			log.debug("Items with no square in tab {}'s layout: {}", tab, widgets.keySet());
		}

		// Make the bank scroll far enough for the whole layout, plus a spare row to drag items into
		int rows = (layout.length + LayoutSync.ROW - 1) / LayoutSync.ROW + 1;
		int[] stack = client.getIntStack();
		int heightArg = client.getIntStackSize() - SCROLL_HEIGHT_ARG_FROM_END;
		stack[heightArg] = Math.max(stack[heightArg], rows * BankGrid.CELL_H);

		appliedTab = tab;
		appliedUnsortedRows = unsortedRows;
	}

	/**
	 * Redraw the bank, e.g. after the layout or the on/off setting changes.
	 */
	private void redrawBank()
	{
		if (isBankOpen())
		{
			bankSearch.layoutBank();
		}
	}

	// ---- Moving items within the tab ----

	/**
	 * While an item in a freeform tab is being dragged, keep the game from reordering items when it's dropped on
	 * another item: in freeform, moving within the tab only changes the layout. Drops anywhere else, like on another
	 * vanilla tab, go to the game as normal. When the drag ends over the item area, move the item in the layout.
	 */
	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		Widget dragged = client.getDraggedWidget();
		boolean draggingItem = client.isDraggingWidget() && dragged != null && activeFreeformTab() > 0
			&& dragged.getId() == InterfaceID.Bankmain.ITEMS && dragged.getItemId() > 0;

		if (draggingItem)
		{
			dragItemId = dragged.getItemId();
			net.runelite.api.Point m = client.getMouseCanvasPosition();
			dragMouse = new Point(m.getX(), m.getY());

			Widget on = client.getDraggedOnWidget();
			if (on != null && on.getId() == InterfaceID.Bankmain.ITEMS)
			{
				// Nulling the drop target each frame is how a drop is cancelled (Bank Tags does the same)
				client.setDraggedOnWidget(null);
			}
			return;
		}

		if (dragItemId == -1)
		{
			return;
		}

		// The drag just ended
		int itemId = dragItemId;
		Point mouse = dragMouse;
		dragItemId = -1;
		dragMouse = null;
		moveInLayout(itemId, mouse);
	}

	/**
	 * Runs when a drag of one of the tab's items ends, before the game acts on the drop. Dropping onto another item
	 * would make the game reorder the real tab (swap or insert), so in freeform that drop is cancelled; the layout
	 * is changed instead (see {@link #onBeforeRender}). Drops onto anything else, like another tab, go ahead.
	 */
	private void onItemDragComplete(ScriptEvent ev)
	{
		Widget target = ev.getTarget();
		if (appliedTab > 0 && target != null && target.getId() == InterfaceID.Bankmain.ITEMS)
		{
			client.setDraggedOnWidget(null);
		}
	}

	private void moveInLayout(int itemId, Point mouse)
	{
		int tab = activeFreeformTab();
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (tab <= 0 || itemsWidget == null || mouse == null)
		{
			return;
		}

		BankGrid grid = new BankGrid(tab, itemsWidget.getBounds(), itemsWidget.getScrollY(), 0);
		if (!grid.inGrid(mouse))
		{
			// Dropped somewhere else (another tab, the inventory, ...): the game handles it
			return;
		}

		int[] layout = layoutStore.getLayout(tab);
		if (layout == null)
		{
			return;
		}
		int from = indexOf(layout, itemManager.canonicalize(itemId));
		if (from < 0)
		{
			return;
		}

		int[] cell = grid.cellAt(mouse);
		int to = cell[0] * LayoutSync.ROW + cell[1];
		boolean insert = client.getVarbitValue(VarbitID.BANK_INSERTMODE) == 1;
		layoutStore.setLayout(tab, LayoutSync.move(layout, from, to, insert));
		log.debug("Moved item {} from square {} to {} in tab {}", itemId, from, to, tab);
		clientThread.invokeLater(this::redrawBank);
	}

	private static int indexOf(int[] layout, int itemId)
	{
		for (int i = 0; i < layout.length; ++i)
		{
			if (layout[i] == itemId)
			{
				return i;
			}
		}
		return -1;
	}

	@Subscribe(priority = -10)
	public void onMenuOpened(MenuOpened event)
	{
		int tab = activeFreeformTab();
		if (tab > 0)
		{
			groupBoxEditor.addMenuEntries(tab);
		}
	}

	// ---- Following tabs that are moved ----

	/**
	 * Vanilla tabs can be dragged to swap or reorder them. The bank then holds the same items, but whole tabs have
	 * changed number. Spot that by comparing each tab with what each tab held last time, and move the saved layouts,
	 * unsorted rows and group boxes to follow their tabs.
	 */
	private void detectTabMoves()
	{
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		if (bank == null)
		{
			return;
		}

		List<Set<Integer>> now = new ArrayList<>();
		now.add(new HashSet<>());
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			now.add(new HashSet<>(tabCanonical[t]));
		}
		Set<Integer> allItems = new HashSet<>();
		for (Item item : bank.getItems())
		{
			if (item.getId() >= 0)
			{
				allItems.add(itemManager.canonicalize(item.getId()));
			}
		}

		List<Set<Integer>> before = lastTabContents;
		boolean sameItems = allItems.equals(lastBankItems);
		lastTabContents = now;
		lastBankItems = allItems;

		// Only a rearrangement if the bank holds exactly the same items as before
		if (before == null || !sameItems)
		{
			return;
		}

		int[] source = TabMatcher.match(before, now);
		if (source != null)
		{
			moveTabData(source, TabMatcher.emptied(source));
		}
	}

	/**
	 * @param source  for each tab, the tab whose data should now be its own (0 or itself to leave it)
	 * @param emptied tabs whose data should be cleared
	 */
	private void moveTabData(int[] source, Set<Integer> emptied)
	{
		if (client.getAccountHash() == -1)
		{
			return;
		}

		log.debug("Tabs moved: {} (emptied {})", Arrays.toString(source), emptied);

		// Read everything first, so a swap doesn't overwrite a tab before its data has been moved
		int[][] layouts = new int[TAB_COUNT + 1][];
		int[] unsorted = new int[TAB_COUNT + 1];
		List<List<GroupBox>> boxes = new ArrayList<>();
		boxes.add(new ArrayList<>());
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			layouts[t] = layoutStore.getLayout(t);
			unsorted[t] = layoutStore.getUnsortedRows(t);
			boxes.add(new ArrayList<>(groupBoxStore.get(t)));
		}

		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			int from = source[t];
			if (from != 0 && from != t)
			{
				layoutStore.setLayout(t, layouts[from]);
				layoutStore.setUnsortedRows(t, unsorted[from]);
				groupBoxStore.set(t, boxes.get(from));
			}
			else if (emptied.contains(t))
			{
				layoutStore.setLayout(t, null);
				layoutStore.setUnsortedRows(t, 0);
				groupBoxStore.set(t, new ArrayList<>());
			}
		}
	}

	// ---- What is in each tab ----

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
			List<Integer> canonical = new ArrayList<>();
			for (int i = idx; i < idx + count && i < items.length; ++i)
			{
				int id = items[i].getId();
				if (id >= 0)
				{
					canonical.add(itemManager.canonicalize(id));
				}
			}
			tabStart[t] = idx;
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
		return activeFreeformTab() > 0 ? appliedUnsortedRows : 0;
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
		toggleButton.setTextColor(on ? 0x00ff00 : 0xff981f);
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
		if (activeFreeformTab() != tab)
		{
			return;
		}

		rebuildTabMembership();
		layoutStore.setLayout(tab, LayoutSync.initial(tabCanonical[tab]));
		layoutStore.setUnsortedRows(tab, 0);
		redrawBank();
	}

	private void toggle()
	{
		config.enabled(!config.enabled());
		// onConfigChanged does the rest
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!event.getGroup().equals(FreeformBankConfig.GROUP))
		{
			return;
		}

		scheduleDiskSave();

		if (event.getKey().equals("enabled"))
		{
			clientThread.invokeLater(() ->
			{
				if (!config.enabled())
				{
					groupBoxEditor.setEditing(false);
				}
				redrawBank();
				updateToggleButton();
			});
		}
	}

	// ---- Saving to disk ----

	/**
	 * RuneLite only writes settings to disk every few minutes and when the client closes normally, so a crash would
	 * lose recent layout changes. Write them about a second after the last change instead; waiting a moment means
	 * moving several items in a row is written once.
	 */
	private synchronized void scheduleDiskSave()
	{
		if (pendingDiskSave != null)
		{
			pendingDiskSave.cancel(false);
		}
		pendingDiskSave = executor.schedule(() ->
		{
			log.debug("Writing freeform layouts to disk");
			configManager.sendConfig();
		}, DISK_SAVE_DELAY_MS, TimeUnit.MILLISECONDS);
	}

	// ---- Helpers ----

	/**
	 * @return the vanilla tab currently shown in the freeform layout, or 0 if none
	 */
	int activeFreeformTab()
	{
		return isBankOpen() ? appliedTab : 0;
	}

	private boolean isBankOpen()
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		return items != null && !items.isHidden();
	}
}
