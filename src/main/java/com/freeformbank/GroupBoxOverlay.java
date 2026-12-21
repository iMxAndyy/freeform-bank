package com.freeformbank;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Area;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws the open tab's group boxes, and the box being drawn in edit mode.
 */
class GroupBoxOverlay extends Overlay
{
	private static final Stroke BORDER = new BasicStroke(1);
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
		int tab = plugin.activeFreeformTab();
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (tab <= 0 || items == null || items.isHidden())
		{
			editor.setGrid(null);
			return null;
		}

		Rectangle area = items.getBounds();
		BankGrid grid = new BankGrid(tab, area, items.getScrollY(), plugin.getActiveUnsortedRows());
		editor.setGrid(grid);

		Shape oldClip = g.getClip();
		g.setClip(area);
		g.setFont(FontManager.getRunescapeSmallFont());

		for (GroupBox box : store.get(tab))
		{
			if (box.getParts().isEmpty())
			{
				continue;
			}
			Area outline = grid.outline(box);
			if (outline.intersects(area))
			{
				int[] labelCell = box.labelCell();
				Rectangle labelAt = grid.boxBounds(labelCell[0], labelCell[1], labelCell[0], labelCell[1]);
				drawBox(g, outline, labelAt, new Color(box.getColor(), true), box.getLabel());
			}
		}

		// The box being dragged out in edit mode
		int[] start = editor.getDragStart();
		int[] end = editor.getDragEnd();
		if (start != null && end != null)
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
		else if (editor.isEditing())
		{
			// Hint along the bottom of the item area
			String hint = "Editing boxes: drag to draw, drag inside a box to cut, right-click a box to change it";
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

	private void drawBox(Graphics2D g, Area outline, Rectangle r, Color color, String label)
	{
		if (config.fillBoxes())
		{
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 28));
			g.fill(outline);
		}

		g.setColor(color);
		g.setStroke(BORDER);
		g.draw(outline);

		if (label == null || label.isEmpty())
		{
			return;
		}

		// Label sits on the top edge, like a legend on a form group
		FontMetrics fm = g.getFontMetrics();
		int w = fm.stringWidth(label) + 6;
		int h = fm.getAscent() + 2;
		int x = r.x + 4;
		int y = r.y - h / 2;

		g.setColor(LABEL_BACKGROUND);
		g.fillRect(x, y, w, h);
		Shape clip = g.getClip();
		g.clipRect(x, y, w, h);
		g.setColor(color);
		g.drawString(label, x + 3, y + fm.getAscent());
		g.setClip(clip);
	}
}
