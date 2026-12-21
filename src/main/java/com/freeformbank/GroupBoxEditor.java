package com.freeformbank;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import lombok.Getter;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextMenuInput;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Filepath;

/**
 * Editing group boxes while Ctrl is held. With Ctrl held over a freeform tab, dragging draws a box (or grows or cuts
 * one) instead of moving items, clicks don't reach the bank, and right-clicking a box offers its options (colour,
 * border style, background image, delete).
 * Everything here is client-side only.
 */
@Singleton
class GroupBoxEditor extends MouseAdapter
{
	private final Client client;
	private final ClientThread clientThread;
	private final ChatboxPanelManager chatboxPanelManager;
	private final ColorPickerManager colorPickerManager;
	private final GroupBoxStore store;
	private final FreeformBankConfig config;
	private final BoxImages boxImages;
	private final BankSearch bankSearch;

	/** Latest grid snapshots from the overlay, one per tab shown (empty when no freeform tab is showing) */
	private volatile List<BankGrid> grids = Collections.emptyList();

	/** The tab of the box being dragged out */
	@Getter
	private volatile int dragTab;
	/** The box being dragged out: {row, col} of where the drag started and where the mouse is now */
	@Getter
	private volatile int[] dragStart;
	@Getter
	private volatile int[] dragEnd;

	@Inject
	GroupBoxEditor(Client client, ClientThread clientThread, ChatboxPanelManager chatboxPanelManager,
		ColorPickerManager colorPickerManager, GroupBoxStore store, FreeformBankConfig config, BoxImages boxImages,
		BankSearch bankSearch)
	{
		this.bankSearch = bankSearch;
		this.boxImages = boxImages;
		this.client = client;
		this.clientThread = clientThread;
		this.chatboxPanelManager = chatboxPanelManager;
		this.colorPickerManager = colorPickerManager;
		this.store = store;
		this.config = config;
	}

	/**
	 * Stop drawing a box, e.g. when the bank closes.
	 */
	void cancelDrag()
	{
		dragStart = null;
		dragEnd = null;
	}

	/**
	 * @return whether Ctrl is held, so clicks in a freeform tab edit boxes. Call on the client thread.
	 */
	boolean isCtrlHeld()
	{
		return client.isKeyPressed(KeyCode.KC_CONTROL);
	}

	void setGrids(List<BankGrid> grids)
	{
		this.grids = grids;
	}

	private BankGrid gridFor(int tab)
	{
		for (BankGrid g : grids)
		{
			if (g.getTab() == tab)
			{
				return g;
			}
		}
		return null;
	}

	// ---- Drawing a box with the mouse (Swing thread) ----

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		// A click while a right-click menu is open is choosing a menu option, not starting a box
		if (!e.isControlDown() || client.isMenuOpen() || !SwingUtilities.isLeftMouseButton(e))
		{
			return e;
		}
		BankGrid g = BankGrid.at(grids, e.getPoint());
		if (g == null)
		{
			return e;
		}

		// The box belongs to the tab it was started in, even if the mouse goes past the end of its section
		dragTab = g.getTab();
		dragStart = g.cellAt(e.getPoint());
		dragEnd = dragStart;
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e)
	{
		BankGrid g = gridFor(dragTab);
		if (dragStart == null || g == null)
		{
			return e;
		}

		dragEnd = g.cellAt(clampTo(g, e.getPoint()));
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		BankGrid g = gridFor(dragTab);
		int[] start = dragStart;
		if (start == null)
		{
			return e;
		}

		dragStart = null;
		dragEnd = null;
		e.consume();

		if (g == null)
		{
			return e;
		}

		int[] end = g.cellAt(clampTo(g, e.getPoint()));
		int tab = g.getTab();
		clientThread.invoke(() -> addBox(tab, start, end));
		return e;
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e)
	{
		if (e.isControlDown() && !client.isMenuOpen() && SwingUtilities.isLeftMouseButton(e) && BankGrid.at(grids, e.getPoint()) != null)
		{
			e.consume();
		}
		return e;
	}

	private static Point clampTo(BankGrid g, Point p)
	{
		// Let the drag keep going past the edge of the item area, but snap it to the nearest square
		int x = Math.max(g.getBounds().x, Math.min(g.getBounds().x + g.getBounds().width - 1, p.x));
		int y = Math.max(g.getBounds().y, Math.min(g.getBounds().y + g.getBounds().height - 1, p.y));
		return new Point(x, y);
	}

	// ---- Changing boxes (client thread) ----

	private void addBox(int tab, int[] start, int[] end)
	{
		int rowA = start[0];
		int rowB = end[0];

		List<GroupBox> boxes = store.get(tab);
		GroupBox box = GroupBox.add(boxes, new GroupBox.Part(rowA, start[1], rowB, end[1]), config.boxColor().getRGB());
		if (box != null)
		{
			box.setBorder(config.defaultBorderStyle().name());
		}
		save(tab);
	}

	/**
	 * Save a tab's boxes, and redraw the bank: in the combined all-items view, a box can change how tall its tab's
	 * section is.
	 */
	private void save(int tab)
	{
		store.save(tab);
		bankSearch.layoutBank();
	}

	/**
	 * Add box options to the right-click menu, when Ctrl is held and the mouse is over a box. Called from MenuOpened.
	 */
	void addMenuEntries()
	{
		if (!isCtrlHeld())
		{
			return;
		}

		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		Point p = new Point(mouse.getX(), mouse.getY());
		BankGrid g = BankGrid.at(grids, p);
		if (g == null)
		{
			return;
		}

		int tab = g.getTab();
		int[] cell = g.cellAt(p);
		List<GroupBox> boxes = store.get(tab);
		// Topmost (most recently drawn) box first
		for (int i = boxes.size() - 1; i >= 0; --i)
		{
			GroupBox box = boxes.get(i);
			if (!box.contains(cell[0], cell[1]))
			{
				continue;
			}

			// While editing boxes, the item under the mouse doesn't matter: show only the box's options (and Cancel)
			MenuEntry[] cancelOnly = Arrays.stream(client.getMenu().getMenuEntries())
				.filter(e -> e.getType() == MenuAction.CANCEL)
				.toArray(MenuEntry[]::new);
			client.getMenu().setMenuEntries(cancelOnly);

			String target = ColorUtil.wrapWithColorTag("Box", new Color(box.getColor()));
			client.getMenu().createMenuEntry(-1)
				.setOption("Delete box")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e ->
				{
					boxes.remove(box);
					save(tab);
				});
			client.getMenu().createMenuEntry(-1)
				.setOption("Change colour")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> pickColour(tab, box));
			if (box.getImage() != null)
			{
				client.getMenu().createMenuEntry(-1)
					.setOption("Remove background image")
					.setTarget(target)
					.setType(MenuAction.RUNELITE)
					.onClick(e ->
					{
						box.setImage(null);
						store.save(tab);
					});
			}
			client.getMenu().createMenuEntry(-1)
				.setOption("Border style")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> askForBorderStyle(tab, box));
			client.getMenu().createMenuEntry(-1)
				.setOption("Set background image")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> askForImage(tab, box));
			return;
		}
	}

	/**
	 * Offer the border styles in the chatbox, like the game's own "choose an option" menus.
	 */
	private void askForBorderStyle(int tab, GroupBox box)
	{
		BorderStyle current = box.borderStyle(config.defaultBorderStyle());
		ChatboxTextMenuInput menu = chatboxPanelManager.openTextMenuInput("Border style for this box (now: " + current + ")");
		BorderStyle[] styles = BorderStyle.values();
		for (int i = 0; i < styles.length; ++i)
		{
			BorderStyle style = styles[i];
			menu.option((i + 1) + ". " + style, () -> clientThread.invoke(() ->
			{
				box.setBorder(style.name());
				store.save(tab);
			}));
		}
		menu.build();
	}

	/**
	 * Ask for the file name of an image in the plugin's folder, check it loads, then show it behind the box.
	 */
	private void askForImage(int tab, GroupBox box)
	{
		Filepath dir = boxImages.getDirectory();
		String where = dir == null ? "the plugin's folder" : dir.toString();
		chatboxPanelManager.openTextInput("Image file name, in " + where + "<br>(e.g. teleports.png):")
			.value(box.getImage() == null ? "" : box.getImage())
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
					box.setImage(found);
					store.save(tab);
				}));
			})
			.build();
	}

	private void pickColour(int tab, GroupBox box)
	{
		Color initial = new Color(box.getColor(), true);
		SwingUtilities.invokeLater(() ->
		{
			RuneliteColorPicker picker = colorPickerManager.create(client, initial, "Box colour", false);
			picker.setOnColorChange(c -> clientThread.invoke(() -> box.setColor(c.getRGB())));
			picker.setOnClose(c -> clientThread.invoke(() ->
			{
				box.setColor(c.getRGB());
				store.save(tab);
			}));
			picker.setVisible(true);
		});
	}
}
