package com.freeformbank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.Test;

public class BoxImagesTest
{
	@Test
	public void readsAStillImageAndClosesCleanly() throws IOException
	{
		BufferedImage png = new BufferedImage(5, 4, BufferedImage.TYPE_INT_RGB);
		png.setRGB(1, 1, Color.RED.getRGB());
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(png, "png", bytes);

		// As BoxImages uses it: inside try-with-resources on the file's own stream
		BufferedImage img;
		try (InputStream in = new ByteArrayInputStream(bytes.toByteArray()))
		{
			img = BoxImages.readStill(in);
		}
		assertNotNull(img);
		assertEquals(5, img.getWidth());
		assertEquals(Color.RED.getRGB(), img.getRGB(1, 1));
	}
}
