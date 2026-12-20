package com.gauntletgacha.anim;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Caches the translucent colours and soft glow images the renderer draws with, so that a frame
 * does not create them over and over. One instance belongs to one renderer.
 */
final class Palette
{
	private static final int ALPHA_STEPS = 32;
	private static final int BASE_GLOW_SIZE = 128;
	/** At most this many glow images are kept; the least recently used go first. */
	private static final int MAX_SIZED_GLOWS = 48;

	private final Map<Integer, Color[]> ramps = new HashMap<>();
	private final Map<Integer, BufferedImage> baseGlows = new HashMap<>();
	private final Map<Long, BufferedImage> largeGlows = new LinkedHashMap<Long, BufferedImage>(16, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<Long, BufferedImage> eldest)
		{
			return size() > MAX_SIZED_GLOWS;
		}
	};

	/** A colour with the given opacity (0..1), snapped to one of a small number of cached steps. */
	Color color(int rgb, double alpha)
	{
		Color[] ramp = ramps.get(rgb);
		if (ramp == null)
		{
			ramp = new Color[ALPHA_STEPS + 1];
			for (int i = 0; i <= ALPHA_STEPS; i++)
			{
				ramp[i] = new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, Math.round(255f * i / ALPHA_STEPS));
			}
			// Colours that are blended every frame would otherwise fill this map without bound.
			if (ramps.size() > 256)
			{
				ramps.clear();
			}
			ramps.put(rgb, ramp);
		}
		int step = (int) Math.round(Easing.clamp01(alpha) * ALPHA_STEPS);
		return ramp[step];
	}

	/**
	 * Draws a soft round glow centred on (cx, cy).
	 * <p>
	 * Stretching an image is several times slower than copying it, so the glow is drawn from a
	 * cached image of the right size. That only pays off when the same size and colour come
	 * back frame after frame: keep the radius and colour steady and animate the opacity. For a
	 * glow whose size changes all the time, use {@link #drawGlowScaled}.
	 */
	void drawGlow(Graphics2D g, int rgb, double cx, double cy, double radius, double alpha)
	{
		drawGlowEllipse(g, rgb, cx, cy, radius, radius, alpha);
	}

	/** As {@link #drawGlow}, stretched into an ellipse. */
	void drawGlowEllipse(Graphics2D g, int rgb, double cx, double cy, double rx, double ry, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.01 || rx < 1 || ry < 1)
		{
			return;
		}
		int width = snap(rx * 2);
		int height = snap(ry * 2);
		long key = ((long) rgb << 32) | ((long) width << 16) | height;
		BufferedImage image = largeGlows.get(key);
		if (image == null)
		{
			image = createGlow(rgb, width, height);
			largeGlows.put(key, image);
		}
		java.awt.Composite old = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		g.drawImage(image, (int) Math.round(cx - width / 2.0), (int) Math.round(cy - height / 2.0), null);
		g.setComposite(old);
	}

	/** Rounds a size to a coarse step so that nearly equal sizes share one cached image. */
	private static int snap(double size)
	{
		int step = size < 96 ? 4 : (size < 320 ? 8 : 32);
		return Math.max(step, (int) Math.round(size / step) * step);
	}

	/** Draws a round glow by stretching a small image; for glows that keep changing size. */
	void drawGlowScaled(Graphics2D g, int rgb, double cx, double cy, double radius, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.01 || radius < 1)
		{
			return;
		}
		int diameter = (int) Math.round(radius * 2);
		java.awt.Composite old = g.getComposite();
		Object oldHint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(baseGlow(rgb), (int) Math.round(cx - radius), (int) Math.round(cy - radius), diameter, diameter, null);
		if (oldHint != null)
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
		}
		g.setComposite(old);
	}

	private final int[] glintX = new int[4];
	private final int[] glintY = new int[4];

	/** Draws a four-pointed lens-flare sparkle, wider than it is tall. */
	void drawGlint(Graphics2D g, double x, double y, double length, int rgb, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.02 || length < 1)
		{
			return;
		}
		int cx = (int) Math.round(x);
		int cy = (int) Math.round(y);
		int thick = (int) Math.max(1, Math.round(length * 0.06));
		int across = (int) Math.round(length);
		int up = (int) Math.round(length * 0.7);
		g.setColor(color(rgb, alpha));
		fillDiamond(g, cx, cy, across, thick);
		fillDiamond(g, cx, cy, thick, up);
	}

	private void fillDiamond(Graphics2D g, int cx, int cy, int halfWidth, int halfHeight)
	{
		glintX[0] = cx - halfWidth;
		glintY[0] = cy;
		glintX[1] = cx;
		glintY[1] = cy - halfHeight;
		glintX[2] = cx + halfWidth;
		glintY[2] = cy;
		glintX[3] = cx;
		glintY[3] = cy + halfHeight;
		g.fillPolygon(glintX, glintY, 4);
	}


	private BufferedImage pillar;
	private long pillarKey;

	/**
	 * Draws a vertical beam of light, brightest and whitest along its centre line, covering the
	 * full height. The image is cached, so keep the width steady and animate the opacity.
	 */
	void drawPillar(Graphics2D g, int rgb, double cx, double width, int height, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		int w = Math.max(16, (int) Math.round(width / 16) * 16);
		if (alpha < 0.01 || height <= 0)
		{
			return;
		}
		preparePillar(rgb, width, height);
		java.awt.Composite old = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		g.drawImage(pillar, (int) Math.round(cx - w / 2.0), 0, null);
		g.setComposite(old);
	}

	/** Builds the pillar image ahead of time so that its first use does not cause a hitch. */
	void preparePillar(int rgb, double width, int height)
	{
		int w = Math.max(16, (int) Math.round(width / 16) * 16);
		long key = ((long) rgb << 40) | ((long) w << 20) | height;
		if (height > 0 && (pillar == null || pillarKey != key))
		{
			pillar = createPillar(rgb, w, height);
			pillarKey = key;
		}
	}

	static BufferedImage createPillar(int rgb, int width, int height)
	{
		int[] row = new int[width];
		for (int x = 0; x < width; x++)
		{
			double u = 1 - Math.abs(x + 0.5 - width / 2.0) / (width / 2.0);
			double a = u * u * 0.6;
			int colour = Easing.lerpRgb(rgb, 0xFFFFFF, u * u * u);
			int alpha = (int) Math.round(a * 255);
			row[x] = (alpha << 24)
				| ((int) Math.round(((colour >> 16) & 0xFF) * a) << 16)
				| ((int) Math.round(((colour >> 8) & 0xFF) * a) << 8)
				| (int) Math.round((colour & 0xFF) * a);
		}
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
		for (int y = 0; y < height; y++)
		{
			image.getRaster().setDataElements(0, y, width, 1, row);
		}
		return image;
	}

	/** Builds a glow image ahead of time so that its first use does not cause a hitch. */
	void prepareGlow(int rgb, double radius)
	{
		int size = snap(radius * 2);
		long key = ((long) rgb << 32) | ((long) size << 16) | size;
		if (!largeGlows.containsKey(key))
		{
			largeGlows.put(key, createGlow(rgb, size, size));
		}
	}

	private BufferedImage baseGlow(int rgb)
	{
		BufferedImage image = baseGlows.get(rgb);
		if (image == null)
		{
			if (baseGlows.size() > 64)
			{
				baseGlows.clear();
			}
			image = createGlow(rgb, BASE_GLOW_SIZE, BASE_GLOW_SIZE);
			baseGlows.put(rgb, image);
		}
		return image;
	}

	/** A radial falloff from opaque colour in the middle to nothing at the edge. */
	static BufferedImage createGlow(int rgb, int width, int height)
	{
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
		int[] pixels = new int[width * height];
		double halfW = width / 2.0;
		double halfH = height / 2.0;
		int r = (rgb >> 16) & 0xFF;
		int gr = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		for (int y = 0; y < height; y++)
		{
			double dy = (y + 0.5 - halfH) / halfH;
			for (int x = 0; x < width; x++)
			{
				double dx = (x + 0.5 - halfW) / halfW;
				double d = Math.sqrt(dx * dx + dy * dy);
				if (d >= 1)
				{
					continue;
				}
				double u = 1 - d;
				double a = u * u * (0.35 + 0.65 * u);
				int alpha = (int) Math.round(a * 255);
				// Premultiplied: colour channels are already scaled by alpha.
				pixels[y * width + x] = (alpha << 24)
					| ((int) Math.round(r * a) << 16)
					| ((int) Math.round(gr * a) << 8)
					| (int) Math.round(b * a);
			}
		}
		// Written straight to the raster: setRGB would treat the values as non-premultiplied.
		image.getRaster().setDataElements(0, 0, width, height, pixels);
		return image;
	}
}
