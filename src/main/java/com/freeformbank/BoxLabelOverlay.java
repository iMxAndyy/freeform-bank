package com.freeformbank;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Area;
import java.util.ArrayList;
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
 * Draws box names inside their boxes, over the items (so they can always be read), but under the right-click menu.
 * A name can be moved anywhere inside its box by holding Ctrl and dragging it (see {@link GroupBoxEditor}).
 */
class BoxLabelOverlay extends Overlay
{
	private static final Color BACKGROUND = new Color(0, 0, 0, 170);
	private static final String ELLIPSIS = "..";

	private final Client client;
	private final FreeformBankPlugin plugin;
	private final GroupBoxStore store;
	private final GroupBoxEditor editor;

	@Inject
	BoxLabelOverlay(Client client, FreeformBankPlugin plugin, GroupBoxStore store, GroupBoxEditor editor)
	{
		this.client = client;
		this.plugin = plugin;
		this.store = store;
		this.editor = editor;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		drawAfterInterface(InterfaceID.BANKMAIN);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		List<BankGrid> grids = items == null || items.isHidden() ? Collections.emptyList() : plugin.grids(items);
		if (grids.isEmpty())
		{
			editor.setLabels(Collections.emptyList());
			return null;
		}

		Shape oldClip = g.getClip();
		g.setClip(items.getBounds());
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = g.getFontMetrics();
		GroupBoxEditor.LabelDrag drag = editor.getLabelDrag();
		Rectangle dragAt = editor.getLabelDragAt();
		List<GroupBoxEditor.LabelSpot> spots = new ArrayList<>();

		for (BankGrid grid : grids)
		{
			for (GroupBox box : store.get(grid.getTab()))
			{
				String name = box.getLabel();
				if (name == null || name.isEmpty() || box.getParts().isEmpty())
				{
					continue;
				}

				Area outline = grid.outline(box);
				String text = fit(fm, name, outline.getBounds().width - 2 * BoxLabel.INSET - 2 * BoxLabel.PAD);
				if (text.isEmpty())
				{
					continue;
				}
				int w = fm.stringWidth(text) + 2 * BoxLabel.PAD;
				int h = fm.getAscent() + 4;

				Rectangle r;
				if (drag != null && drag.getBox() == box && dragAt != null)
				{
					r = dragAt;
				}
				else
				{
					int[] cell = box.labelCell();
					Point offset = box.getLabelX() == null || box.getLabelY() == null ? null : new Point(box.getLabelX(), box.getLabelY());
					r = BoxLabel.place(outline, grid.boxBounds(cell[0], cell[1], cell[0], cell[1]), offset, w, h);
				}

				Color colour = new Color(box.getColor());
				g.setColor(BACKGROUND);
				g.fillRoundRect(r.x, r.y, r.width, r.height, 4, 4);
				int baseline = r.y + fm.getAscent() + 1;
				g.setColor(Color.BLACK);
				g.drawString(text, r.x + BoxLabel.PAD + 1, baseline + 1);
				g.setColor(readable(colour));
				g.drawString(text, r.x + BoxLabel.PAD, baseline);

				spots.add(new GroupBoxEditor.LabelSpot(grid.getTab(), box, r, outline));
			}
		}

		editor.setLabels(spots);
		g.setClip(oldClip);
		return null;
	}

	/**
	 * @return the name, shortened to fit a width if needed
	 */
	private static String fit(FontMetrics fm, String name, int width)
	{
		if (fm.stringWidth(name) <= width)
		{
			return name;
		}
		for (int n = name.length() - 1; n > 0; --n)
		{
			String shorter = name.substring(0, n).trim() + ELLIPSIS;
			if (fm.stringWidth(shorter) <= width)
			{
				return shorter;
			}
		}
		return "";
	}

	/**
	 * @return the box's colour, lightened if it's too dark to read on the name's dark background
	 */
	private static Color readable(Color c)
	{
		double brightness = 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue();
		if (brightness >= 140)
		{
			return c;
		}
		double f = 0.5;
		return new Color(
			(int) (c.getRed() + (255 - c.getRed()) * f),
			(int) (c.getGreen() + (255 - c.getGreen()) * f),
			(int) (c.getBlue() + (255 - c.getBlue()) * f));
	}
}
