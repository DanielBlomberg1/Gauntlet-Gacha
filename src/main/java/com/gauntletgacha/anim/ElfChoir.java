package com.gauntletgacha.anim;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * The elven crystal singers standing around the bowl. They are drawn as flat-shaded vector
 * figures, lit by the bowl: dim shapes in the dark at first, brighter and more animated as the
 * crystal charges.
 * <p>
 * Drawing a figure takes around forty separate shapes, which is too slow to redo for four
 * figures every frame. So each singer's body is painted into an image that is reused until
 * the pose or lighting has visibly changed; only the arms, glows and sparkles are drawn live.
 * <p>
 * Each figure is described in its own coordinates: x runs towards the bowl, y runs from 0 at
 * the feet to -1 at the top of the head, both in multiples of the figure's height.
 */
final class ElfChoir
{
	private static final int EYE = 0x2A1E2A;
	private static final int LIPS = 0xC2586B;
	private static final int GOLD = 0xE8C56A;
	private static final int WHITE = 0xFFFFFF;

	private static final class Look
	{
		final boolean feminine;
		final int skin;
		final int hair;
		final int garment;
		/** Offsets this singer's swaying from the others'. */
		final double phase;

		Look(boolean feminine, int skin, int hair, int garment, double phase)
		{
			this.feminine = feminine;
			this.skin = skin;
			this.hair = hair;
			this.garment = garment;
			this.phase = phase;
		}
	}

	/** Front left, front right, back left, back right. */
	private static final Look[] LOOKS = {
		new Look(true, 0xF4D6C1, 0xF0E6CF, 0xE9EEF8, 0.0),
		new Look(false, 0xE6C2A3, 0x2A2342, 0x1F4E5C, 1.7),
		new Look(false, 0xEBCBB0, 0xA9C7E8, 0x3B3F6B, 3.1),
		new Look(true, 0xF2D0BA, 0xC0612F, 0x7A5BB5, 4.4),
	};

	// Shared by every figure in one draw call.
	private Graphics2D g;
	private Palette palette;
	private double t;
	private double light;
	private int lightRgb;
	private int accent;
	private double raise;
	private double energy;
	private double targetX;
	private double targetY;

	// Cached bodies, one per singer.
	private final BufferedImage[] sprite = new BufferedImage[LOOKS.length];
	private final long[] spriteKey = new long[LOOKS.length];
	private final double[] spriteOriginX = new double[LOOKS.length];
	private final double[] spriteOriginY = new double[LOOKS.length];
	/** How many bodies may still be repainted this frame; spreads the work over several frames. */
	private int repaintsLeft;

	// The figure currently being drawn.
	private double originX;
	private double originY;
	private double scale;
	private int facing;
	private double lean;
	private double brightness;
	/** How strongly surfaces take on the light's colour. */
	private double tint;

	/**
	 * @param groundY  the floor the singers stand on
	 * @param width    canvas width, used to decide whether the back pair fits
	 * @param light    0..1, how brightly the bowl lights them
	 * @param raise    0..1, how far their hands are lifted towards the crystal
	 * @param energy   0..1, how hard the crystal's wind pulls at hair and cloth
	 * @param recoil   0..1, how far they have been thrown back by the shatter
	 * @param lightRgb colour of the light; pass a colour that stays put for a while, since the
	 *                 cached bodies are repainted whenever it changes
	 * @param targetX  where they sing towards
	 */
	void draw(Graphics2D graphics, Palette palette, double cx, double groundY, double unit, double width, double t,
		double light, int lightRgb, int accent, double raise, double energy, double recoil, double alpha,
		double targetX, double targetY)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.01)
		{
			return;
		}
		this.g = graphics;
		this.palette = palette;
		this.t = t;
		this.light = Easing.clamp01(light);
		this.lightRgb = lightRgb;
		this.accent = accent;
		this.raise = Easing.clamp01(raise);
		this.energy = Easing.clamp01(energy);
		this.targetX = targetX;
		this.targetY = targetY;
		this.repaintsLeft = 1;

		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		double push = recoil * unit * 0.45;

		// The back pair only when there is room for them beside the front pair.
		double backX = Math.min(unit * 3.0, width / 2 - unit * 0.75);
		if (backX >= unit * 2.55)
		{
			figure(2, cx - backX - push, groundY - unit * 0.1, unit * 2.0, 1, 0.78, recoil);
			figure(3, cx + backX + push, groundY - unit * 0.1, unit * 2.0, -1, 0.78, recoil);
		}
		figure(0, cx - unit * 1.95 - push, groundY, unit * 2.25, 1, 1, recoil);
		figure(1, cx + unit * 1.95 + push, groundY, unit * 2.25, -1, 1, recoil);
		g.setComposite(old);
	}

	// ------------------------------------------------------------------------------------------

	private double px(double x, double y)
	{
		// Leaning shifts everything forward in proportion to its height off the floor.
		return originX + facing * (x - lean * y) * scale;
	}

	private double py(double y)
	{
		return originY + y * scale;
	}

	/** A path written in figure coordinates. */
	private final class Outline
	{
		final Path2D.Double path = new Path2D.Double();

		Outline move(double x, double y)
		{
			path.moveTo(px(x, y), py(y));
			return this;
		}

		Outline line(double x, double y)
		{
			path.lineTo(px(x, y), py(y));
			return this;
		}

		Outline quad(double cx, double cy, double x, double y)
		{
			path.quadTo(px(cx, cy), py(cy), px(x, y), py(y));
			return this;
		}

		Outline curve(double c1x, double c1y, double c2x, double c2y, double x, double y)
		{
			path.curveTo(px(c1x, c1y), py(c1y), px(c2x, c2y), py(c2y), px(x, y), py(y));
			return this;
		}

		Outline close()
		{
			path.closePath();
			return this;
		}

		void fill(int rgb)
		{
			g.setColor(palette.color(rgb, 1));
			g.fill(path);
		}

		void stroke(int rgb, double alpha, double width)
		{
			g.setStroke(new BasicStroke((float) Math.max(1, width * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(palette.color(rgb, alpha));
			g.draw(path);
		}
	}

	/** A surface colour as it looks under the bowl's light: darker in the gloom, tinted when lit. */
	private int tone(int base, double shade)
	{
		return Easing.lerpRgb(Easing.shade(base, Math.min(1.25, brightness * shade)), lightRgb, 0.16 * tint);
	}

	private void figure(int index, double x, double ground, double height, int facing, double dim, double recoil)
	{
		Look look = LOOKS[index];
		// Whole pixels, so the cached body and the live arms line up exactly.
		this.originX = Math.round(x);
		this.originY = Math.round(ground);
		this.scale = Math.round(height);
		this.facing = facing;

		double sway = Math.sin(t * 1.3 + look.phase);
		// Forwards into the song; thrown backwards when the crystal bursts.
		double leanNow = 0.035 + 0.03 * raise + 0.008 * sway - 0.16 * recoil;
		// How far loose hair and cloth are blown away from the bowl.
		double windNow = 0.05 * energy + 0.012 * sway + 0.1 * recoil;
		double bodyLight = light;
		// While being thrown back the figure changes every frame, so it is drawn directly.
		boolean cached = recoil <= 0;
		if (cached)
		{
			// Snap to steps too small to see, so the cached body can be reused between them.
			leanNow = Math.round(leanNow / 0.003) * 0.003;
			windNow = Math.round(windNow / 0.005) * 0.005;
			bodyLight = Math.round(light * 12) / 12.0;
		}
		this.lean = leanNow;
		this.tint = bodyLight;
		this.brightness = (0.36 + 0.64 * bodyLight) * dim;

		int skin = tone(look.skin, 1.0);
		int skinShade = tone(look.skin, 0.72);
		double tremble = energy * Math.toRadians(2.5) * Math.sin(t * 21 + look.phase);
		double shoulder = look.feminine ? 0.045 : 0.06;

		arm(-shoulder, -0.83,
			Math.toRadians(Easing.lerp(20, 92, raise)) + tremble,
			Math.toRadians(Easing.lerp(80, 128, raise)) + tremble,
			skinShade, look.feminine, false);

		if (cached)
		{
			long key = lightRgb;
			key = key * 31 + Math.round(bodyLight * 12);
			key = key * 131 + Math.round(leanNow / 0.003);
			key = key * 131 + Math.round(windNow / 0.005);
			key = key * 4099 + (long) scale;
			key = key * 3 + facing;
			if (sprite[index] == null || (spriteKey[index] != key && repaintsLeft > 0))
			{
				if (sprite[index] != null)
				{
					repaintsLeft--;
				}
				paintSprite(index, look, windNow);
				spriteKey[index] = key;
			}
			g.drawImage(sprite[index], (int) Math.round(originX - spriteOriginX[index]), (int) Math.round(originY - spriteOriginY[index]), null);
		}
		else
		{
			body(look, windNow);
		}

		// The gem in the circlet takes the bowl's colour.
		palette.drawGlow(g, lightRgb, px(0.05, -0.974), py(-0.974), 0.035 * scale, 0.7 * light);

		arm(shoulder, -0.825,
			Math.toRadians(Easing.lerp(15, 78, raise)) - tremble,
			Math.toRadians(Easing.lerp(75, 112, raise)) - tremble,
			skin, look.feminine, true);

		song(look);
	}

	/** Paints the current figure's body into its cached image. */
	private void paintSprite(int index, Look look, double wind)
	{
		// How far the body can reach behind and in front of its feet, in heights.
		double back = look.feminine ? 0.50 : 0.36;
		double front = 0.22;
		int pad = 3;
		int width = (int) Math.ceil((back + front) * scale) + pad * 2;
		int height = (int) Math.ceil(1.07 * scale) + pad * 2;
		BufferedImage image = sprite[index];
		if (image == null || image.getWidth() != width || image.getHeight() != height)
		{
			image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
			sprite[index] = image;
		}
		Graphics2D sg = image.createGraphics();
		sg.setComposite(AlphaComposite.Clear);
		sg.fillRect(0, 0, width, height);
		sg.setComposite(AlphaComposite.SrcOver);
		sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

		// Draw as if the figure stood inside the image, then put everything back.
		Graphics2D screen = g;
		double screenX = originX;
		double screenY = originY;
		spriteOriginX[index] = (facing == 1 ? back : front) * scale + pad;
		spriteOriginY[index] = 1.04 * scale + pad;
		g = sg;
		originX = spriteOriginX[index];
		originY = spriteOriginY[index];
		body(look, wind);
		g = screen;
		originX = screenX;
		originY = screenY;
		sg.dispose();
	}

	/** Everything but the arms: hair, clothes, head and face. */
	private void body(Look look, double wind)
	{
		int skin = tone(look.skin, 1.0);
		int skinShade = tone(look.skin, 0.72);
		int hair = tone(look.hair, 0.95);
		int hairShade = tone(look.hair, 0.68);
		int garmentBase = Easing.lerpRgb(look.garment, accent, 0.16);
		int garment = tone(garmentBase, 0.85);
		int garmentLit = tone(garmentBase, 0.98);
		int garmentShade = tone(garmentBase, 0.55);

		// --- the long fall of hair behind the body
		new Outline()
			.move(-0.02, -0.99)
			.curve(-0.075, -0.985, -0.085, -0.93, -0.075, -0.87)
			.curve(-0.07, -0.80, -0.115 - wind, -0.70, -0.125 - 1.6 * wind, -0.50)
			.curve(-0.10 - 1.2 * wind, -0.58, -0.055 - 0.5 * wind, -0.70, -0.03, -0.80)
			.line(-0.01, -0.90)
			.close()
			.fill(hairShade);


		// --- neck
		new Outline().move(-0.016, -0.85).line(0.016, -0.85).line(0.022, -0.888).line(-0.012, -0.892).close().fill(skinShade);

		if (look.feminine)
		{
			// Bare shoulders above the neckline.
			new Outline()
				.move(-0.066, -0.80)
				.curve(-0.072, -0.82, -0.07, -0.835, -0.055, -0.84)
				.line(-0.016, -0.852)
				.line(0.016, -0.852)
				.line(0.05, -0.838)
				.curve(0.075, -0.83, 0.092, -0.81, 0.088, -0.785)
				.quad(0.01, -0.765, -0.066, -0.80)
				.close()
				.fill(skin);

			// A fitted gown flaring to the floor, with a train that streams out behind.
			new Outline()
				.move(0.088, -0.785)
				.curve(0.092, -0.765, 0.085, -0.745, 0.078, -0.735)
				.curve(0.058, -0.70, 0.042, -0.685, 0.040, -0.655)
				.curve(0.042, -0.62, 0.074, -0.60, 0.076, -0.555)
				.curve(0.082, -0.38, 0.070, -0.18, 0.115, 0.0)
				.quad(-0.05, 0.018, -0.30 - 2 * wind, 0.0)
				.curve(-0.20 - wind, -0.14, -0.115, -0.40, -0.09, -0.555)
				.curve(-0.086, -0.61, -0.042, -0.63, -0.036, -0.66)
				.curve(-0.036, -0.71, -0.06, -0.76, -0.066, -0.80)
				.quad(0.01, -0.765, 0.088, -0.785)
				.close()
				.fill(garment);
			// The side of the gown away from the light.
			new Outline()
				.move(-0.036, -0.66)
				.curve(-0.042, -0.63, -0.086, -0.61, -0.09, -0.555)
				.curve(-0.115, -0.40, -0.20 - wind, -0.14, -0.30 - 2 * wind, 0.0)
				.quad(-0.16, -0.01, -0.07, 0.006)
				.curve(-0.06, -0.25, -0.03, -0.45, -0.036, -0.66)
				.close()
				.fill(garmentShade);
			// The lit front panel.
			new Outline()
				.move(0.076, -0.555)
				.curve(0.082, -0.38, 0.070, -0.18, 0.115, 0.0)
				.line(0.055, 0.006)
				.curve(0.03, -0.2, 0.045, -0.4, 0.04, -0.56)
				.close()
				.fill(garmentLit);
			// A glowing sash at the waist and trim along the hem.
			new Outline().move(0.041, -0.655).quad(0.0, -0.645, -0.036, -0.66).stroke(lightRgb, 0.45 + 0.5 * tint, 0.012);
			new Outline().move(0.115, 0.0).quad(-0.05, 0.018, -0.30 - 2 * wind, 0.0).stroke(lightRgb, 0.3 + 0.5 * tint, 0.008);
		}
		else
		{
			// A bare, lean torso.
			new Outline()
				.move(0.07, -0.838)
				.curve(0.095, -0.82, 0.092, -0.78, 0.082, -0.75)
				.curve(0.07, -0.71, 0.052, -0.68, 0.05, -0.64)
				.line(-0.046, -0.64)
				.curve(-0.05, -0.70, -0.085, -0.76, -0.085, -0.80)
				.curve(-0.088, -0.825, -0.08, -0.84, -0.065, -0.842)
				.line(-0.018, -0.852)
				.line(0.018, -0.852)
				.close()
				.fill(skin);
			// The side of the torso away from the light, then the lines of chest and stomach.
			new Outline()
				.move(-0.065, -0.842)
				.curve(-0.08, -0.84, -0.088, -0.825, -0.085, -0.80)
				.curve(-0.085, -0.76, -0.05, -0.70, -0.046, -0.64)
				.line(-0.012, -0.64)
				.curve(-0.02, -0.72, -0.04, -0.79, -0.03, -0.846)
				.close()
				.fill(skinShade);
			new Outline().move(0.086, -0.768).quad(0.05, -0.748, 0.018, -0.772).stroke(skinShade, 0.9, 0.006);
			new Outline().move(0.04, -0.745).line(0.034, -0.66).stroke(skinShade, 0.7, 0.005);
			new Outline().move(0.062, -0.715).line(0.02, -0.712).stroke(skinShade, 0.55, 0.004);
			new Outline().move(0.056, -0.685).line(0.018, -0.682).stroke(skinShade, 0.55, 0.004);

			// A long robe from the waist.
			new Outline()
				.move(0.052, -0.645)
				.curve(0.058, -0.60, 0.072, -0.57, 0.072, -0.53)
				.curve(0.078, -0.36, 0.07, -0.18, 0.10, 0.0)
				.quad(-0.03, 0.015, -0.20 - 1.5 * wind, 0.0)
				.curve(-0.15 - wind, -0.14, -0.09, -0.38, -0.075, -0.53)
				.curve(-0.072, -0.58, -0.05, -0.61, -0.048, -0.645)
				.close()
				.fill(garment);
			new Outline()
				.move(-0.048, -0.645)
				.curve(-0.05, -0.61, -0.072, -0.58, -0.075, -0.53)
				.curve(-0.09, -0.38, -0.15 - wind, -0.14, -0.20 - 1.5 * wind, 0.0)
				.quad(-0.11, -0.008, -0.05, 0.005)
				.curve(-0.04, -0.25, -0.02, -0.45, -0.02, -0.645)
				.close()
				.fill(garmentShade);
			new Outline()
				.move(0.072, -0.53)
				.curve(0.078, -0.36, 0.07, -0.18, 0.10, 0.0)
				.line(0.05, 0.005)
				.curve(0.03, -0.2, 0.04, -0.4, 0.036, -0.54)
				.close()
				.fill(garmentLit);
			// A sash that glows with the bowl.
			new Outline().move(0.056, -0.66).line(-0.05, -0.66).line(-0.052, -0.615).line(0.062, -0.615).close()
				.fill(Easing.lerpRgb(tone(GOLD, 0.8), lightRgb, 0.5 * tint));
			new Outline().move(0.10, 0.0).quad(-0.03, 0.015, -0.20 - 1.5 * wind, 0.0).stroke(lightRgb, 0.3 + 0.5 * tint, 0.008);
		}

		// --- head
		g.setColor(palette.color(skin, 1));
		g.fill(oval(0.012, -0.94, 0.043, 0.06));
		new Outline().move(0.052, -0.943).line(0.066, -0.926).line(0.05, -0.918).close().fill(skin);
		// Eyes closed in song, a brow, and lips.
		new Outline().move(0.024, -0.946).quad(0.033, -0.940, 0.042, -0.946).stroke(EYE, 0.9, 0.006);
		new Outline().move(0.022, -0.960).line(0.044, -0.962).stroke(hairShade, 0.8, 0.004);
		g.setColor(palette.color(look.feminine ? tone(LIPS, 1.1) : skinShade, 1));
		g.fill(oval(0.045, -0.906, 0.009, 0.006));

		// --- hair over the crown and down to the nape
		new Outline()
			.move(0.052, -0.972)
			.curve(0.03, -1.012, -0.035, -1.018, -0.062, -0.975)
			.curve(-0.085, -0.94, -0.08, -0.89, -0.06, -0.862)
			.line(-0.03, -0.875)
			.curve(-0.02, -0.905, -0.012, -0.935, 0.0, -0.955)
			.curve(0.015, -0.972, 0.035, -0.975, 0.052, -0.972)
			.close()
			.fill(hair);
		new Outline().move(0.02, -0.998).curve(-0.03, -1.0, -0.06, -0.96, -0.06, -0.90).stroke(WHITE, 0.22 * brightness, 0.008);

		// --- a long pointed ear, swept back
		new Outline().move(-0.002, -0.957).line(-0.072, -0.996).line(-0.012, -0.928).close().fill(skin);
		new Outline().move(-0.012, -0.945).line(-0.05, -0.975).stroke(skinShade, 0.8, 0.004);

		// --- a circlet with a gem that takes the bowl's colour
		new Outline().move(0.053, -0.972).quad(0.0, -0.997, -0.062, -0.962).stroke(tone(GOLD, 1.1), 1, 0.006);
		double gemX = px(0.05, -0.974);
		double gemY = py(-0.974);
		double gem = 0.011 * scale;
		g.setColor(palette.color(Easing.lerpRgb(lightRgb, WHITE, 0.4), 1));
		g.fill(diamond(gemX, gemY, gem * 0.7, gem * 1.3));

		// Light catching the edge that faces the bowl.
		if (look.feminine)
		{
			new Outline().move(0.076, -0.555).curve(0.082, -0.38, 0.070, -0.18, 0.115, 0.0).stroke(lightRgb, 0.55 * tint, 0.006);
		}
		else
		{
			new Outline().move(0.072, -0.53).curve(0.078, -0.36, 0.07, -0.18, 0.10, 0.0).stroke(lightRgb, 0.55 * tint, 0.006);
		}

	}

	/**
	 * One arm as two joints. Angles are measured from hanging straight down, opening towards
	 * the bowl: 90 degrees is level, more than that is raised.
	 */
	private void arm(double shoulderX, double shoulderY, double upperAngle, double foreAngle, int rgb, boolean feminine, boolean near)
	{
		double upper = 0.145;
		double fore = 0.14;
		double elbowX = shoulderX + Math.sin(upperAngle) * upper;
		double elbowY = shoulderY + Math.cos(upperAngle) * upper;
		double handX = elbowX + Math.sin(foreAngle) * fore;
		double handY = elbowY + Math.cos(foreAngle) * fore;
		double thickness = feminine ? 0.026 : 0.032;

		double alongX = Math.sin(foreAngle);
		double alongY = Math.cos(foreAngle);
		double palmX = handX + alongX * 0.022;
		double palmY = handY + alongY * 0.022;
		new Outline().move(shoulderX, shoulderY).line(elbowX, elbowY).line(palmX, palmY).stroke(rgb, 1, thickness * 0.9);
		// Fingers spread towards the crystal.
		Outline fingers = new Outline();
		for (int finger = -1; finger <= 1; finger++)
		{
			double spread = foreAngle + finger * 0.32;
			fingers.move(palmX, palmY).line(palmX + Math.sin(spread) * 0.026, palmY + Math.cos(spread) * 0.026);
		}
		fingers.stroke(rgb, 1, thickness * 0.3);

		// A gold bracelet at the wrist; the men also wear a band on the upper arm.
		int gold = Easing.lerpRgb(tone(GOLD, near ? 1.2 : 0.85), lightRgb, 0.25 * tint);
		Outline bands = new Outline()
			.move(Easing.lerp(elbowX, handX, 0.84), Easing.lerp(elbowY, handY, 0.84))
			.line(Easing.lerp(elbowX, handX, 0.93), Easing.lerp(elbowY, handY, 0.93));
		if (!feminine)
		{
			bands.move(Easing.lerp(shoulderX, elbowX, 0.42), Easing.lerp(shoulderY, elbowY, 0.42))
				.line(Easing.lerp(shoulderX, elbowX, 0.52), Easing.lerp(shoulderY, elbowY, 0.52));
		}
		g.setStroke(new BasicStroke((float) Math.max(2, (thickness * 0.9 + 0.006) * scale), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
		g.setColor(palette.color(gold, 1));
		g.draw(bands.path);

		// Power gathering at the open hand.
		if (near)
		{
			double hx = px(handX + alongX * 0.05, handY);
			double hy = py(handY + alongY * 0.05);
			palette.drawGlow(g, lightRgb, hx, hy, 0.075 * scale, 0.75 * light * raise);
			palette.drawGlow(g, WHITE, hx, hy, 0.03 * scale, 0.6 * light * raise);
		}
	}

	/** Sparkles drifting from the singer's lips in an arc towards what they are singing to. */
	private void song(Look look)
	{
		if (light < 0.2)
		{
			return;
		}
		double mouthX = px(0.06, -0.906);
		double mouthY = py(-0.906);
		int notes = 3;
		for (int k = 0; k < notes; k++)
		{
			double age = t * 0.55 + look.phase + k / (double) notes;
			double p = age - Math.floor(age);
			double arc = Math.sin(Math.PI * p);
			double x = Easing.lerp(mouthX, targetX, p);
			double y = Easing.lerp(mouthY, targetY, p) - arc * scale * 0.09;
			palette.drawGlint(g, x, y, scale * 0.035 * arc, k % 2 == 0 ? WHITE : lightRgb, 0.85 * arc * light);
		}
	}

	private Ellipse2D.Double oval(double x, double y, double rx, double ry)
	{
		double sx = px(x, y);
		double sy = py(y);
		return new Ellipse2D.Double(sx - rx * scale, sy - ry * scale, rx * 2 * scale, ry * 2 * scale);
	}

	private static Path2D.Double diamond(double x, double y, double halfWidth, double halfHeight)
	{
		Path2D.Double path = new Path2D.Double();
		path.moveTo(x, y - halfHeight);
		path.lineTo(x + halfWidth, y);
		path.lineTo(x, y + halfHeight);
		path.lineTo(x - halfWidth, y);
		path.closePath();
		return path;
	}
}
