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
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Highlights items that are new to a freeform tab (they went in the first free square) until they're moved.
 */
class NewItemsOverlay extends Overlay
{
	private static final BasicStroke STROKE = new BasicStroke(1);

	private final Client client;
	private final FreeformBankPlugin plugin;
	private final FreeformBankConfig config;

	@Inject
	NewItemsOverlay(Client client, FreeformBankPlugin plugin, FreeformBankConfig config)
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
		if (!config.highlightNewItems())
		{
			return null;
		}

		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (items == null || items.isHidden())
		{
			return null;
		}

		Shape oldClip = g.getClip();
		g.setClip(items.getBounds());
		g.setColor(config.newItemColor());
		g.setStroke(STROKE);
		for (BankGrid grid : plugin.grids(items))
		{
			for (int pos : plugin.getNewItemSquares(grid.getTab()))
			{
				int row = pos / LayoutSync.ROW;
				int col = pos % LayoutSync.ROW;
				Rectangle r = grid.boxBounds(row, col, row, col);
				g.drawRoundRect(r.x + 2, r.y + 1, r.width - 4, r.height - 2, 6, 6);
			}
		}
		g.setClip(oldClip);
		return null;
	}
}
