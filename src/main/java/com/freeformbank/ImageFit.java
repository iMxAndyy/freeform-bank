package com.freeformbank;

import java.awt.Rectangle;
import lombok.RequiredArgsConstructor;

/**
 * How a group box's background image is fitted to the box. Public because RuneLite reads it for the settings panel.
 */
@RequiredArgsConstructor
public enum ImageFit
{
	/** Fill the whole box, keeping the image's proportions and cropping whatever overflows */
	FILL("Fill (crop edges)"),
	/** Stretch the image to exactly the box's size */
	STRETCH("Stretch"),
	/** Show the whole image, keeping its proportions; the box shows through above/below or at the sides */
	FIT("Whole image");

	private final String name;

	@Override
	public String toString()
	{
		return name;
	}

	/**
	 * @return where to draw an image of the given size to fit it to the box this way
	 */
	Rectangle place(int imageWidth, int imageHeight, Rectangle box)
	{
		if (this == STRETCH)
		{
			return new Rectangle(box);
		}

		double sx = (double) box.width / imageWidth;
		double sy = (double) box.height / imageHeight;
		double scale = this == FILL ? Math.max(sx, sy) : Math.min(sx, sy);
		int w = (int) Math.round(imageWidth * scale);
		int h = (int) Math.round(imageHeight * scale);
		return new Rectangle(box.x + (box.width - w) / 2, box.y + (box.height - h) / 2, w, h);
	}
}
