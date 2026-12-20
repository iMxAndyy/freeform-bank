package com.freeformbank;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import lombok.Getter;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.util.ColorUtil;

/**
 * Edit mode for group boxes. While editing, dragging over the bank's item area draws a box instead of moving
 * items, and right-clicking a box offers rename/colour/delete. Everything here is client-side only.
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

	@Getter
	private volatile boolean editing;

	/** Latest grid snapshot from the overlay, or null when no freeform tab is showing */
	private volatile BankGrid grid;

	/** The box being dragged out: {row, col} of where the drag started and where the mouse is now */
	@Getter
	private volatile int[] dragStart;
	@Getter
	private volatile int[] dragEnd;

	@Inject
	GroupBoxEditor(Client client, ClientThread clientThread, ChatboxPanelManager chatboxPanelManager,
		ColorPickerManager colorPickerManager, GroupBoxStore store, FreeformBankConfig config)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.chatboxPanelManager = chatboxPanelManager;
		this.colorPickerManager = colorPickerManager;
		this.store = store;
		this.config = config;
	}

	void setEditing(boolean editing)
	{
		this.editing = editing;
		dragStart = null;
		dragEnd = null;
	}

	void setGrid(BankGrid grid)
	{
		this.grid = grid;
	}

	// ---- Drawing a box with the mouse (Swing thread) ----

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		BankGrid g = grid;
		// A click while a right-click menu is open is choosing a menu option, not starting a box
		if (!editing || g == null || client.isMenuOpen() || !SwingUtilities.isLeftMouseButton(e) || !g.getBounds().contains(e.getPoint()))
		{
			return e;
		}

		dragStart = g.cellAt(e.getPoint());
		dragEnd = dragStart;
		e.consume();
		return e;
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e)
	{
		BankGrid g = grid;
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
		BankGrid g = grid;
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
		BankGrid g = grid;
		if (editing && g != null && !client.isMenuOpen() && SwingUtilities.isLeftMouseButton(e) && g.getBounds().contains(e.getPoint()))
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
		// Boxes can't start inside the unsorted rows, which come and go
		int rowA = Math.max(0, start[0]);
		int rowB = Math.max(0, end[0]);

		List<GroupBox> boxes = store.get(tab);
		GroupBox box = GroupBox.add(boxes, new GroupBox.Part(rowA, start[1], rowB, end[1]), config.boxColor().getRGB());
		store.save(tab);
		if (box == null)
		{
			// Merged into an existing box, which already has a label
			return;
		}

		chatboxPanelManager.openTextInput("Label for this box (leave blank for none):")
			.onDone((String label) -> clientThread.invoke(() ->
			{
				box.setLabel(label.trim());
				store.save(tab);
			}))
			.build();
	}

	/**
	 * Add box options to the right-click menu, when editing and the mouse is over a box. Called from MenuOpened.
	 */
	void addMenuEntries(int tab)
	{
		BankGrid g = grid;
		if (!editing || g == null || g.getTab() != tab)
		{
			return;
		}

		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		Point p = new Point(mouse.getX(), mouse.getY());
		if (!g.getBounds().contains(p))
		{
			return;
		}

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

			String target = ColorUtil.wrapWithColorTag(box.getLabel().isEmpty() ? "Box" : box.getLabel(), new Color(box.getColor()));
			client.getMenu().createMenuEntry(-1)
				.setOption("Delete box")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e ->
				{
					boxes.remove(box);
					store.save(tab);
				});
			client.getMenu().createMenuEntry(-1)
				.setOption("Change colour")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> pickColour(tab, box));
			client.getMenu().createMenuEntry(-1)
				.setOption("Rename box")
				.setTarget(target)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> chatboxPanelManager.openTextInput("Label for this box (leave blank for none):")
					.value(box.getLabel())
					.onDone((String label) -> clientThread.invoke(() ->
					{
						box.setLabel(label.trim());
						store.save(tab);
					}))
					.build());
			return;
		}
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
