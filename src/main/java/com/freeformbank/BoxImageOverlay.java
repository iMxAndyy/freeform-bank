package com.freeformbank;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import lombok.Value;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws group boxes' background images and borders behind the bank's items: after the bank's frame is drawn, before
 * its items, so neither ever covers an item or its quantity.
 * Each image is fitted to the box's bounding rectangle the way the "Box image fit" setting says, and clipped to the
 * box's shape, so it doesn't show in gaps in an L-shaped box, say.
 */
class BoxImageOverlay extends Overlay
{
	private final Client client;
	private final FreeformBankPlugin plugin;
	private final FreeformBankConfig config;
	private final GroupBoxStore store;
	private final BoxImages images;
	private static final int MAX_CACHED_BORDERS = 64;
	private static final Color LABEL = new Color(0xFF981F);
	private static final Color DIVIDER_DARK = new Color(30, 27, 22);
	private static final Color DIVIDER_LIGHT = new Color(96, 88, 76);
	private final Map<String, CachedBorder> borders = new HashMap<>();

	@Inject
	BoxImageOverlay(Client client, FreeformBankPlugin plugin, FreeformBankConfig config, GroupBoxStore store, BoxImages images)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.store = store;
		this.images = images;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		drawAfterLayer(InterfaceID.Bankmain.FRAME);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Widget items = client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (items == null || items.isHidden())
		{
			return null;
		}
		List<BankGrid> grids = plugin.grids(items);
		if (grids.isEmpty())
		{
			return null;
		}

		Rectangle area = items.getBounds();
		Shape oldClip = g.getClip();
		for (BankGrid grid : grids)
		{
			drawTabBackground(g, grid, area);
		}
		for (BankGrid grid : grids)
		{
			drawImages(g, grid, area);
			drawBorders(g, grid, items, area);
		}
		drawDividers(g, grids, area);
		g.setClip(oldClip);
		return null;
	}

	/**
	 * The image behind the whole tab, under its boxes: fitted to the tab's squares (8 across, as many rows down as the
	 * layout uses), so it scrolls with them.
	 */
	private void drawTabBackground(Graphics2D g, BankGrid grid, Rectangle area)
	{
		String name = plugin.tabBackground(grid.getTab());
		if (name == null)
		{
			return;
		}
		int rows = grid.getSection().getRows() > 0 ? grid.getSection().getRows() : plugin.tabRows(grid.getTab());
		Rectangle bounds = grid.boxBounds(0, 0, rows - 1, LayoutSync.ROW - 1);
		if (!bounds.intersects(area))
		{
			return;
		}
		BufferedImage img = images.get(name);
		if (img == null)
		{
			return;
		}
		Composite oldComposite = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, config.boxImageOpacity() / 100f));
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		Rectangle at = config.boxImageFit().place(img.getWidth(), img.getHeight(), bounds);
		g.setClip(area);
		g.clip(bounds);
		g.drawImage(img, at.x, at.y, at.width, at.height, null);
		g.setComposite(oldComposite);
	}

	private void drawImages(Graphics2D g, BankGrid grid, Rectangle area)
	{
		int tab = grid.getTab();
		Composite oldComposite = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, config.boxImageOpacity() / 100f));
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

		for (GroupBox box : store.get(tab))
		{
			String name = box.getImage();
			if (name == null || name.isEmpty() || box.getParts().isEmpty())
			{
				continue;
			}

			Area outline = grid.outline(box);
			Rectangle bounds = outline.getBounds();
			if (!bounds.intersects(area))
			{
				continue;
			}

			BufferedImage img = images.get(name);
			if (img == null)
			{
				continue;
			}

			Rectangle at = config.boxImageFit().place(img.getWidth(), img.getHeight(), bounds);
			g.setClip(area);
			g.clip(outline);
			g.drawImage(img, at.x, at.y, at.width, at.height, null);
		}
		g.setComposite(oldComposite);
	}

	/**
	 * Each box's border is drawn into an image once (see {@link BoxBorder}) and reused until the box changes.
	 */
	private void drawBorders(Graphics2D g, BankGrid grid, Widget items, Rectangle area)
	{
		int tab = grid.getTab();
		int originY = grid.getSection().getOriginY();
		// Work out borders with the grid at 0,0 and unscrolled, then place them for the section and current scroll
		BankGrid local = new BankGrid(tab, new Rectangle(0, 0, area.width, area.height), 0);
		g.setClip(area);
		for (GroupBox box : store.get(tab))
		{
			if (box.getParts().isEmpty())
			{
				continue;
			}

			BorderStyle style = box.borderStyle(config.defaultBorderStyle());
			String key = box.getParts() + "|" + box.getColor() + "|" + style;
			CachedBorder border = borders.get(key);
			if (border == null)
			{
				if (borders.size() > MAX_CACHED_BORDERS)
				{
					borders.clear();
				}
				Area outline = local.outline(box);
				border = new CachedBorder(BoxBorder.render(outline, new Color(box.getColor(), true), style), outline.getBounds());
				borders.put(key, border);
			}

			int x = area.x + border.bounds.x;
			int y = area.y + border.bounds.y + originY - items.getScrollY();
			if (y + border.bounds.height >= area.y && y <= area.y + area.height)
			{
				g.drawImage(border.image, x, y, null);
			}
		}
	}

	/**
	 * In the combined all-items view, a divider in the gap above each tab's section, labelled with the tab, like the
	 * game's own lines between tabs.
	 */
	private void drawDividers(Graphics2D g, List<BankGrid> grids, Rectangle area)
	{
		g.setClip(area);
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = g.getFontMetrics();
		for (BankGrid grid : grids)
		{
			int originY = grid.getSection().getOriginY();
			if (originY <= 0)
			{
				continue;
			}

			// Middle of the gap between the last row above (and its padding) and this section's first row
			int y = area.y + originY - grid.getScrollY() - Section.GAP / 2 - 2;
			if (y < area.y - Section.GAP || y > area.y + area.height + Section.GAP)
			{
				continue;
			}

			String label = FreeformBankPlugin.tabName(grid.getTab());
			int left = area.x + BankGrid.START_X;
			int right = area.x + area.width - 4;
			int textW = fm.stringWidth(label);
			int baseline = y + fm.getAscent() / 2;
			g.setColor(Color.BLACK);
			g.drawString(label, left + 1, baseline + 1);
			g.setColor(LABEL);
			g.drawString(label, left, baseline);

			int lineX = left + textW + 4;
			g.setColor(DIVIDER_DARK);
			g.drawLine(lineX, y, right, y);
			g.setColor(DIVIDER_LIGHT);
			g.drawLine(lineX, y + 1, right, y + 1);
		}
	}

	@Value
	private static class CachedBorder
	{
		BufferedImage image;
		Rectangle bounds;
	}
}
