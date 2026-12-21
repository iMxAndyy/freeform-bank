package com.freeformbank;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws a box around the unsorted row(s) at the top of a freeform tab.
 */
class UnsortedOverlay extends Overlay
{
	private final Client client;
	private final FreeformBankPlugin plugin;
	private final FreeformBankConfig config;

	@Inject
	UnsortedOverlay(Client client, FreeformBankPlugin plugin, FreeformBankConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		if (!config.highlightUnsorted())
		{
			return null;
		}

		int tab = plugin.activeFreeformTab();
		int rows = plugin.getActiveUnsortedRows();
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (tab <= 0 || rows <= 0 || items == null || items.isHidden())
		{
			return null;
		}

		// Rows -rows..-1 of the sorted area are the unsorted rows above it
		BankGrid grid = new BankGrid(tab, items.getBounds(), items.getScrollY(), rows);
		Rectangle box = grid.boxBounds(-rows, 0, -1, LayoutSync.ROW - 1);

		Shape oldClip = g.getClip();
		g.setClip(items.getBounds());

		g.setColor(config.unsortedColor());
		g.setStroke(new BasicStroke(1));
		g.drawRoundRect(box.x, box.y, box.width, box.height, 6, 6);

		// Label in the left gutter of the bank, beside the box
		g.setFont(FontManager.getRunescapeSmallFont());
		String label = "Unsorted";
		int textX = Math.max(items.getBounds().x + 2, box.x - g.getFontMetrics().stringWidth(label) - 4);
		g.drawString(label, textX, box.y + g.getFontMetrics().getAscent() + 2);

		g.setClip(oldClip);
		return null;
	}
}
