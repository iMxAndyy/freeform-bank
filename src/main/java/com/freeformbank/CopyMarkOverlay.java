package com.freeformbank;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Marks duplicates with a small chain-link icon in their top-right corner, so they can be told apart from the real
 * item. Drawn over the items, under the right-click menu.
 */
class CopyMarkOverlay extends Overlay
{
	static final int ICON_SIZE = 10;
	private static final BufferedImage ICON = drawIcon();

	private final Client client;
	private final FreeformBankPlugin plugin;

	@Inject
	CopyMarkOverlay(Client client, FreeformBankPlugin plugin)
	{
		this.client = client;
		this.plugin = plugin;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		drawAfterInterface(InterfaceID.BANKMAIN);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (items == null || items.isHidden() || plugin.activeFreeformTab() <= 0)
		{
			return null;
		}

		Shape oldClip = g.getClip();
		g.setClip(items.getBounds());
		for (Widget copy : plugin.getCopyWidgets())
		{
			if (copy.isHidden())
			{
				continue;
			}
			Rectangle b = copy.getBounds();
			g.drawImage(ICON, b.x + b.width - ICON_SIZE, b.y, null);
		}
		g.setClip(oldClip);
		return null;
	}

	/**
	 * Two links of a chain, at an angle, light with a dark outline so they show on any item.
	 */
	static BufferedImage drawIcon()
	{
		BufferedImage img = new BufferedImage(ICON_SIZE, ICON_SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.rotate(-Math.PI / 4, ICON_SIZE / 2.0, ICON_SIZE / 2.0);
		Shape left = new RoundRectangle2D.Double(0.5, 3.5, 5.5, 3, 3, 3);
		Shape right = new RoundRectangle2D.Double(4, 3.5, 5.5, 3, 3, 3);
		g.setStroke(new BasicStroke(2.6f));
		g.setColor(new Color(0, 0, 0, 200));
		g.draw(left);
		g.draw(right);
		g.setStroke(new BasicStroke(1.2f));
		g.setColor(new Color(225, 225, 230));
		g.draw(left);
		g.draw(right);
		g.dispose();
		return img;
	}
}
