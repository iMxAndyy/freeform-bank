package com.freeformbank;

import com.google.inject.Provides;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_HEIGHT;
import static net.runelite.client.plugins.banktags.BankTagsPlugin.BANK_ITEM_WIDTH;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.inject.Inject;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetConfig;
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
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;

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
	internalName = "freeform-bank",
	description = "Lay out each of your bank tabs freely, with gaps",
	tags = {"bank", "layout", "tabs", "organize"}
)
public class FreeformBankPlugin extends Plugin
{
	private static final int TAB_COUNT = 9;
	/**
	 * The items at the top of the all-items view (those not in any of tabs 1-9), treated as their own tab for
	 * freeform: their layout, boxes and so on are saved under this number.
	 */
	static final int ALL_ITEMS = 10;
	/** The combined all-items view: the items not in any tab, then every tab's layout below them */
	static final int COMBINED = 11;
	private static final int[] TAB_VARBITS = {
		VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3,
		VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5, VarbitID.BANK_TAB_6,
		VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9,
	};
	private static final long DISK_SAVE_DELAY_MS = 1000;
	/** bankmain_finishbuilding's scroll height argument, counted from the end of the int stack */
	private static final int SCROLL_HEIGHT_ARG_FROM_END = 9;
	/** Ids for the button's art, drawn by the plugin. Negative so they don't clash with the game's */
	private static final int BUTTON_NORMAL_SPRITE = -17101;
	private static final int BUTTON_ACTIVE_SPRITE = -17102;
	private static final int BUTTON_GAP = 3;
	private static final int DEFAULT_BUTTON_HEIGHT = 22;
	/**
	 * Bank fillers are all the same item, so in layouts each filler in a tab is numbered instead: the first is this,
	 * the next one less, and so on. (Negative, so they can never clash with a real item.)
	 */
	private static final int FIRST_FILLER_ID = -1000;
	/** How see-through the bank draws placeholders (as Bank Tags does) */
	private static final int PLACEHOLDER_OPACITY = 120;
	/** Added to the right-click options of duplicates */
	private static final String COPY_SUFFIX = " <col=9f9f9f>(copy)</col>";
	/** How long an item dropped into another tab's section waits for the game to move it there */
	private static final int PENDING_DROP_TICKS = 5;
	private static final int CLOSE_BUTTON_FALLBACK_WIDTH = 32;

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
	private NewItemsOverlay newItemsOverlay;

	@Inject
	private GroupBoxOverlay groupBoxOverlay;

	@Inject
	private BoxImageOverlay boxImageOverlay;

	@Inject
	private BoxLabelOverlay boxLabelOverlay;

	@Inject
	private CopyMarkOverlay copyMarkOverlay;

	@Inject
	private BoxImages boxImages;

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
	private final List<Integer>[] tabCanonical = new List[ALL_ITEMS + 1];
	/** The bank slot each vanilla tab starts at. Index 0 is unused. */
	private final int[] tabStart = new int[ALL_ITEMS + 1];
	/** How many bank slots each tab has */
	private final int[] tabSlots = new int[ALL_ITEMS + 1];
	/**
	 * What each bank slot is called in layouts: its canonical item id, a filler's number (see
	 * {@link #FIRST_FILLER_ID}), or {@link LayoutSync#EMPTY} for an empty slot or a hidden filler
	 */
	private int[] slotIds = new int[0];

	/**
	 * What the bank was showing in freeform when it was last drawn: a tab (1-9, {@link #ALL_ITEMS}), the
	 * {@link #COMBINED} view, or 0 for none
	 */
	private int appliedTab;
	/** The tabs shown, in order down the item area: one, or several in the combined view */
	private List<Section> appliedSections = new ArrayList<>();
	/** Each shown tab's layout */
	private Map<Integer, int[]> appliedLayouts = new HashMap<>();
	/**
	 * Items newly added to the tab (or tabs) being shown, highlighted until moved. Only kept while that view stays
	 * open: switching tab or closing the bank clears them.
	 */
	private final Set<Integer> newItems = new HashSet<>();
	private int newItemsTab;

	/** The Freeform button by the bank's close button */
	private Widget buttonBackground;
	/** The size the button's art was last drawn at (width * 1000 + height), or 0 */
	private int buttonArtSize;

	/** The item being dragged within a freeform tab (-1 if none), and where the mouse last was */
	private int dragItemId = -1;
	/** The bank slot of the item being dragged */
	private int dragSlot = -1;
	private Point dragMouse;
	/** The bank slot of the item the dragged item was last over, or -1 */
	private int dragOnSlot = -1;
	/**
	 * In the combined view, the tab whose section the dragged item was last over an empty part of, when that's sent to
	 * the tab's button so the game moves the item there; or -1
	 */
	private int dragToTab = -1;

	/**
	 * Items dropped onto another tab's item in the combined view, waiting for the game to move them into that tab, and
	 * the square each should then go on (by canonical item id)
	 */
	private final Map<Integer, PendingDrop> pendingDrops = new HashMap<>();

	/**
	 * Duplicates being shown, by the child of the bank's item area they're drawn on. A duplicate is drawn on a spare
	 * item square (past the end of the bank), and clicking it is passed on to the real item's slot.
	 */
	private final Map<Integer, Copy> copies = new HashMap<>();
	/**
	 * The bank's spare squares (past its last item) duplicates were drawn on, to clear them before the bank is next
	 * drawn. They have to be the bank's own squares: the game only offers an item's options on those.
	 */
	private final List<Widget> copyWidgets = new ArrayList<>();
	/** The duplicate being dragged, if any */
	private Copy dragCopy;

	@AllArgsConstructor
	private static class Copy
	{
		final int tab;
		/** Its square in the tab's layout */
		final int pos;
		/** The real item's bank slot, and what it holds */
		final int slot;
		final int itemId;
		/** What it's drawn on, and where */
		final Widget widget;
		final int x;
		final int y;
	}

	@AllArgsConstructor
	private static class PendingDrop
	{
		final int tab;
		final int square;
		final boolean insert;
		final int tick;
	}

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
		for (int t = 1; t <= ALL_ITEMS; ++t)
		{
			tabCanonical[t] = new ArrayList<>();
		}
		overlayManager.add(newItemsOverlay);
		overlayManager.add(boxImageOverlay);
		overlayManager.add(boxLabelOverlay);
		overlayManager.add(copyMarkOverlay);
		// The folder people put box background images in (.runelite/plugin-data/freeform-bank)
		executor.execute(() ->
		{
			try
			{
				Filepath dir = getPluginDirectory();
				dir.createDirectories();
				boxImages.setDirectory(dir);
			}
			catch (IOException e)
			{
				log.warn("Couldn't set up the Freeform Bank folder for box images", e);
			}
		});
		overlayManager.add(groupBoxOverlay);
		mouseManager.registerMouseListener(groupBoxEditor);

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
		overlayManager.remove(newItemsOverlay);
		overlayManager.remove(boxImageOverlay);
		overlayManager.remove(boxLabelOverlay);
		overlayManager.remove(copyMarkOverlay);
		boxImages.setDirectory(null);
		overlayManager.remove(groupBoxOverlay);
		mouseManager.unregisterMouseListener(groupBoxEditor);
		groupBoxEditor.cancelDrag();
		groupBoxStore.clearCache();
		layoutStore.clearCache();
		appliedTab = 0;
		dragItemId = -1;
		pendingDrops.clear();
		clientThread.invokeLater(() ->
		{
			if (buttonBackground != null)
			{
				buttonBackground.setHidden(true);
			}
			buttonBackground = null;
			client.getSpriteOverrides().remove(BUTTON_NORMAL_SPRITE);
			client.getSpriteOverrides().remove(BUTTON_ACTIVE_SPRITE);
			buttonArtSize = 0;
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
			groupBoxEditor.cancelDrag();
			clearNewItems();
			lastTabContents = null;
			lastBankItems = null;
			appliedTab = 0;
			pendingDrops.clear();
			for (int t = 1; t <= ALL_ITEMS; ++t)
			{
				tabCanonical[t] = new ArrayList<>();
			}
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (!isBankOpen() && newItemsTab != 0)
		{
			clearNewItems();
		}
		if (activeFreeformTab() == 0)
		{
			// Left the freeform view (or closed the bank) mid-drag
			groupBoxEditor.cancelDrag();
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
			clearCopies();
			if (config.enabled())
			{
				// Work out which slots are in which tab again: the bank can change between the game starting to draw
				// it and finishing (e.g. when a placeholder is released)
				rebuildTabMembership();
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

		checkCopies();
		if (appliedTab == 0 && newItemsTab != 0)
		{
			// Left the freeform tab (all items, a search, freeform turned off, ...)
			clearNewItems();
		}
		if (appliedTab > 0)
		{
			Widget title = client.getWidget(InterfaceID.Bankmain.TITLE);
			if (title != null)
			{
				title.setText(tabName(appliedTab) + " <col=ff981f>(freeform)</col>");
			}
		}
		updateToggleButton();
	}

	/**
	 * Move the open tab's items to their squares in its freeform layout. Runs just before bankmain_finishbuilding,
	 * after the game has placed the items itself. In the combined all-items view, each tab's layout is placed one
	 * below the other.
	 */
	private void applyLayout()
	{
		int view = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
		if (view == 0)
		{
			switch (config.allItemsMode())
			{
				case SEPARATE:
					view = ALL_ITEMS;
					break;
				case COMBINED:
					view = COMBINED;
					break;
				default:
					return;
			}
		}
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (view < 1 || view > COMBINED || bank == null || itemsWidget == null || client.getAccountHash() == -1)
		{
			return;
		}

		// The tabs to show: just the one, or for the combined view the items not in any tab, then each tab in turn
		List<Integer> tabs = new ArrayList<>();
		if (view == COMBINED)
		{
			for (int t : new int[]{ALL_ITEMS, 1, 2, 3, 4, 5, 6, 7, 8, 9})
			{
				if (!tabCanonical[t].isEmpty())
				{
					tabs.add(t);
				}
			}
		}
		else
		{
			tabs.add(view);
		}

		// Check every item first, so the view is either all freeform or left as the game drew it
		Map<Integer, Map<Integer, Widget>> widgetsByTab = new HashMap<>();
		for (int tab : tabs)
		{
			Map<Integer, Widget> widgets = tabWidgets(tab, bank, itemsWidget);
			if (widgets == null)
			{
				return;
			}
			widgetsByTab.put(tab, widgets);
		}

		if (view == ALL_ITEMS || view == COMBINED)
		{
			// Hide what isn't shown: the dividers, and in the separate tab the other tabs' items
			int from = view == ALL_ITEMS ? tabStart[ALL_ITEMS] : 0;
			int to = tabStart[ALL_ITEMS] + tabSlots[ALL_ITEMS];
			Widget[] children = itemsWidget.getChildren();
			for (int i = 0; children != null && i < children.length; ++i)
			{
				if (children[i] != null && (i < from || i >= to))
				{
					children[i].setHidden(true);
				}
			}
		}
		List<Widget> spares = spareSquares(itemsWidget, bank);
		// Duplicates of items from other tabs, drawn once every real item is in place: {tab, square, item, x, y}
		List<int[]> linkedCopies = new ArrayList<>();

		if (view != newItemsTab)
		{
			// New-item highlights only last while you stay on the view they arrived in
			newItems.clear();
			newItemsTab = view;
		}
		expirePendingDrops();
		followNewVersions();

		List<Section> sections = new ArrayList<>();
		Map<Integer, int[]> layouts = new HashMap<>();
		Set<Integer> inLayouts = new HashSet<>();
		int y = 0;
		for (int i = 0; i < tabs.size(); ++i)
		{
			int tab = tabs.get(i);
			int[] layout = syncLayout(tab);
			layouts.put(tab, layout);
			for (int id : layout)
			{
				inLayouts.add(id);
			}

			Map<Integer, Widget> widgets = widgetsByTab.get(tab);
			for (Widget w : widgets.values())
			{
				// Decide what happens to a drop at the moment the mouse is released, before the game acts on it
				w.setOnDragCompleteListener((JavaScriptCallback) this::onItemDragComplete);
			}
			// The first square an item is on gets the real item; any more are duplicates of it
			Map<Integer, Widget> placed = new HashMap<>();
			for (int pos = 0; pos < layout.length; ++pos)
			{
				if (layout[pos] == LayoutSync.EMPTY)
				{
					continue;
				}
				int x = BankGrid.START_X + (pos % LayoutSync.ROW) * BankGrid.CELL_W;
				int top = y + (pos / LayoutSync.ROW) * BankGrid.CELL_H;
				if (LayoutSync.isLinked(layout[pos]))
				{
					linkedCopies.add(new int[]{tab, pos, LayoutSync.itemOf(layout[pos]), x, top});
					continue;
				}
				Widget w = widgets.remove(layout[pos]);
				if (w != null)
				{
					placed.put(layout[pos], w);
					w.setOriginalX(x);
					w.setOriginalY(top);
					w.revalidate();
					continue;
				}
				Widget real = placed.get(layout[pos]);
				Widget square = real == null ? null : nextSpare(spares);
				if (square != null)
				{
					drawCopy(square, real, x, top);
					copies.put(square.getIndex(), new Copy(tab, pos, real.getIndex(), real.getItemId(), square, x, top));
				}
			}
			if (!widgets.isEmpty())
			{
				log.debug("Items with no square in tab {}'s layout: {}", tab, widgets.keySet());
			}

			int rows = Math.max(rowsOf(layout), boxRows(tab));
			if (view == COMBINED)
			{
				rows = Math.max(1, rows);
				boolean last = i == tabs.size() - 1;
				int height = rows * BankGrid.CELL_H + Section.GAP;
				// The last section takes everything below it, so items can be dropped further down
				sections.add(new Section(tab, y, rows, last ? 0 : height));
				y += height;
			}
			else
			{
				sections.add(Section.whole(tab));
				// The whole layout, plus a spare row to drag items into
				y = (rows + 1) * BankGrid.CELL_H;
			}
		}

		// Items stay marked as new until they're moved, or leave the view
		newItems.retainAll(inLayouts);

		for (int[] c : linkedCopies)
		{
			drawLinkedCopy(itemsWidget, bank, spares, c[0], c[1], c[2], c[3], c[4]);
		}

		if (!config.showBankFillers())
		{
			hideFillers(view, bank, itemsWidget);
		}

		// Make the bank scroll far enough for the whole layout
		int height = view == COMBINED ? y - Section.GAP + BankGrid.CELL_H : y;
		int[] stack = client.getIntStack();
		int heightArg = client.getIntStackSize() - SCROLL_HEIGHT_ARG_FROM_END;
		if (view == ALL_ITEMS || view == COMBINED)
		{
			// The game's own height is for the whole all-items view, which isn't shown
			stack[heightArg] = Math.max(height, itemsWidget.getHeight());
		}
		else
		{
			stack[heightArg] = Math.max(stack[heightArg], height);
		}

		appliedTab = view;
		appliedSections = sections;
		appliedLayouts = layouts;
	}

	/**
	 * @return the bank's spare item squares, to draw duplicates on: those for its empty slots (the bank often has a few
	 * at the end, and one where a placeholder was released), then any past its last slot. They have to be the game's
	 * own item squares, as the game only offers an item's options on those.
	 */
	private static List<Widget> spareSquares(Widget itemsWidget, ItemContainer bank)
	{
		List<Widget> spares = new ArrayList<>();
		Widget[] children = itemsWidget.getChildren();
		int bankSize = bank.getItems().length;
		for (int i = 0; children != null && i < children.length; ++i)
		{
			Widget c = children[i];
			if (c != null && c.getOriginalWidth() == BANK_ITEM_WIDTH && c.getOriginalHeight() == BANK_ITEM_HEIGHT
				&& isEmptySlot(bank, i) && (c.isSelfHidden() || c.getItemId() < 0))
			{
				spares.add(c);
			}
		}
		if (spares.isEmpty() && log.isDebugEnabled())
		{
			// Describe what's past the bank's last slot, to see why none of it can be used
			int total = children == null ? 0 : children.length;
			StringBuilder sb = new StringBuilder();
			for (int i = Math.max(0, bankSize - 3); children != null && i < Math.min(total, bankSize + 6); ++i)
			{
				Widget c = children[i];
				sb.append(i).append(c == null ? "=null " : "=" + c.getOriginalWidth() + "x" + c.getOriginalHeight()
					+ (c.isSelfHidden() ? " hidden" : "") + " item " + c.getItemId() + " type " + c.getType() + "; ");
			}
			log.debug("No spare squares: bank has {} slots, the item area {} squares. Around the end: {}", bankSize, total, sb);
		}
		return spares;
	}

	/**
	 * @return whether a bank slot holds nothing (or is past the bank's last slot)
	 */
	private static boolean isEmptySlot(ItemContainer bank, int slot)
	{
		if (slot >= bank.getItems().length)
		{
			return true;
		}
		Item item = bank.getItem(slot);
		return item == null || item.getId() < 0;
	}

	@Nullable
	private Widget nextSpare(List<Widget> spares)
	{
		if (spares.isEmpty())
		{
			log.debug("No spare bank squares left to draw a duplicate on");
			return null;
		}
		Widget w = spares.remove(0);
		copyWidgets.add(w);
		return w;
	}

	/**
	 * Draw a duplicate of an item that's in another tab. Its look and options come from the item's own square if the
	 * game has drawn it, otherwise from another item like it (a placeholder or not) that's shown.
	 */
	private void drawLinkedCopy(Widget itemsWidget, ItemContainer bank, List<Widget> spares, int tab, int pos, int itemId, int x, int y)
	{
		int slot = slotOf(itemId);
		Item item = slot < 0 ? null : bank.getItem(slot);
		if (item == null)
		{
			return;
		}
		boolean placeholder = isPlaceholder(item.getId());
		Widget own = itemsWidget.getChild(slot);
		Widget template = own != null && own.getItemId() == item.getId() && own.getActions() != null ? own : null;
		for (int i = 0; template == null && i < tabStart[ALL_ITEMS] + tabSlots[ALL_ITEMS]; ++i)
		{
			Widget w = itemsWidget.getChild(i);
			if (w != null && !w.isHidden() && w.getItemId() >= 0 && w.getActions() != null
				&& w.getItemId() != ItemID.BANK_FILLER && isPlaceholder(w.getItemId()) == placeholder)
			{
				template = w;
			}
		}
		Widget square = template == null ? null : nextSpare(spares);
		if (square == null)
		{
			log.debug("Couldn't draw a duplicate of item {} in tab {}", itemId, tab);
			return;
		}
		drawCopy(square, template, x, y);
		square.setItemId(item.getId());
		square.setItemQuantity(item.getQuantity());
		// The game doesn't redraw squares in tabs that aren't shown, so the item's own square can still look like a
		// placeholder after the item is put back in the bank: go by the item itself
		square.setOpacity(placeholder ? PLACEHOLDER_OPACITY : 0);
		square.setName("<col=ff9040>" + itemManager.getItemComposition(item.getId()).getName() + "</col>");
		copies.put(square.getIndex(), new Copy(tab, pos, slot, item.getId(), square, x, y));
	}

	private static boolean isFiller(int layoutId)
	{
		return layoutId <= FIRST_FILLER_ID && layoutId > LayoutSync.linked(0);
	}

	private boolean isPlaceholder(int itemId)
	{
		ItemComposition def = itemManager.getItemComposition(itemId);
		return def.getPlaceholderTemplateId() != -1;
	}

	/**
	 * @return the bank slot holding an item (by its id in layouts), or -1
	 */
	private int slotOf(int layoutId)
	{
		for (int i = 0; i < slotIds.length; ++i)
		{
			if (slotIds[i] == layoutId)
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * Draw a duplicate of an item: the same item, count, name and options, on another square. Clicking it is passed on
	 * to the real item (see {@link #onMenuOptionClicked}); dragging it only ever moves it within the layout.
	 */
	private void drawCopy(Widget c, Widget real, int x, int y)
	{
		c.setItemId(real.getItemId());
		c.setItemQuantity(real.getItemQuantity());
		c.setItemQuantityMode(real.getItemQuantityMode());
		c.setName(real.getName());
		c.setOpacity(real.getOpacity());
		c.setBorderType(real.getBorderType());
		c.clearActions();
		String[] actions = real.getActions();
		for (int i = 0; actions != null && i < actions.length; ++i)
		{
			if (actions[i] != null)
			{
				c.setAction(i, actions[i]);
			}
		}
		c.setClickMask(real.getClickMask() | WidgetConfig.DRAG | WidgetConfig.DRAG_ON);
		c.setDragDeadZone(real.getDragDeadZone());
		c.setDragDeadTime(real.getDragDeadTime());
		// Scroll the bank when dragged near its edge, like the real items (as Bank Tags does)
		c.setOnDragListener(ScriptID.BANKMAIN_DRAGSCROLL, ScriptEvent.WIDGET_ID, ScriptEvent.WIDGET_INDEX,
			ScriptEvent.MOUSE_X, ScriptEvent.MOUSE_Y, InterfaceID.Bankmain.SCROLLBAR, 0);
		c.setOnDragCompleteListener((JavaScriptCallback) this::onItemDragComplete);
		c.setHasListener(true);
		c.setXPositionMode(real.getXPositionMode());
		c.setYPositionMode(real.getYPositionMode());
		c.setOriginalWidth(real.getOriginalWidth());
		c.setOriginalHeight(real.getOriginalHeight());
		c.setOriginalX(x);
		c.setOriginalY(y);
		c.setHidden(false);
		c.revalidate();
	}

	/**
	 * Take the duplicates off the squares they were drawn on, before the bank is drawn again.
	 */
	private void clearCopies()
	{
		copies.clear();
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		for (Widget c : copyWidgets)
		{
			// Leave it alone if the game now uses that square for a real item
			if (itemsWidget != null && bank != null && itemsWidget.getChild(c.getIndex()) == c && isEmptySlot(bank, c.getIndex()))
			{
				c.setHidden(true);
				c.setItemId(-1);
				c.clearActions();
				c.setOnDragCompleteListener((Object[]) null);
			}
		}
		copyWidgets.clear();
	}

	/**
	 * Make sure every duplicate is still shown where it was put, once the game has finished drawing the bank.
	 */
	private void checkCopies()
	{
		for (Copy copy : copies.values())
		{
			Widget w = copy.widget;
			if (w.isSelfHidden() || w.getOriginalX() != copy.x || w.getOriginalY() != copy.y || w.getItemId() != copy.itemId
				|| w.getOriginalWidth() != BANK_ITEM_WIDTH || w.getOriginalHeight() != BANK_ITEM_HEIGHT)
			{
				log.debug("Duplicate of item {} on square {} was changed while the bank was drawn (hidden {}, at {},{}, item {},"
					+ " size {}x{}); putting it back", copy.itemId, w.getIndex(), w.isSelfHidden(), w.getOriginalX(),
					w.getOriginalY(), w.getItemId(), w.getOriginalWidth(), w.getOriginalHeight());
				w.setItemId(copy.itemId);
				w.setOriginalX(copy.x);
				w.setOriginalY(copy.y);
				w.setOriginalWidth(BANK_ITEM_WIDTH);
				w.setOriginalHeight(BANK_ITEM_HEIGHT);
				w.setHidden(false);
				w.revalidate();
			}
		}
	}

	/**
	 * @return the squares duplicates are shown on
	 */
	List<Widget> getCopyWidgets()
	{
		List<Widget> widgets = new ArrayList<>();
		for (Copy copy : copies.values())
		{
			widgets.add(copy.widget);
		}
		return widgets;
	}

	private boolean isCopy(Widget w)
	{
		return w != null && w.getId() == InterfaceID.Bankmain.ITEMS && copies.containsKey(w.getIndex());
	}

	/**
	 * Hide the bank fillers in what's shown. They're all the same item, so they can't each have a square in a layout,
	 * and they're not needed: freeform layouts have real gaps.
	 */
	private void hideFillers(int view, ItemContainer bank, Widget itemsWidget)
	{
		int from = view == COMBINED ? 0 : tabStart[view];
		int to = view == COMBINED ? tabStart[ALL_ITEMS] + tabSlots[ALL_ITEMS] : tabStart[view] + tabSlots[view];
		for (int slot = from; slot < to; ++slot)
		{
			Item item = bank.getItem(slot);
			Widget w = itemsWidget.getChild(slot);
			if (item != null && item.getId() == ItemID.BANK_FILLER && w != null)
			{
				w.setHidden(true);
			}
		}
	}

	/**
	 * @return the tab's item widgets by canonical item id, or null if any can't safely be moved
	 */
	@Nullable
	private Map<Integer, Widget> tabWidgets(int tab, ItemContainer bank, Widget itemsWidget)
	{
		// The tab's items are its own bank slots, one widget per slot
		int start = tabStart[tab];
		int count = tabSlots[tab];
		Map<Integer, Widget> widgets = new HashMap<>();
		for (int slot = start; slot < start + count; ++slot)
		{
			Widget w = itemsWidget.getChild(slot);
			Item item = bank.getItem(slot);
			if (item == null || item.getId() < 0)
			{
				// An empty slot: after the last item in all-items, or where a placeholder was just released (the game
				// leaves a gap in the tab until the bank is next reopened)
				continue;
			}
			if (item != null && item.getId() == ItemID.BANK_FILLER && !config.showBankFillers())
			{
				// Fillers only hold gaps open in the game's own order; freeform has real gaps, so they're hidden
				continue;
			}
			if (w == null || item == null || slot >= slotIds.length)
			{
				log.debug("Tab {}: slot {} has no square or item (square {}, item {}, slots known {}); not applying the freeform layout",
					tab, slot, w != null, item != null, slotIds.length);
				return null;
			}
			if (w.isHidden())
			{
				// Some of the tab is hidden, e.g. by a bank search: leave the game's own view alone
				log.debug("Tab {}: slot {} (item {}) is hidden; tab is slots {}-{} of {}; not applying the freeform layout",
					tab, slot, item.getId(), start, start + count - 1, bank.getItems().length);
				return null;
			}
			if (w.getItemId() != item.getId())
			{
				// Never move an item unless we're certain which bank slot it is
				log.debug("Slot {} shows item {} but holds {}; not applying the freeform layout", slot, w.getItemId(), item.getId());
				return null;
			}
			widgets.put(slotIds[slot], w);
		}
		return widgets;
	}

	/**
	 * Bring a tab's saved layout up to date with what's in the tab: new items go in the first free square (or, if
	 * they were just dropped there in the combined view, on the square they were dropped on).
	 */
	private int[] syncLayout(int tab)
	{
		int[] saved = layoutStore.getLayout(tab);
		if (saved == null)
		{
			int[] layout = LayoutSync.initial(tabCanonical[tab]);
			layoutStore.setLayout(tab, layout);
			return layout;
		}

		boolean linksChanged = updateLinkedCopies(tab, saved);
		// New items never go inside a box: boxes are categories, so an item only joins one when it's put there
		List<GroupBox> boxes = groupBoxStore.get(tab);
		LayoutSync.Result result = LayoutSync.sync(saved, tabCanonical[tab], this::matchKey,
			pos -> boxes.stream().anyMatch(b -> b.contains(pos / LayoutSync.ROW, pos % LayoutSync.ROW)));
		int[] layout = result.getLayout();
		boolean changed = result.isChanged() || linksChanged;
		for (int id : result.getAdded())
		{
			PendingDrop drop = pendingDrops.remove(id);
			int from = drop != null && drop.tab == tab ? indexOf(layout, id) : -1;
			if (from >= 0)
			{
				layout = LayoutSync.move(layout, from, drop.square, drop.insert);
				changed = true;
			}
			else
			{
				newItems.add(id);
			}
		}
		if (changed)
		{
			layoutStore.setLayout(tab, layout);
		}
		return layout;
	}

	/**
	 * When an item turns into another version of itself (e.g. its charges change), point its duplicates in every other
	 * tab at the new version. Done for all tabs at once, before any is brought up to date.
	 */
	private void followNewVersions()
	{
		Map<Integer, int[]> layouts = new HashMap<>();
		List<Integer> bankItems = new ArrayList<>();
		for (int t = 1; t <= ALL_ITEMS; ++t)
		{
			bankItems.addAll(tabCanonical[t]);
			int[] layout = layoutStore.getLayout(t);
			if (layout != null)
			{
				layouts.put(t, layout);
			}
		}

		Map<Integer, Integer> versions = LayoutSync.newVersions(layouts.values(), bankItems, this::matchKey);
		if (versions.isEmpty())
		{
			return;
		}
		log.debug("Duplicates following items that changed version: {}", versions);
		layouts.forEach((tab, layout) ->
		{
			boolean changed = false;
			for (int i = 0; i < layout.length; ++i)
			{
				Integer now = LayoutSync.isLinked(layout[i]) ? versions.get(LayoutSync.itemOf(layout[i])) : null;
				if (now != null)
				{
					layout[i] = LayoutSync.linked(now);
					changed = true;
				}
			}
			if (changed)
			{
				layoutStore.setLayout(tab, layout);
			}
		});
	}

	/**
	 * Keep a tab's duplicates pointing at their item wherever it is in the bank: a duplicate whose item has moved to
	 * another tab stays, as a copy of it there; one whose item is now in this tab becomes an ordinary duplicate (or the
	 * item itself, on that square); one whose item has left the bank is removed.
	 *
	 * @return whether the layout was changed (in place)
	 */
	private boolean updateLinkedCopies(int tab, int[] layout)
	{
		Set<Integer> inTab = new HashSet<>(tabCanonical[tab]);
		Set<Integer> inBank = new HashSet<>();
		for (int t = 1; t <= ALL_ITEMS; ++t)
		{
			inBank.addAll(tabCanonical[t]);
		}

		boolean changed = false;
		Set<Integer> seen = new HashSet<>();
		for (int i = 0; i < layout.length; ++i)
		{
			int id = layout[i];
			if (LayoutSync.isLinked(id))
			{
				int item = LayoutSync.itemOf(id);
				if (inTab.contains(item) || !inBank.contains(item))
				{
					layout[i] = inTab.contains(item) ? item : LayoutSync.EMPTY;
					changed = true;
				}
			}
			else if (id >= 0 && !inTab.contains(id) && inBank.contains(id) && !seen.add(id))
			{
				// The item has gone to another tab: its square here empties, but its duplicates stay, linked to it
				layout[i] = LayoutSync.linked(id);
				changed = true;
			}
		}
		return changed;
	}

	private void expirePendingDrops()
	{
		int now = client.getTickCount();
		pendingDrops.values().removeIf(d -> now - d.tick > PENDING_DROP_TICKS);
	}

	private static int rowsOf(int[] layout)
	{
		if (layout == null)
		{
			return 0;
		}
		return (layout.length + LayoutSync.ROW - 1) / LayoutSync.ROW;
	}

	/**
	 * @return how many rows the tab's group boxes reach down to
	 */
	private int boxRows(int tab)
	{
		int rows = 0;
		for (GroupBox box : groupBoxStore.get(tab))
		{
			for (GroupBox.Part part : box.getParts())
			{
				rows = Math.max(rows, part.getRow2() + 1);
			}
		}
		return rows;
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
			dragSlot = dragged.getIndex();
			dragCopy = copies.get(dragged.getIndex());
			net.runelite.api.Point m = client.getMouseCanvasPosition();
			dragMouse = new Point(m.getX(), m.getY());

			Widget on = client.getDraggedOnWidget();
			boolean onCopy = isCopy(on);
			boolean onItem = on != null && on.getId() == InterfaceID.Bankmain.ITEMS && !onCopy;
			dragOnSlot = onItem ? on.getIndex() : -1;
			if (dragCopy != null)
			{
				// A duplicate isn't a real bank slot, so the game must never act on a drag of one
				client.setDraggedOnWidget(null);
				dragToTab = -1;
			}
			else if (onItem && sameSection(dragged.getIndex(), on.getIndex()))
			{
				// Nulling the drop target each frame is how a drop is cancelled (Bank Tags does the same)
				client.setDraggedOnWidget(null);
			}
			else if (!onItem)
			{
				if (onCopy)
				{
					// Nor on a drop onto one: it counts as an empty part of its tab's section
					client.setDraggedOnWidget(null);
				}
				redirectToSection(dragged, dragMouse);
			}
			return;
		}

		if (dragItemId == -1)
		{
			return;
		}

		// The drag just ended
		int itemId = dragItemId;
		int slot = dragSlot;
		Point mouse = dragMouse;
		int onSlot = dragOnSlot;
		int toTab = dragToTab;
		Copy copy = dragCopy;
		dragItemId = -1;
		dragCopy = null;
		dragSlot = -1;
		dragMouse = null;
		dragOnSlot = -1;
		dragToTab = -1;
		if (copy != null)
		{
			moveCopy(copy, mouse);
		}
		else
		{
			moveInLayout(itemId, slot, mouse, onSlot, toTab);
		}
	}

	/**
	 * A duplicate was dragged: move it within its tab's layout. (It can't go to another tab: only the real item can.)
	 */
	private void moveCopy(Copy copy, Point mouse)
	{
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		int[] layout = layoutStore.getLayout(copy.tab);
		if (itemsWidget == null || mouse == null || layout == null || copy.pos >= layout.length)
		{
			return;
		}

		// Dropped on a square (in its own tab, or another tab's section in the combined view), or on a tab's button
		BankGrid grid = BankGrid.at(grids(itemsWidget), mouse);
		int tab;
		int to;
		if (grid != null)
		{
			tab = grid.getTab();
			int[] cell = grid.cellAt(mouse);
			to = cell[0] * LayoutSync.ROW + cell[1];
		}
		else
		{
			tab = tabUnder(mouse);
			to = -1;
		}
		if (tab <= 0)
		{
			return;
		}

		if (tab == copy.tab)
		{
			if (to >= 0)
			{
				boolean insert = client.getVarbitValue(VarbitID.BANK_INSERTMODE) == 1;
				layoutStore.setLayout(copy.tab, LayoutSync.move(layout, copy.pos, to, insert));
				clientThread.invokeLater(this::redrawBank);
			}
			return;
		}

		// To another tab: only the duplicate moves, never the real item
		int item = LayoutSync.itemOf(layout[copy.pos]);
		int[] here = layout.clone();
		here[copy.pos] = LayoutSync.EMPTY;
		int[] there = layoutStore.getLayout(tab);
		if (there == null)
		{
			there = LayoutSync.initial(tabCanonical[tab]);
		}
		int slot = slotOf(item);
		int entry = slot >= 0 && tabOfSlot(slot) == tab ? item : LayoutSync.linked(item);
		layoutStore.setLayout(copy.tab, here);
		layoutStore.setLayout(tab, LayoutSync.place(there, to, entry));
		log.debug("Moved a duplicate of item {} from tab {} to tab {}", item, copy.tab, tab);
		clientThread.invokeLater(this::redrawBank);
	}

	/**
	 * @return the tab whose button a point is over ({@link #ALL_ITEMS} for the all-items button), or 0
	 */
	private int tabUnder(Point p)
	{
		for (int t = 0; t <= TAB_COUNT; ++t)
		{
			Widget button = tabButton(t);
			if (button != null && button.getBounds().contains(p))
			{
				return t == 0 ? ALL_ITEMS : t;
			}
		}
		return 0;
	}

	/**
	 * Runs when a drag of one of the tab's items ends, before the game acts on the drop. Dropping onto another item
	 * would make the game reorder the real tab (swap or insert), so in freeform that drop is cancelled; the layout
	 * is changed instead (see {@link #onBeforeRender}). Drops onto anything else, like another tab (or, in the
	 * combined view, an item in another tab's section), go ahead.
	 */
	private void onItemDragComplete(ScriptEvent ev)
	{
		Widget target = ev.getTarget();
		Widget source = ev.getSource();
		if (isCopy(source))
		{
			// The game must never act on a drag of a duplicate: it isn't a real bank slot
			client.setDraggedOnWidget(null);
			return;
		}
		boolean onCopy = isCopy(target);
		boolean onItem = target != null && target.getId() == InterfaceID.Bankmain.ITEMS && !onCopy;
		if (appliedTab > 0 && onItem && (source == null || sameSection(source.getIndex(), target.getIndex())))
		{
			client.setDraggedOnWidget(null);
		}
		else if (source != null && !onItem)
		{
			if (onCopy)
			{
				client.setDraggedOnWidget(null);
			}
			net.runelite.api.Point m = client.getMouseCanvasPosition();
			redirectToSection(source, new Point(m.getX(), m.getY()));
		}
	}

	/**
	 * In the combined view, the space in a tab's section stands for that tab: an item dropped on an empty part of
	 * another tab's section is dropped on that tab's button instead, so the game moves it to that tab just as if it
	 * had been dropped on the button itself. (Dropping it on one of the tab's items is already the game's own move.)
	 */
	private void redirectToSection(Widget dragged, Point mouse)
	{
		dragToTab = -1;
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (appliedTab != COMBINED || itemsWidget == null || mouse == null)
		{
			return;
		}
		BankGrid grid = BankGrid.at(grids(itemsWidget), mouse);
		if (grid == null || grid.getTab() == tabOfSlot(dragged.getIndex()))
		{
			return;
		}
		Widget button = tabButton(grid.getTab() == ALL_ITEMS ? 0 : grid.getTab());
		if (button != null)
		{
			client.setDraggedOnWidget(button);
			dragToTab = grid.getTab();
		}
	}

	/**
	 * @return the game's button for a tab (0 for all items), or null if it can't be found for certain. The all-items
	 * button is the one offering "View all items"; the others offer "View tab" and are in tab order, left to right,
	 * one for each tab with items in it.
	 */
	@Nullable
	private Widget tabButton(int tab)
	{
		Widget tabs = client.getWidget(InterfaceID.Bankmain.TABS);
		if (tabs == null)
		{
			return null;
		}
		Widget all = null;
		List<Widget> numbered = new ArrayList<>();
		for (Widget[] children : new Widget[][]{tabs.getDynamicChildren(), tabs.getStaticChildren()})
		{
			for (Widget c : children == null ? new Widget[0] : children)
			{
				String[] actions = c == null || c.isHidden() ? null : c.getActions();
				if (actions == null)
				{
					continue;
				}
				for (String action : actions)
				{
					if ("View all items".equals(action))
					{
						all = c;
					}
					else if (action != null && action.startsWith("View tab"))
					{
						numbered.add(c);
					}
				}
			}
		}
		if (tab == 0)
		{
			return all;
		}

		int shown = 0;
		for (int varbit : TAB_VARBITS)
		{
			if (client.getVarbitValue(varbit) > 0)
			{
				++shown;
			}
		}
		if (numbered.size() != shown || tab > shown)
		{
			// Not what we expected to find: better not to drop anywhere
			log.debug("Found {} tab buttons for {} tabs", numbered.size(), shown);
			return null;
		}
		numbered.sort((a, b) -> Integer.compare(a.getRelativeX(), b.getRelativeX()));
		return numbered.get(tab - 1);
	}

	private void moveInLayout(int itemId, int slot, Point mouse, int onSlot, int toTab)
	{
		Widget itemsWidget = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (activeFreeformTab() <= 0 || itemsWidget == null || mouse == null)
		{
			return;
		}

		BankGrid grid = BankGrid.at(grids(itemsWidget), mouse);
		if (grid == null)
		{
			// Dropped somewhere else (another tab, the inventory, ...): the game handles it
			return;
		}

		// The dragged item as it's known in layouts (fillers each have their own number)
		int id = slot >= 0 && slot < slotIds.length ? slotIds[slot] : itemManager.canonicalize(itemId);
		int fromTab = tabShowing(id);
		int[] layout = layoutStore.getLayout(fromTab);
		int from = layout == null ? -1 : indexOf(layout, id);
		if (from < 0)
		{
			return;
		}

		int[] cell = grid.cellAt(mouse);
		int to = cell[0] * LayoutSync.ROW + cell[1];
		boolean insert = client.getVarbitValue(VarbitID.BANK_INSERTMODE) == 1;

		if (grid.getTab() != fromTab)
		{
			// Combined view: dropped in another tab's section. Dropping onto one of its items is the game's own move
			// into that tab; once the game has done it, put the item on the square it was dropped on (see
			// syncLayout). Dropping onto an empty part of the section was sent to the tab's button, which moves it too.
			if (id < 0)
			{
				// A filler, or a second slot of a non-stacking item, is renumbered in its new tab, so it just goes in the
				// first free square there
				return;
			}
			if (onSlot < 0 && toTab == grid.getTab())
			{
				pendingDrops.put(id, new PendingDrop(toTab, to, false, client.getTickCount()));
				log.debug("Item {} dropped into tab {} at square {}", itemId, toTab, to);
			}
			else if (onSlot >= 0 && tabOfSlot(onSlot) == grid.getTab())
			{
				int tick = client.getTickCount();
				pendingDrops.put(id, new PendingDrop(grid.getTab(), to, insert, tick));
				int target = onSlot < slotIds.length ? slotIds[onSlot] : LayoutSync.EMPTY;
				if (!insert && target >= 0)
				{
					// Swapping: the item it was dropped on goes the other way, onto the dragged item's square
					pendingDrops.put(target, new PendingDrop(fromTab, from, false, tick));
				}
				log.debug("Item {} dropped into tab {} at square {}", itemId, grid.getTab(), to);
			}
			return;
		}

		layoutStore.setLayout(fromTab, LayoutSync.move(layout, from, to, insert));
		// Moving a new item counts as having sorted it
		newItems.remove(id);
		log.debug("Moved item {} from square {} to {} in tab {}", itemId, from, to, fromTab);
		clientThread.invokeLater(this::redrawBank);
	}

	/**
	 * @return the shown tab whose layout has an item, or 0
	 */
	private int tabShowing(int canonicalId)
	{
		for (Map.Entry<Integer, int[]> e : appliedLayouts.entrySet())
		{
			if (indexOf(e.getValue(), canonicalId) >= 0)
			{
				return e.getKey();
			}
		}
		return 0;
	}

	/**
	 * @return the tab a bank slot belongs to (1-9, or {@link #ALL_ITEMS} for none)
	 */
	private int tabOfSlot(int slot)
	{
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			if (slot >= tabStart[t] && slot < tabStart[t] + tabSlots[t])
			{
				return t;
			}
		}
		return ALL_ITEMS;
	}

	/**
	 * @return whether two bank slots are in the same section of the view: always, except in the combined view
	 */
	private boolean sameSection(int slotA, int slotB)
	{
		return appliedTab != COMBINED || tabOfSlot(slotA) == tabOfSlot(slotB);
	}

	private static int indexOf(int[] layout, int itemId)
	{
		for (int i = 0; layout != null && i < layout.length; ++i)
		{
			if (layout[i] == itemId)
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * Add Duplicate-item to a freeform item's right-click options (just above Examine), and Remove-duplicate to an item
	 * shown more than once.
	 */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (activeFreeformTab() > 0 && event.getActionParam1() == InterfaceID.Bankmain.ITEMS
			&& copies.containsKey(event.getActionParam0()) && !event.getMenuEntry().getTarget().endsWith(COPY_SUFFIX))
		{
			// Say which squares are duplicates, so they aren't mistaken for the real item
			event.getMenuEntry().setTarget(event.getMenuEntry().getTarget() + COPY_SUFFIX);
		}
		if (activeFreeformTab() <= 0 || event.getActionParam1() != InterfaceID.Bankmain.ITEMS
			|| !"Examine".equals(event.getOption()))
		{
			return;
		}

		// Which tab and square was right-clicked
		int child = event.getActionParam0();
		Copy copy = copies.get(child);
		int tab;
		int pos;
		int id;
		if (copy != null)
		{
			tab = copy.tab;
			pos = copy.pos;
			id = appliedLayouts.get(tab) != null && pos < appliedLayouts.get(tab).length ? appliedLayouts.get(tab)[pos] : LayoutSync.EMPTY;
		}
		else
		{
			id = child >= 0 && child < slotIds.length ? slotIds[child] : LayoutSync.EMPTY;
			tab = tabShowing(id);
			pos = tab == 0 ? -1 : indexOf(appliedLayouts.get(tab), id);
		}
		boolean linked = LayoutSync.isLinked(id);
		if (id == LayoutSync.EMPTY || isFiller(id) || pos < 0)
		{
			// Not in a layout, or a filler
			return;
		}

		ItemComposition def = itemManager.getItemComposition(event.getItemId());
		boolean placeholder = def.getPlaceholderTemplateId() != -1;
		if (config.allowDuplicates() && !placeholder)
		{
			client.getMenu().createMenuEntry(-1)
				.setOption("Duplicate-item")
				.setTarget(event.getMenuEntry().getTarget())
				.setType(MenuAction.RUNELITE)
				.onClick(e -> duplicate(tab, pos, id));
		}
		if (linked || count(appliedLayouts.get(tab), id) > 1)
		{
			client.getMenu().createMenuEntry(-1)
				.setOption("Remove-duplicate")
				.setTarget(event.getMenuEntry().getTarget())
				.setType(MenuAction.RUNELITE)
				.onClick(e -> removeDuplicate(tab, pos, id));
		}
	}

	/**
	 * Clicking an option on a duplicate acts on the real item: the click is passed on to the real item's bank slot,
	 * the way Bank Tags does for its layouts.
	 */
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (event.getParam1() != InterfaceID.Bankmain.ITEMS)
		{
			return;
		}
		Copy copy = copies.get(event.getParam0());
		if (copy == null || event.getMenuAction() == MenuAction.RUNELITE)
		{
			return;
		}
		ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		Item real = bank == null ? null : bank.getItem(copy.slot);
		if (real == null || real.getId() != copy.itemId)
		{
			// The bank has changed since: rather do nothing than act on the wrong item
			event.consume();
			return;
		}
		event.getMenuEntry().setParam0(copy.slot);
	}

	private void duplicate(int tab, int pos, int id)
	{
		int[] layout = layoutStore.getLayout(tab);
		if (layout == null || pos >= layout.length || layout[pos] != id)
		{
			return;
		}
		layoutStore.setLayout(tab, LayoutSync.addCopy(layout, pos));
		redrawBank();
	}

	private void removeDuplicate(int tab, int pos, int id)
	{
		int[] layout = layoutStore.getLayout(tab);
		if (layout == null || pos >= layout.length || layout[pos] != id || (!LayoutSync.isLinked(id) && count(layout, id) < 2))
		{
			return;
		}
		layout = layout.clone();
		layout[pos] = LayoutSync.EMPTY;
		layoutStore.setLayout(tab, layout);
		redrawBank();
	}

	private static int count(int[] layout, int id)
	{
		int n = 0;
		for (int i = 0; layout != null && i < layout.length; ++i)
		{
			if (layout[i] == id)
			{
				++n;
			}
		}
		return n;
	}

	@Subscribe(priority = -10)
	public void onMenuOpened(MenuOpened event)
	{
		if (activeFreeformTab() > 0)
		{
			groupBoxEditor.addMenuEntries();
		}
	}

	// ---- Following tabs that are moved ----

	/**
	 * Vanilla tabs can be dragged to swap or reorder them. The bank then holds the same items, but whole tabs have
	 * changed number. Spot that by comparing each tab with what each tab held last time, and move the saved layouts,
	 * and group boxes to follow their tabs.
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
			Set<Integer> real = new HashSet<>(tabCanonical[t]);
			// Every tab's fillers are numbered the same way, so they say nothing about which tab is which
			real.removeIf(id -> id < 0);
			now.add(real);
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
		clearNewItems();

		// Read everything first, so a swap doesn't overwrite a tab before its data has been moved
		int[][] layouts = new int[TAB_COUNT + 1][];
		String[] backgrounds = new String[TAB_COUNT + 1];
		List<List<GroupBox>> boxes = new ArrayList<>();
		boxes.add(new ArrayList<>());
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			layouts[t] = layoutStore.getLayout(t);
			backgrounds[t] = layoutStore.getBackground(t);
			boxes.add(new ArrayList<>(groupBoxStore.get(t)));
		}

		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			int from = source[t];
			if (from != 0 && from != t)
			{
				layoutStore.setLayout(t, layouts[from]);
				layoutStore.setBackground(t, backgrounds[from]);
				groupBoxStore.set(t, boxes.get(from));
			}
			else if (emptied.contains(t))
			{
				layoutStore.setLayout(t, null);
				layoutStore.setBackground(t, null);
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
		slotIds = new int[items.length];
		int idx = 0;
		for (int t = 1; t <= TAB_COUNT; ++t)
		{
			int count = client.getVarbitValue(TAB_VARBITS[t - 1]);
			tabStart[t] = idx;
			tabSlots[t] = count;
			tabCanonical[t] = layoutIds(items, idx, Math.min(items.length, idx + count));
			idx += count;
		}

		// Whatever comes after the tabs isn't in any tab: the items at the top of the all-items view
		tabStart[ALL_ITEMS] = idx;
		tabSlots[ALL_ITEMS] = Math.max(0, items.length - idx);
		tabCanonical[ALL_ITEMS] = layoutIds(items, Math.min(idx, items.length), items.length);
	}

	/**
	 * Work out what one tab's slots are called in layouts (see {@link #slotIds}).
	 *
	 * @return the tab's items as known in layouts, in vanilla order
	 */
	private List<Integer> layoutIds(Item[] items, int from, int to)
	{
		List<Integer> ids = new ArrayList<>();
		int fillers = 0;
		// How many times each item has come up so far in the tab: items that don't stack can be in several slots
		Map<Integer, Integer> seen = new HashMap<>();
		for (int i = from; i < to; ++i)
		{
			int id = items[i].getId();
			int layoutId;
			if (id < 0)
			{
				layoutId = LayoutSync.EMPTY;
			}
			else if (id == ItemID.BANK_FILLER)
			{
				layoutId = config.showBankFillers() ? FIRST_FILLER_ID - fillers++ : LayoutSync.EMPTY;
			}
			else
			{
				int canonical = itemManager.canonicalize(id);
				int n = seen.merge(canonical, 1, Integer::sum) - 1;
				// The first slot is known by the item's id; any more each get their own number
				layoutId = LayoutSync.repeat(canonical, n);
			}
			slotIds[i] = layoutId;
			if (layoutId != LayoutSync.EMPTY)
			{
				ids.add(layoutId);
			}
		}
		return ids;
	}

	/**
	 * Items that are variants of each other (e.g. different charges of the same jewellery) count as the same item,
	 * so they keep their square in the layout when they change.
	 */
	private int matchKey(int itemId)
	{
		if (itemId < 0)
		{
			// A filler: only ever matches itself
			return itemId;
		}
		return ItemVariationMapping.map(itemManager.canonicalize(itemId));
	}

	private void clearNewItems()
	{
		newItems.clear();
		newItemsTab = 0;
	}

	/**
	 * @return the layout squares of a shown tab's items that are still marked as new
	 */
	List<Integer> getNewItemSquares(int tab)
	{
		List<Integer> squares = new ArrayList<>();
		int[] layout = appliedLayouts.get(tab);
		if (activeFreeformTab() <= 0 || layout == null)
		{
			return squares;
		}
		for (int pos = 0; pos < layout.length; ++pos)
		{
			if (newItems.contains(layout[pos]))
			{
				squares.add(pos);
			}
		}
		return squares;
	}

	/**
	 * @return a grid for each tab shown in freeform, top to bottom (empty if none)
	 */
	List<BankGrid> grids(Widget items)
	{
		List<BankGrid> grids = new ArrayList<>();
		if (activeFreeformTab() <= 0)
		{
			return grids;
		}
		Rectangle bounds = items.getBounds();
		for (Section section : appliedSections)
		{
			grids.add(new BankGrid(section, bounds, items.getScrollY()));
		}
		return grids;
	}

	static String tabName(int tab)
	{
		return tab == ALL_ITEMS || tab == COMBINED ? "All items" : "Tab " + tab;
	}

	// ---- The on/off button ----

	/**
	 * Show the Freeform button just left of the bank's close (X) button: a small square stone button drawn by the plugin
	 * with a grid icon, pressed in while freeform is on. Left-click toggles freeform; right-click offers Reset tab layout.
	 */
	private void updateToggleButton()
	{
		// The button lives on the bank's top layer, which is drawn after everything else in the bank (including the
		// title, which other plugins such as Bank Value add text to), so nothing covers it
		Widget top = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		Widget frame = client.getWidget(InterfaceID.Bankmain.FRAME);
		if (top == null || frame == null)
		{
			return;
		}

		if (buttonBackground == null || top.getChild(buttonBackground.getIndex()) != buttonBackground)
		{
			buttonBackground = top.createChild(-1, WidgetType.GRAPHIC);
			buttonBackground.setHasListener(true);
			buttonBackground.setName("<col=ff9040>Freeform view</col>");
			buttonBackground.setAction(0, "Toggle");
			buttonBackground.setAction(1, "Reset tab layout");
			buttonBackground.setAction(2, "Set tab background");
			buttonBackground.setAction(3, "Remove tab background");
			buttonBackground.setOnOpListener((JavaScriptCallback) e ->
			{
				switch (e.getOp())
				{
					case 2:
						confirmResetLayout();
						break;
					case 3:
						askForBackground();
						break;
					case 4:
						removeBackground();
						break;
					default:
						toggle();
				}
			});
		}
		// A square stone button as tall as the close button (so they line up), just to its left
		Widget close = findCloseButton(frame);
		int h = close != null && close.getHeight() > 0 ? close.getHeight() : DEFAULT_BUTTON_HEIGHT;
		int w = h;
		int x;
		int y;
		net.runelite.api.Point topAt = top.getCanvasLocation();
		if (close != null && topAt != null && close.getCanvasLocation() != null)
		{
			// Same place as before, beside the close button, worked out on screen since it's now on another layer
			x = close.getCanvasLocation().getX() - topAt.getX() - w - BUTTON_GAP;
			y = close.getCanvasLocation().getY() - topAt.getY();
		}
		else
		{
			x = top.getWidth() - w - CLOSE_BUTTON_FALLBACK_WIDTH;
			y = BUTTON_GAP;
		}

		boolean pressed = config.enabled();
		buildButtonArt(w, h);
		buttonBackground.setSpriteId(pressed ? BUTTON_ACTIVE_SPRITE : BUTTON_NORMAL_SPRITE);
		place(buttonBackground, x, y, w, h);
	}

	/**
	 * Draw the button's art (see {@link ButtonArt}) at the size it's shown, so it's never stretched: a normal version
	 * and a pressed-in "on" version, added to the game as custom sprites. Redrawn only if the size changes.
	 */
	private void buildButtonArt(int w, int h)
	{
		int size = w * 1000 + h;
		if (buttonArtSize == size)
		{
			return;
		}
		BufferedImage[] art = ButtonArt.build(w, h);
		client.getSpriteOverrides().put(BUTTON_NORMAL_SPRITE, ImageUtil.getImageSpritePixels(art[0], client));
		client.getSpriteOverrides().put(BUTTON_ACTIVE_SPRITE, ImageUtil.getImageSpritePixels(art[1], client));
		buttonArtSize = size;
	}


	private static void place(Widget w, int x, int y, int width, int height)
	{
		w.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
		w.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
		w.setOriginalX(x);
		w.setOriginalY(y);
		w.setOriginalWidth(width);
		w.setOriginalHeight(height);
		w.setHidden(false);
		w.revalidate();
	}

	@Nullable
	private static Widget findCloseButton(Widget frame)
	{
		for (Widget[] children : new Widget[][]{frame.getDynamicChildren(), frame.getStaticChildren()})
		{
			if (children == null)
			{
				continue;
			}
			for (Widget c : children)
			{
				String[] actions = c == null ? null : c.getActions();
				if (actions != null && Arrays.asList(actions).contains("Close"))
				{
					return c;
				}
			}
		}
		return null;
	}


	/**
	 * Throw away the open tab's freeform layout and rebuild it in vanilla order, after asking first.
	 */
	private void confirmResetLayout()
	{
		int view = activeFreeformTab();
		if (view <= 0)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Open a tab in the freeform view to reset its layout.", null);
			return;
		}

		if (view == COMBINED)
		{
			List<Integer> shown = new ArrayList<>();
			for (Section section : appliedSections)
			{
				shown.add(section.getTab());
			}
			chatboxPanelManager.openTextMenuInput("Reset freeform layouts to the game's order?")
				.option("1. Just the items not in a tab", () -> clientThread.invoke(() -> resetLayouts(view, Collections.singletonList(ALL_ITEMS))))
				.option("2. Every tab shown here", () -> clientThread.invoke(() -> resetLayouts(view, shown)))
				.option("3. Cancel", () -> { })
				.build();
			return;
		}

		chatboxPanelManager.openTextMenuInput("Reset the freeform layout of " + tabName(view).toLowerCase() + " to the game's order?")
			.option("1. Reset", () -> clientThread.invoke(() -> resetLayouts(view, Collections.singletonList(view))))
			.option("2. Cancel", () -> { })
			.build();
	}

	/**
	 * Ask for the file name of an image in the plugin's folder to show behind the whole open tab, under its boxes.
	 */
	private void askForBackground()
	{
		int tab = backgroundTab();
		if (tab <= 0)
		{
			return;
		}
		String current = layoutStore.getBackground(tab);
		chatboxPanelManager.openTextInput("Image to show behind " + tabName(tab).toLowerCase() + ", from the plugin's folder<br>(e.g. melee.png):")
			.value(current == null ? "" : current)
			.onDone((String input) ->
			{
				String name = input.trim();
				if (name.isEmpty())
				{
					return;
				}
				boxImages.load(name, (found, error) -> clientThread.invoke(() ->
				{
					if (error != null)
					{
						client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Couldn't use that image: " + error, null);
						return;
					}
					layoutStore.setBackground(tab, found);
				}));
			})
			.build();
	}

	private void removeBackground()
	{
		int tab = backgroundTab();
		if (tab > 0)
		{
			layoutStore.setBackground(tab, null);
		}
	}

	/**
	 * @return the tab a background is being set for, or 0 (with a message saying why) if none
	 */
	private int backgroundTab()
	{
		int view = activeFreeformTab();
		if (view <= 0 || view == COMBINED)
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
				view == COMBINED ? "Open the tab itself to set its background." : "Open a tab in the freeform view to set its background.", null);
			return 0;
		}
		return view;
	}

	/**
	 * @return how many rows a shown tab's layout (and its boxes) take up, at least one
	 */
	int tabRows(int tab)
	{
		return Math.max(1, Math.max(rowsOf(appliedLayouts.get(tab)), boxRows(tab)));
	}

	@Nullable
	String tabBackground(int tab)
	{
		return layoutStore.getBackground(tab);
	}

	private void resetLayouts(int view, List<Integer> tabs)
	{
		if (activeFreeformTab() != view)
		{
			return;
		}

		rebuildTabMembership();
		for (int tab : tabs)
		{
			layoutStore.setLayout(tab, LayoutSync.initial(tabCanonical[tab]));
		}
		clearNewItems();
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

		if (event.getKey().equals("showBankFillers") || event.getKey().equals("allItemsMode"))
		{
			clientThread.invokeLater(this::redrawBank);
		}
		else if (event.getKey().equals("enabled"))
		{
			clientThread.invokeLater(() ->
			{
				if (!config.enabled())
				{
					groupBoxEditor.cancelDrag();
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
	 * @return what's shown in freeform: a tab (1-9, {@link #ALL_ITEMS}), {@link #COMBINED}, or 0 if nothing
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
