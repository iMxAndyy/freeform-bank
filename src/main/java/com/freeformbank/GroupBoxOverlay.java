package com.freeformbank;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws the box being drawn while Ctrl is held, and the Ctrl hint. Borders and background images are drawn behind the
 * items by {@link BoxImageOverlay}.
 */
class GroupBoxOverlay extends Overlay
{
	private static final Stroke DASHED = new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{4, 3}, 0);
	private static final Color LABEL_BACKGROUND = new Color(0, 0, 0, 190);
	private static final Color CUT_COLOR = new Color(255, 60, 60);

	private final Client client;
	private final FreeformBankPlugin plugin;
	private final FreeformBankConfig config;
	private final GroupBoxStore store;
	private final GroupBoxEditor editor;

	@Inject
	GroupBoxOverlay(Client client, FreeformBankPlugin plugin, FreeformBankConfig config, GroupBoxStore store, GroupBoxEditor editor)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.store = store;
		this.editor = editor;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		List<BankGrid> grids = items == null || items.isHidden() ? Collections.emptyList() : plugin.grids(items);
		editor.setGrids(grids);
		if (grids.isEmpty())
		{
			return null;
		}

		Rectangle area = items.getBounds();

		Shape oldClip = g.getClip();
		g.setClip(area);
		g.setFont(FontManager.getRunescapeSmallFont());

		// The box being dragged out
		int[] start = editor.getDragStart();
		int[] end = editor.getDragEnd();
		int tab = editor.getDragTab();
		BankGrid grid = grids.stream().filter(gr -> gr.getTab() == tab).findFirst().orElse(null);
		if (start != null && end != null && grid != null)
		{
			int rowA = Math.max(0, start[0]);
			int rowB = Math.max(0, end[0]);
			GroupBox.Part part = new GroupBox.Part(rowA, start[1], rowB, end[1]);
			Rectangle r = grid.boxBounds(part.getRow1(), part.getCol1(), part.getRow2(), part.getCol2());
			// Red when letting go would cut these squares out of a box, rather than add them
			boolean cut = GroupBox.enclosing(store.get(tab), part) != null;
			g.setColor(cut ? CUT_COLOR : config.boxColor());
			g.setStroke(DASHED);
			g.drawRect(r.x, r.y, r.width, r.height);
		}
		else if (editor.isCtrlHeld())
		{
			// Hint along the bottom of the item area
			String hint = "Ctrl: drag to draw a box, inside one to cut, a name to move it; right-click a box to change it";
			FontMetrics fm = g.getFontMetrics();
			int w = fm.stringWidth(hint) + 6;
			int x = area.x + (area.width - w) / 2;
			int y = area.y + area.height - fm.getHeight() - 4;
			g.setColor(LABEL_BACKGROUND);
			g.fillRect(x, y, w, fm.getHeight() + 2);
			g.setColor(Color.YELLOW);
			g.drawString(hint, x + 3, y + fm.getAscent() + 1);
		}

		g.setClip(oldClip);
		return null;
	}
}
