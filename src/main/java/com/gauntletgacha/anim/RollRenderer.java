package com.gauntletgacha.anim;

import com.gauntletgacha.model.Roll;
import com.gauntletgacha.model.RollItem;
import com.gauntletgacha.model.Tier;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Draws the whole loot reveal for one {@link Roll}. It only needs a Graphics2D, a canvas size
 * and the time since the roll started, so it runs the same inside RuneLite and in the
 * standalone preview window.
 * <p>
 * Not thread safe: call {@link #render} and {@link #skipToSummary} from one thread.
 */
public final class RollRenderer
{
	private static final int WHITE = 0xFFFFFF;
	private static final int BLACK = 0x000000;
	private static final int BACKDROP = 0x05060A;
	private static final int CARD = 0x14161F;
	private static final int GOLD_TEXT = 0xFFD966;
	private static final int MUTED_TEXT = 0xA9B2C2;
	private static final int ACCENT_REGULAR = 0x4FE3E0;
	private static final int ACCENT_CORRUPTED = 0xFF4438;

	private static final int CRACKS = 7;
	private static final int CRACK_POINTS = 6;
	private static final int LEAKS = 10;
	private static final int ORBITERS = 8;
	private static final int RAYS = 12;
	private static final double RAY_HALF_ANGLE = 0.07;
	private static final double[] RAY_ALPHA = {0, 0, 0.07, 0.11, 0.16};
	/** Radius of the glow behind the crystal and behind revealed items, in units. */
	private static final double CRYSTAL_GLOW = 1.05;
	private static final double REVEAL_GLOW = 1.2;
	private static final double PILLAR_WIDTH = 1.3;
	/** The singing bowl's proportions, in units: rim half-width, rim half-height, depth, foot width. */
	private static final double BOWL_RX = 0.8;
	private static final double BOWL_RY = 0.2;
	private static final double BOWL_HEIGHT = 0.5;
	private static final double BOWL_BASE = 0.36;
	/** Where on the rim the bowl is struck, as an angle around it (front right). */
	private static final double STRIKE_ANGLE = 0.5;
	private static final int SPEED_LINES = 40;
	private static final int TWINKLES = 10;

	private final Roll roll;
	private final RenderOptions options;
	private final CueListener listener;
	private final Timeline timeline;
	private final List<RollItem> reveals;
	private final int accent;

	private final Palette palette = new Palette();
	private final ParticleSystem particles = new ParticleSystem(900);
	private final ElfChoir choir = new ElfChoir();
	private final List<Ring> rings = new ArrayList<>();
	private final Map<Integer, Font> fonts = new HashMap<>();
	/** Finished card artwork (everything but the icon), keyed by item index and card width. */
	private final Map<Long, BufferedImage> cards = new HashMap<>();
	private final NumberFormat numberFormat = NumberFormat.getIntegerInstance(Locale.US);
	private final Random random;

	/** Crack paths inside the crystal, in a -1..1 box around its centre. */
	private final double[][] crackX = new double[CRACKS][CRACK_POINTS];
	private final double[][] crackY = new double[CRACKS][CRACK_POINTS];
	private final double[] leakAngle = new double[LEAKS];
	private final double[] speedAngle = new double[SPEED_LINES];
	private final double[] speedLength = new double[SPEED_LINES];
	private final double[] twinkleAngle = new double[TWINKLES];
	private final double[] twinkleRadius = new double[TWINKLES];
	private final double[] twinklePhase = new double[TWINKLES];
	/** White cut-outs of the reveal items, shown for an instant before their colours. */
	private final BufferedImage[] revealMask;
	private final int bowlRgb;

	// Animation state carried between frames.
	private double lastT = Double.NEGATIVE_INFINITY;
	private double orbitPhase;
	private double shake;
	private double flashStart = -100;
	private double flashPeak;
	private int flashRgb = WHITE;
	private double sparkCarry;
	private double emberCarry;
	private double moteCarry;
	private double dustCarry;
	private double sigilPhase;
	private double beamStart = -100;
	private int beamRgb = WHITE;
	private boolean prepared;

	// Layout for the current frame.
	private int w;
	private int h;
	private double unit;
	private double cx;
	private double cy;
	private double barHeight;

	// Charge phase values for the current frame.
	private int stage;
	private int stageRgb;
	private int prevStageRgb;
	private double stageBlend;
	private double charge;
	private double damp;
	private double sincePulse;
	private double swell;

	/** An expanding shockwave circle, or a ripple across the floor when flattened. */
	private static final class Ring
	{
		final double start;
		final int rgb;
		final double x;
		final double y;
		final double fromRadius;
		final double toRadius;
		final double duration;
		final double width;
		/** Height as a fraction of width; 1 is a circle facing the viewer. */
		final double squash;

		Ring(double start, int rgb, double x, double y, double fromRadius, double toRadius, double duration, double width, double squash)
		{
			this.start = start;
			this.rgb = rgb;
			this.x = x;
			this.y = y;
			this.fromRadius = fromRadius;
			this.toRadius = toRadius;
			this.duration = duration;
			this.width = width;
			this.squash = squash;
		}

		boolean onFloor()
		{
			return squash < 1;
		}
	}

	public RollRenderer(Roll roll, RenderOptions options, CueListener listener)
	{
		this.roll = roll;
		this.options = options;
		this.listener = listener == null ? CueListener.NONE : listener;
		this.reveals = roll.getRevealItems();
		List<Tier> revealTiers = new ArrayList<>();
		for (RollItem item : reveals)
		{
			revealTiers.add(item.getTier());
		}
		this.timeline = new Timeline(roll.getTier(), revealTiers);
		this.accent = roll.isCorrupted() ? ACCENT_CORRUPTED : ACCENT_REGULAR;
		this.random = new Random(roll.getSeed());
		this.revealMask = new BufferedImage[reveals.size()];
		// Frosted crystal, tinted by the dungeon.
		this.bowlRgb = Easing.lerpRgb(accent, 0xEAF4FF, 0.45);

		for (int i = 0; i < CRACKS; i++)
		{
			double angle = i * (2 * Math.PI / CRACKS) + random.nextDouble() * 0.5;
			crackX[i][0] = (random.nextDouble() - 0.5) * 0.16;
			crackY[i][0] = (random.nextDouble() - 0.5) * 0.16;
			for (int k = 1; k < CRACK_POINTS; k++)
			{
				double a = angle + (random.nextDouble() - 0.5) * 0.9;
				double r = k / (double) (CRACK_POINTS - 1);
				crackX[i][k] = Math.cos(a) * r;
				crackY[i][k] = Math.sin(a) * r;
			}
		}
		for (int i = 0; i < LEAKS; i++)
		{
			leakAngle[i] = i * (2 * Math.PI / LEAKS) + random.nextDouble() * 0.6;
		}
		for (int i = 0; i < SPEED_LINES; i++)
		{
			speedAngle[i] = i * (2 * Math.PI / SPEED_LINES) + random.nextDouble() * 0.15;
			speedLength[i] = random.nextDouble();
		}
		for (int i = 0; i < TWINKLES; i++)
		{
			twinkleAngle[i] = i * (2 * Math.PI / TWINKLES) + random.nextDouble() * 0.5;
			twinkleRadius[i] = 0.75 + 0.75 * random.nextDouble();
			twinklePhase[i] = random.nextDouble() * Math.PI * 2;
		}
	}

	public Timeline getTimeline()
	{
		return timeline;
	}

	/** Jumps straight to the summary screen, dropping whatever was mid-flight. */
	public void skipToSummary()
	{
		particles.clear();
		rings.clear();
		shake = 0;
		flash(0.3, WHITE, timeline.summary);
		lastT = Math.nextDown(timeline.summary);
	}

	/**
	 * @param t seconds since the roll started
	 */
	public void render(Graphics2D g0, int width, int height, double t)
	{
		if (width <= 0 || height <= 0)
		{
			return;
		}
		w = width;
		h = height;
		unit = Easing.clamp(Math.min(w, h) / 4.4, 70, 260);
		cx = w / 2.0;
		cy = h * 0.47;
		barHeight = Math.round(h * 0.075 * Easing.outCubic(Easing.progress(t, 0, 0.3)));

		if (!prepared)
		{
			prepared = true;
			prepare();
		}

		double dt = lastT == Double.NEGATIVE_INFINITY ? 0 : Easing.clamp(t - lastT, 0, 0.05);
		updateChargeState(t);
		fireCues(t);
		advance(t, dt);

		Graphics2D g = (Graphics2D) g0.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			drawBackdrop(g, t);

			AffineTransform base = g.getTransform();
			if (options.isScreenShake() && shake > 0.3)
			{
				g.translate(Easing.noise(t, 1) * shake, Easing.noise(t, 2) * shake);
			}
			if (t < timeline.shatter)
			{
				drawCharge(g, t);
			}
			else
			{
				drawAftermath(g, t);
			}
			drawRings(g, t, false);
			particles.draw(g, palette);
			int reveal = timeline.revealAt(t);
			if (reveal >= 0)
			{
				drawReveal(g, t, reveal);
			}
			g.setTransform(base);

			drawBars(g);
			if (t >= timeline.summary)
			{
				drawSummary(g, t);
			}
			drawFlash(g, t);
		}
		finally
		{
			g.dispose();
		}
		lastT = t;
	}

	// ------------------------------------------------------------------------------------------
	// State
	// ------------------------------------------------------------------------------------------

	/**
	 * Builds the large images up front, while the screen is still fading in, so that nothing has
	 * to be generated at the moment the crystal bursts.
	 */
	private void prepare()
	{
		for (int i = 0; i < timeline.stageCount(); i++)
		{
			palette.prepareGlow(Tier.values()[i].getRgb(), unit * CRYSTAL_GLOW);
		}
		palette.prepareGlow(roll.getTier().getRgb(), unit * REVEAL_GLOW);
		for (RollItem item : reveals)
		{
			palette.prepareGlow(item.getTier().getRgb(), unit * REVEAL_GLOW);
		}
		double iconHeight = 32 * Math.max(2, (int) Math.round(unit * 1.05 / 36));
		palette.prepareGlow(BLACK, iconHeight * 0.95);
		palette.prepareGlow(WHITE, iconHeight * 0.75);
		if (roll.getTier() == Tier.LEGENDARY)
		{
			palette.preparePillar(roll.getTier().getRgb(), unit * PILLAR_WIDTH, h);
		}
	}

	private void updateChargeState(double t)
	{
		int n = timeline.stageCount() - 1;
		stage = timeline.stageAt(t);
		stageRgb = Tier.values()[stage].getRgb();
		prevStageRgb = Tier.values()[Math.max(0, stage - 1)].getRgb();
		sincePulse = stage > 0 ? t - timeline.stageStart[stage] : 99;
		stageBlend = stage > 0 ? Easing.clamp01(sincePulse / 0.18) : 1;
		charge = Easing.progress(t, timeline.chargeStart, timeline.shatter - timeline.chargeStart);
		swell = Easing.inCubic(Easing.progress(t, timeline.shatter - 0.18, 0.18));

		damp = 1;
		if (timeline.inFakeout(t))
		{
			// Everything winds down as if the roll had settled, then snaps back.
			double in = Easing.progress(t, timeline.fakeoutStart, 0.14);
			double out = 1 - Easing.progress(t, timeline.fakeoutEnd - 0.05, 0.05);
			damp = 1 - 0.88 * Math.min(in, out);
		}
		if (n == 0)
		{
			stageBlend = 1;
		}
	}

	private boolean crossed(double threshold, double t)
	{
		return lastT < threshold && t >= threshold;
	}

	private void fireCues(double t)
	{
		if (crossed(timeline.strike, t))
		{
			onStrike(timeline.strike);
		}
		if (crossed(timeline.summonStart, t))
		{
			onSummon(timeline.summonStart);
		}
		if (timeline.fakeoutStart >= 0 && crossed(timeline.fakeoutStart, t))
		{
			listener.onCue(Cue.FAKEOUT, roll.getTier());
		}
		for (int i = 1; i < timeline.stageStart.length; i++)
		{
			if (crossed(timeline.stageStart[i], t))
			{
				onPulse(i, timeline.stageStart[i]);
			}
		}
		if (crossed(timeline.shatter, t))
		{
			onShatter(timeline.shatter);
		}
		for (int i = 0; i < timeline.revealStart.length; i++)
		{
			if (crossed(timeline.revealStart[i], t))
			{
				onReveal(i, timeline.revealStart[i]);
			}
		}
		if (crossed(timeline.summary, t))
		{
			listener.onCue(Cue.SUMMARY, roll.getTier());
		}
	}

	/** Where the crystal floats while it charges. */
	private double crystalY()
	{
		return cy - unit * 0.12;
	}

	/** Centre of the singing bowl's rim. */
	private double bowlY()
	{
		return cy + unit * 1.18;
	}

	private Ring ring(double at, int rgb, double x, double y, double from, double to, double duration, double width)
	{
		return new Ring(at, rgb, x, y, from, to, duration, width, 1);
	}

	/** A ripple spreading across the floor from the foot of the bowl. */
	private void ripple(double at, int rgb, double to, double duration)
	{
		rings.add(new Ring(at, rgb, cx, bowlY() + unit * BOWL_HEIGHT, unit * 0.3, to, duration, unit * 0.035, 0.22));
	}

	private void beam(double at, int rgb)
	{
		beamStart = at;
		beamRgb = rgb;
	}

	private void onStrike(double at)
	{
		int light = Easing.lerpRgb(accent, WHITE, 0.45);
		ripple(at, light, unit * 2.6, 0.9);
		burst(cx + Math.cos(STRIKE_ANGLE) * unit * BOWL_RX, bowlY() + Math.sin(STRIKE_ANGLE) * unit * BOWL_RY,
			14, light, unit * 0.8, unit * 2.5, 0.3, 0.6);
		listener.onCue(Cue.STRIKE, roll.getTier());
	}

	private void onSummon(double at)
	{
		int light = Easing.lerpRgb(accent, WHITE, 0.45);
		ripple(at, WHITE, unit * 3.2, 0.8);
		ripple(at + 0.12, light, unit * 2.6, 0.9);
		beam(at, light);
		shake += unit * 0.015;
		// A spray of light thrown up out of the bowl as the crystal breaks the surface.
		for (int i = 0; i < 36; i++)
		{
			double angle = -Math.PI / 2 + (random.nextDouble() - 0.5) * 1.3;
			double speed = unit * (2 + 5 * random.nextDouble());
			particles.spawn(ParticleSystem.SPARK, cx + random.nextGaussian() * unit * 0.2, bowlY(),
				Math.cos(angle) * speed, Math.sin(angle) * speed, 0.4 + 0.5 * random.nextDouble(), sparkSize(),
				random.nextDouble() < 0.4 ? WHITE : light, unit * 5, 1.2, 0, 0);
		}
		listener.onCue(Cue.SUMMON, roll.getTier());
	}

	private void onPulse(int newStage, double at)
	{
		Tier tier = Tier.values()[newStage];
		int rgb = tier.getRgb();
		double y = crystalY();
		boolean afterFakeout = newStage == timeline.stageCount() - 1 && timeline.fakeoutStart >= 0;

		rings.add(ring(at, rgb, cx, y, unit * 0.35, unit * (1.5 + 0.2 * newStage), 0.55, unit * 0.05));
		ripple(at, rgb, unit * (2.4 + 0.3 * newStage), 0.8);
		beam(at, rgb);
		burst(cx, y, 24 + 10 * newStage, rgb, unit * 1.5, unit * 4.5, 0.4, 0.8);
		shake += unit * 0.012 * newStage;
		if (afterFakeout)
		{
			rings.add(ring(at + 0.08, WHITE, cx, y, unit * 0.3, unit * 2.4, 0.6, unit * 0.04));
			ripple(at + 0.1, WHITE, unit * 3.4, 0.9);
			burst(cx, y, 50, rgb, unit * 2.5, unit * 7, 0.5, 1.0);
			flash(0.28, rgb, at);
			shake += unit * 0.05;
		}
		listener.onCue(Cue.PULSE, tier);
	}

	private void onShatter(double at)
	{
		Tier tier = roll.getTier();
		int o = tier.ordinal();
		int rgb = tier.getRgb();
		double y = crystalY();

		flash(0.55 + 0.08 * o, Easing.lerpRgb(WHITE, rgb, 0.25), at);
		shake += unit * (0.035 + 0.02 * o);
		rings.add(ring(at, WHITE, cx, y, unit * 0.3, unit * 2.2, 0.5, unit * 0.09));
		rings.add(ring(at + 0.06, rgb, cx, y, unit * 0.2, unit * 2.8, 0.7, unit * 0.06));
		ripple(at, rgb, unit * 4, 0.9);
		if (tier.atLeast(Tier.EPIC))
		{
			rings.add(ring(at + 0.14, rgb, cx, y, unit * 0.2, unit * 3.6, 0.9, unit * 0.05));
		}

		int shards = 34 + 16 * o;
		for (int i = 0; i < shards; i++)
		{
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = unit * (2 + 6 * random.nextDouble());
			int colour = random.nextDouble() < 0.2 ? WHITE : Easing.shade(rgb, 0.8 + 0.6 * random.nextDouble());
			particles.spawn(ParticleSystem.SHARD,
				cx + Math.cos(angle) * unit * 0.15, y + Math.sin(angle) * unit * 0.3,
				Math.cos(angle) * speed, Math.sin(angle) * speed - unit * 1.5,
				0.7 + 0.9 * random.nextDouble(), unit * (0.03 + 0.05 * random.nextDouble()), colour,
				unit * 7, 0.6, random.nextDouble() * 6.28, (random.nextDouble() - 0.5) * 14);
		}
		burst(cx, y, 70 + 30 * o, rgb, unit * 2, unit * 9, 0.5, 1.2);
		listener.onCue(Cue.SHATTER, tier);
	}

	private void onReveal(int index, double at)
	{
		Tier tier = reveals.get(index).getTier();
		int o = tier.ordinal();
		revealMask[index] = silhouette(reveals.get(index).getImage());
		rings.add(ring(at, tier.getRgb(), cx, cy, unit * 0.3, unit * 1.6, 0.5, unit * 0.04));
		burst(cx, cy, 16 + 12 * o, tier.getRgb(), unit * 1.5, unit * 5, 0.4, 0.9);
		if (tier.atLeast(Tier.EPIC))
		{
			shake += unit * 0.03;
			flash(0.22, tier.getRgb(), at);
		}
		listener.onCue(Cue.REVEAL, tier);
	}

	/** The image's shape filled with white, or null if it has not loaded yet. */
	private static BufferedImage silhouette(BufferedImage image)
	{
		if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0)
		{
			return null;
		}
		int iw = image.getWidth();
		int ih = image.getHeight();
		int[] pixels = image.getRGB(0, 0, iw, ih, null, 0, iw);
		boolean any = false;
		for (int i = 0; i < pixels.length; i++)
		{
			int alpha = pixels[i] >>> 24;
			any |= alpha != 0;
			pixels[i] = (alpha << 24) | 0xFFFFFF;
		}
		if (!any)
		{
			return null;
		}
		BufferedImage mask = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
		mask.setRGB(0, 0, iw, ih, pixels, 0, iw);
		return mask;
	}

	private void flash(double peak, int rgb, double at)
	{
		flashPeak = options.isReduceFlashing() ? Math.min(peak, 0.12) : peak;
		flashRgb = rgb;
		flashStart = at;
	}

	private double sparkSize()
	{
		return Math.max(1.5, unit / 55) * (0.7 + 0.6 * random.nextDouble());
	}

	private void burst(double x, double y, int count, int rgb, double minSpeed, double maxSpeed, double minLife, double maxLife)
	{
		for (int i = 0; i < count; i++)
		{
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = Easing.lerp(minSpeed, maxSpeed, random.nextDouble());
			particles.spawn(ParticleSystem.SPARK, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed,
				Easing.lerp(minLife, maxLife, random.nextDouble()), sparkSize(),
				random.nextDouble() < 0.25 ? WHITE : rgb, unit * 1.5, 1.6, 0, 0);
		}
	}

	private void advance(double t, double dt)
	{
		particles.update(dt);
		shake *= Math.exp(-dt * 7);
		double spin = (1.3 + 1.5 * stage + 2.5 * charge) * damp + 6 * swell;
		orbitPhase += dt * spin;
		sigilPhase += dt * spin * 0.35;
		if (dt <= 0)
		{
			return;
		}

		Tier tier = roll.getTier();
		if (t < timeline.shatter)
		{
			// Dust hanging in the dark.
			dustCarry += dt * 10;
			while (dustCarry >= 1)
			{
				dustCarry -= 1;
				particles.spawn(ParticleSystem.SPARK,
					random.nextDouble() * w, barHeight + random.nextDouble() * (h - 2 * barHeight),
					random.nextGaussian() * unit * 0.03, -unit * (0.05 + 0.12 * random.nextDouble()),
					2.5 + 2 * random.nextDouble(), sparkSize() * 0.7, Easing.shade(accent, 0.55), 0, 0, 0, 0);
			}

			// Motes of light lifting off the pool in the bowl, drawn up into the crystal once it is there.
			boolean intro = t < timeline.summonStart;
			if (t >= timeline.strike)
			{
				moteCarry += dt * (intro
					? 30 * Easing.progress(t, timeline.strike, timeline.summonStart - timeline.strike)
					: 16 * (0.3 + 0.7 * damp));
			}
			while (moteCarry >= 1)
			{
				moteCarry -= 1;
				double speed = unit * (0.7 + 1.1 * random.nextDouble());
				double travel = intro ? unit * (0.5 + 0.8 * random.nextDouble()) : bowlY() - crystalY() - unit * 0.3;
				particles.spawn(ParticleSystem.SPARK,
					cx + random.nextGaussian() * unit * BOWL_RX * 0.35, bowlY(),
					random.nextGaussian() * unit * 0.06, -speed, travel / speed, sparkSize(),
					random.nextDouble() < 0.3 ? WHITE : (intro ? Easing.lerpRgb(accent, WHITE, 0.45) : stageRgb), 0, 0, 0, 0);
			}

			// Energy streaming in towards the crystal, faster as it charges.
			if (!intro)
			{
				sparkCarry += dt * (10 + 22 * stage + 30 * charge) * damp;
			}
			while (sparkCarry >= 1)
			{
				sparkCarry -= 1;
				double angle = random.nextDouble() * Math.PI * 2;
				double radius = unit * (1.3 + 0.6 * random.nextDouble());
				double speed = unit * (1.8 + 1.2 * random.nextDouble());
				particles.spawn(ParticleSystem.SPARK,
					cx + Math.cos(angle) * radius, crystalY() + Math.sin(angle) * radius * 0.8,
					-Math.cos(angle) * speed, -Math.sin(angle) * speed * 0.8,
					(radius - unit * 0.25) / speed, sparkSize(),
					random.nextDouble() < 0.2 ? WHITE : stageRgb, 0, 0, 0, 0);
			}
		}
		else if (tier == Tier.LEGENDARY)
		{
			// A fountain of embers up the pillar of light.
			emberCarry += dt * (t < timeline.summary ? 70 : 22);
			while (emberCarry >= 1)
			{
				emberCarry -= 1;
				particles.spawn(ParticleSystem.SPARK,
					cx + random.nextGaussian() * unit * 0.7, h + 4,
					random.nextGaussian() * unit * 0.15, -unit * (1.4 + 2.2 * random.nextDouble()),
					1.6 + 1.2 * random.nextDouble(), sparkSize(),
					random.nextDouble() < 0.3 ? WHITE : tier.getRgb(), 0, 0, 0, 0);
			}
		}
		else if (t >= timeline.summary)
		{
			emberCarry += dt * (5 + 3 * tier.ordinal());
			while (emberCarry >= 1)
			{
				emberCarry -= 1;
				particles.spawn(ParticleSystem.SPARK,
					random.nextDouble() * w, h + 4,
					0, -unit * (0.4 + 0.6 * random.nextDouble()),
					3 + 2 * random.nextDouble(), sparkSize(), tier.getRgb(), 0, 0, 0, 0);
			}
		}
	}

	// ------------------------------------------------------------------------------------------
	// Drawing
	// ------------------------------------------------------------------------------------------

	private void drawBackdrop(Graphics2D g, double t)
	{
		double in = Easing.outCubic(Easing.progress(t, 0, 0.25));
		// Near-black with a hint of the dungeon's colour: cyan for the Gauntlet, red for the
		// Corrupted Gauntlet. The strips under the black bars are skipped; the bars cover them.
		int bar = (int) barHeight;
		g.setColor(palette.color(Easing.lerpRgb(BACKDROP, accent, 0.07), options.getBackdropOpacity() * in));
		g.fillRect(0, bar, w, h - 2 * bar);
	}

	/** Cinematic black bars with a thin accent line. */
	private void drawBars(Graphics2D g)
	{
		int bar = (int) barHeight;
		if (bar <= 0)
		{
			return;
		}
		g.setColor(palette.color(BLACK, 1));
		g.fillRect(0, 0, w, bar);
		g.fillRect(0, h - bar, w, bar);
		g.setColor(palette.color(accent, 0.75));
		int line = Math.max(1, (int) Math.round(unit / 60));
		g.fillRect(0, bar, w, line);
		g.fillRect(0, h - bar - line, w, line);
	}

	private void drawFlash(Graphics2D g, double t)
	{
		double since = t - flashStart;
		if (since < 0)
		{
			return;
		}
		double alpha = flashPeak * Math.exp(-since * 6.5);
		if (alpha > 0.01)
		{
			g.setColor(palette.color(flashRgb, alpha));
			g.fillRect(0, 0, w, h);
		}
	}

	/**
	 * @param floor draw the ripples lying on the floor (which go behind the bowl) rather than
	 *              the shockwaves facing the viewer
	 */
	private void drawRings(Graphics2D g, double t, boolean floor)
	{
		Iterator<Ring> it = rings.iterator();
		while (it.hasNext())
		{
			Ring ring = it.next();
			double p = (t - ring.start) / ring.duration;
			if (p >= 1)
			{
				if (!floor)
				{
					it.remove();
				}
				continue;
			}
			if (p < 0 || ring.onFloor() != floor)
			{
				continue;
			}
			double radius = Easing.lerp(ring.fromRadius, ring.toRadius, Easing.outCubic(p));
			g.setColor(palette.color(ring.rgb, Math.pow(1 - p, 1.5) * (floor ? 0.7 : 1)));
			g.setStroke(new BasicStroke((float) Math.max(1.5, ring.width * (1 - p))));
			g.draw(new Ellipse2D.Double(ring.x - radius, ring.y - radius * ring.squash, radius * 2, radius * 2 * ring.squash));
		}
	}

	/** Everything up to the shatter: the bowl, its intro, and the crystal charging above it. */
	private void drawCharge(Graphics2D g, double t)
	{
		boolean intro = t < timeline.summonStart;
		double rise = Easing.outCubic(Easing.progress(t, timeline.summonStart, timeline.chargeStart - timeline.summonStart));
		double bowlIn = Easing.outCubic(Easing.progress(t, 0.05, 0.3));
		double bowlY = bowlY() + (1 - bowlIn) * unit * 0.25;

		int rgb = Easing.lerpRgb(prevStageRgb, stageRgb, stageBlend);
		// During the fake-out the crystal goes dull, as if it had run out of energy.
		rgb = Easing.lerpRgb(rgb, 0x7C8594, 0.5 * (1 - damp));
		int introLight = Easing.lerpRgb(accent, WHITE, 0.45);
		int lightRgb = Easing.lerpRgb(introLight, rgb, rise);
		double light = intro
			? 0.12 + 0.88 * Easing.inCubic(Easing.progress(t, timeline.strike, timeline.summonStart - timeline.strike))
			: (0.6 + 0.4 * charge) * (0.2 + 0.8 * damp);

		// Cached glows and the singers' cached bodies want a colour that holds still, so they
		// follow the stage colour itself rather than the blend between stages.
		int steadyRgb = rise < 0.5 ? introLight : stageRgb;

		drawRings(g, t, true);

		// The singers: heads bowed in the dark, hands lifting as the bowl and then the crystal answer.
		double raise = intro
			? 0.55 * Easing.smooth(Easing.progress(t, timeline.strike, 0.5))
			: (0.55 + 0.45 * charge) * (0.35 + 0.65 * damp) + 0.1 * Math.exp(-sincePulse * 6) + swell;
		choir.draw(g, palette, cx, bowlY + unit * BOWL_HEIGHT, unit, w, t, light, steadyRgb, accent,
			raise, intro ? 0 : charge * damp + swell, 0, bowlIn, cx, intro ? bowlY - unit * 0.25 : crystalY());

		drawBowlBack(g, bowlY, bowlIn, lightRgb, steadyRgb, light);
		drawSoundRings(g, t, bowlY, lightRgb, light * (intro ? 1 : 0.6));
		drawBeam(g, t, bowlY);

		if (rise > 0)
		{
			double restY = crystalY();
			double jitter = unit * 0.012 * (0.5 + stage) * (0.4 + 0.6 * charge) * damp + unit * 0.03 * swell;
			double hover = Math.sin(t * 2.1) * unit * 0.025 * rise;
			double x = cx + Easing.noise(t, 3) * jitter;
			double y = Easing.lerp(bowlY + unit * 0.15, restY, rise) + hover + Easing.noise(t, 4) * jitter;
			double bump = stage > 0 ? 0.16 * Math.exp(-sincePulse * 9) : 0;
			double size = unit * 1.2 * (0.3 + 0.7 * rise) * (1 + bump) * (1 + 0.22 * swell);
			int crystalRgb = Easing.lerpRgb(rgb, WHITE, 0.75 * swell);

			double appear = Easing.progress(t, timeline.chargeStart - 0.2, 0.45);
			drawSigil(g, cx, restY, rgb,
				appear * ((0.20 + 0.28 * charge) * (0.25 + 0.75 * damp) + 0.4 * Math.exp(-sincePulse * 6)) * (1 - 0.5 * swell));

			double glow = rise * (0.30 + 0.40 * charge + 0.35 * Math.exp(-sincePulse * 6)) * (0.2 + 0.8 * damp) + 0.4 * swell;
			if (stageBlend < 1)
			{
				palette.drawGlow(g, prevStageRgb, x, y, unit * CRYSTAL_GLOW, glow * (1 - stageBlend));
				palette.drawGlow(g, stageRgb, x, y, unit * CRYSTAL_GLOW, glow * stageBlend);
			}
			else
			{
				palette.drawGlow(g, stageRgb, x, y, unit * CRYSTAL_GLOW, glow);
			}
			palette.drawGlow(g, WHITE, x, y, unit * 0.5, rise * (0.18 + 0.35 * charge) * damp + 0.5 * swell);

			// A thread of light feeding the crystal from the bowl.
			if (rise > 0.6)
			{
				double thread = (rise - 0.6) / 0.4 * damp * (0.7 + 0.3 * Easing.noise(t * 0.4, 7));
				int tipY = (int) Math.round(y + size * 0.62);
				int poolY = (int) Math.round(bowlY);
				g.setStroke(new BasicStroke((float) Math.max(2, unit * 0.035)));
				g.setColor(palette.color(lightRgb, 0.22 * thread));
				g.drawLine((int) Math.round(cx), poolY, (int) Math.round(x), tipY);
				g.setStroke(new BasicStroke((float) Math.max(1, unit * 0.012)));
				g.setColor(palette.color(WHITE, 0.55 * thread));
				g.drawLine((int) Math.round(cx), poolY, (int) Math.round(x), tipY);
			}

			drawLeaks(g, t, x, y, rgb, (0.10 + 0.14 * charge) * damp * rise + 0.25 * swell);
			drawOrbiters(g, x, y, rgb, rise, true);

			int n = timeline.stageCount() - 1;
			double stageProgress = stage < n
				? Easing.progress(t, timeline.stageStart[stage], timeline.stageStart[stage + 1] - timeline.stageStart[stage])
				: Easing.progress(t, timeline.stageStart[stage], timeline.shatter - timeline.stageStart[stage]);
			double cracks = t < timeline.chargeStart ? 0 : (stage + stageProgress) * CRACKS / (n + 1.0) + 0.4;
			drawCrystal(g, x, y, size, crystalRgb, Easing.clamp01(rise * 3), cracks, Easing.lerpRgb(stageRgb, WHITE, 0.3));

			drawOrbiters(g, x, y, rgb, rise, false);
		}

		// The front wall goes on last, so the rising crystal comes up from inside the bowl.
		drawBowlFront(g, bowlY, bowlIn, lightRgb, light);
		drawMallet(g, t, bowlY);
	}

	private static Ellipse2D.Double ellipse(double x, double y, double rx, double ry)
	{
		return new Ellipse2D.Double(x - rx, y - ry, rx * 2, ry * 2);
	}

	/** The bowl's opening and the glowing pool in it; everything that sits behind the crystal. */
	private void drawBowlBack(Graphics2D g, double by, double alpha, int lightRgb, int glowRgb, double light)
	{
		if (alpha < 0.01)
		{
			return;
		}
		double rx = unit * BOWL_RX;
		double ry = unit * BOWL_RY;
		// Light pooling on the floor around the foot.
		palette.drawGlowEllipse(g, glowRgb, cx, by + unit * BOWL_HEIGHT, unit * 1.2, unit * 0.22, alpha * (0.25 + 0.35 * light));

		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		Ellipse2D.Double mouth = ellipse(cx, by, rx, ry);
		g.setColor(palette.color(Easing.shade(bowlRgb, 0.22), 1));
		g.fill(mouth);
		g.setColor(palette.color(lightRgb, 0.25 + 0.55 * light));
		g.fill(ellipse(cx, by + ry * 0.13, rx * 0.84, ry * 0.75));
		g.setColor(palette.color(WHITE, 0.5 * light));
		g.fill(ellipse(cx, by + ry * 0.2, rx * 0.5, ry * 0.4));
		g.setStroke(new BasicStroke((float) Math.max(1.5, unit * 0.03)));
		g.setColor(palette.color(Easing.shade(bowlRgb, 0.8), 1));
		g.draw(mouth);
		g.setComposite(old);

		palette.drawGlowEllipse(g, glowRgb, cx, by - ry * 0.5, rx * 1.15, ry * 2.6, alpha * light * 0.55);
	}

	/** The bowl's near wall, foot and decoration; drawn over anything rising out of it. */
	private void drawBowlFront(Graphics2D g, double by, double alpha, int lightRgb, double light)
	{
		if (alpha < 0.01)
		{
			return;
		}
		double rx = unit * BOWL_RX;
		double ry = unit * BOWL_RY;
		double depth = unit * BOWL_HEIGHT;
		double base = unit * BOWL_BASE;

		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));

		g.setColor(palette.color(Easing.shade(bowlRgb, 0.35), 1));
		g.fill(ellipse(cx, by + depth + unit * 0.01, base * 0.6, unit * 0.045));

		// From the left of the rim, round its near edge, then down the right side, across the
		// foot and back up the left.
		Arc2D.Double nearRim = new Arc2D.Double(cx - rx, by - ry, rx * 2, ry * 2, 180, 180, Arc2D.OPEN);
		Path2D.Double wall = new Path2D.Double();
		wall.append(nearRim, false);
		wall.quadTo(cx + rx * 0.96, by + depth * 0.8, cx + base / 2, by + depth);
		wall.lineTo(cx - base / 2, by + depth);
		wall.quadTo(cx - rx * 0.96, by + depth * 0.8, cx - rx, by);
		wall.closePath();
		g.setPaint(new GradientPaint((float) (cx - rx), 0, palette.color(bowlRgb, 0.92),
			(float) (cx + rx), 0, palette.color(Easing.shade(bowlRgb, 0.38), 0.92)));
		g.fill(wall);

		// An engraved band, set with small gems, that lights up with the pool.
		double bandY = by + depth * 0.36;
		double bandRx = rx * 0.93;
		double bandRy = ry * 0.93;
		g.setStroke(new BasicStroke((float) Math.max(1.2, unit * 0.02)));
		g.setColor(palette.color(lightRgb, 0.35 + 0.6 * light));
		g.draw(new Arc2D.Double(cx - bandRx, bandY - bandRy, bandRx * 2, bandRy * 2, 180, 180, Arc2D.OPEN));
		double gem = unit * 0.035;
		g.setColor(palette.color(Easing.lerpRgb(lightRgb, WHITE, 0.4), 0.5 + 0.5 * light));
		for (int i = 0; i < 5; i++)
		{
			double angle = Math.toRadians(30 + i * 30);
			double gx = cx - Math.cos(angle) * bandRx;
			double gy = bandY + Math.sin(angle) * bandRy;
			g.fill(polygon(gx, gy - gem * 1.5, gx + gem, gy, gx, gy + gem * 1.5, gx - gem, gy));
		}

		// Light catching the left side.
		Path2D.Double streak = new Path2D.Double();
		streak.moveTo(cx - rx * 0.78, by + ry * 0.95);
		streak.quadTo(cx - rx * 0.74, by + depth * 0.62, cx - base * 0.6, by + depth * 0.92);
		g.setStroke(new BasicStroke((float) Math.max(1.5, unit * 0.03), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(palette.color(WHITE, 0.28));
		g.draw(streak);

		g.setStroke(new BasicStroke((float) Math.max(1.5, unit * 0.035)));
		g.setColor(palette.color(Easing.shade(bowlRgb, 1.5), 1));
		g.draw(nearRim);

		g.setComposite(old);
	}

	/** Rings of sound lifting off the bowl once it has been struck. */
	private void drawSoundRings(Graphics2D g, double t, double by, int rgb, double strength)
	{
		double since = (t - timeline.strike) * 0.9;
		if (since < 0 || strength < 0.02)
		{
			return;
		}
		g.setStroke(new BasicStroke((float) Math.max(1, unit * 0.012)));
		int count = 4;
		for (int k = 0; k < count; k++)
		{
			double age = since + k / (double) count;
			// Ring k only exists once it has left the bowl for the first time.
			if (k > 0 && age < 1)
			{
				continue;
			}
			double phase = age - Math.floor(age);
			double rx = unit * BOWL_RX * (0.85 + 0.45 * phase);
			double alpha = strength * 0.55 * (1 - phase) * (1 - phase) * Math.min(1, phase * 10);
			g.setColor(palette.color(rgb, alpha));
			g.draw(ellipse(cx, by - phase * unit * 1.5, rx, rx * 0.25));
		}
	}

	/** A column of light shooting up from the bowl: when the crystal appears and on every upgrade. */
	private void drawBeam(Graphics2D g, double t, double by)
	{
		double since = t - beamStart;
		if (since < 0 || since > 0.8 || t >= timeline.shatter)
		{
			return;
		}
		double alpha = Easing.progress(since, 0, 0.05) * Math.exp(-since * 5.5);
		double top = crystalY() - unit * 0.95;
		double mid = (by + top) / 2;
		double half = (by - top) / 2;
		palette.drawGlowEllipse(g, beamRgb, cx, mid, unit * 0.24, half, 0.9 * alpha);
		palette.drawGlowEllipse(g, WHITE, cx, mid, unit * 0.08, half, alpha);
	}

	/** The point of light that strikes the rim and then runs round it, making the bowl sing. */
	private void drawMallet(Graphics2D g, double t, double by)
	{
		double since = t - timeline.strike;
		double fade = 1 - Easing.progress(t, timeline.summonStart, 0.25);
		if (since < 0 || fade <= 0)
		{
			return;
		}
		double rx = unit * BOWL_RX;
		double ry = unit * BOWL_RY;
		double travelled = 2 * Math.PI * 1.75 * Math.pow(Easing.clamp01(since / (timeline.summonStart - timeline.strike)), 1.6);
		double angle = STRIKE_ANGLE + travelled;

		// A fading trail along the rim behind it.
		int segments = 12;
		double step = 0.14;
		for (int k = 0; k < segments; k++)
		{
			double from = angle - (k + 1) * step;
			double to = angle - k * step;
			if (to - STRIKE_ANGLE <= 0)
			{
				break;
			}
			from = Math.max(from, STRIKE_ANGLE);
			g.setStroke(new BasicStroke((float) Math.max(1.5, unit * 0.04 * (1 - k / (segments + 2.0))), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(palette.color(WHITE, fade * 0.75 * (1 - k / (double) segments)));
			g.drawLine((int) Math.round(cx + Math.cos(from) * rx), (int) Math.round(by + Math.sin(from) * ry),
				(int) Math.round(cx + Math.cos(to) * rx), (int) Math.round(by + Math.sin(to) * ry));
		}

		double x = cx + Math.cos(angle) * rx;
		double y = by + Math.sin(angle) * ry;
		double strikeFlash = Math.exp(-since * 9);
		palette.drawGlowScaled(g, WHITE, x, y, unit * (0.16 + 0.25 * strikeFlash), fade);
		drawGlint(g, x, y, unit * (0.22 + 0.5 * strikeFlash), WHITE, fade * 0.9);
	}

	/** A slowly turning circle of geometry behind the crystal, in the current tier's colour. */
	private void drawSigil(Graphics2D g, double x, double y, int rgb, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.02)
		{
			return;
		}
		double radius = unit * 1.3 * (1 + 0.07 * Math.exp(-sincePulse * 8)) * (1 + 0.35 * swell);
		float thin = (float) Math.max(1, unit * 0.011);
		g.setColor(palette.color(rgb, alpha));

		g.setStroke(new BasicStroke(thin));
		g.draw(ellipse(x, y, radius, radius));

		// 24 dashes; turning is done by sliding the dash pattern along the circle.
		double dashRadius = radius * 0.9;
		float dash = (float) (dashRadius * 0.2);
		float gap = (float) (dashRadius * (2 * Math.PI / 24 - 0.2));
		g.setStroke(new BasicStroke(thin * 2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
			new float[]{dash, gap}, (float) (sigilPhase * dashRadius)));
		g.draw(ellipse(x, y, dashRadius, dashRadius));

		// Two triangles turning against each other.
		g.setStroke(new BasicStroke(thin));
		double inner = radius * 0.78;
		for (int tri = 0; tri < 2; tri++)
		{
			double start = tri == 0 ? sigilPhase * 0.6 - Math.PI / 2 : -sigilPhase * 0.6 + Math.PI / 2;
			Path2D.Double triangle = new Path2D.Double();
			for (int k = 0; k < 3; k++)
			{
				double a = start + k * 2 * Math.PI / 3;
				if (k == 0)
				{
					triangle.moveTo(x + Math.cos(a) * inner, y + Math.sin(a) * inner);
				}
				else
				{
					triangle.lineTo(x + Math.cos(a) * inner, y + Math.sin(a) * inner);
				}
			}
			triangle.closePath();
			g.draw(triangle);
		}

		// Six small crystals riding the outer ring.
		double s = unit * 0.045;
		for (int k = 0; k < 6; k++)
		{
			double a = -sigilPhase * 0.35 + k * Math.PI / 3;
			double cos = Math.cos(a);
			double sin = Math.sin(a);
			double px = x + cos * radius;
			double py = y + sin * radius;
			g.fill(polygon(
				px + cos * s * 1.7, py + sin * s * 1.7,
				px - sin * s * 0.7, py + cos * s * 0.7,
				px - cos * s * 1.7, py - sin * s * 1.7,
				px + sin * s * 0.7, py - cos * s * 0.7));
		}
	}

	/** A four-pointed lens-flare sparkle. */
	private void drawGlint(Graphics2D g, double x, double y, double length, int rgb, double alpha)
	{
		palette.drawGlint(g, x, y, length, rgb, alpha);
	}

	/** Thin beams of light escaping from the crystal. */
	private void drawLeaks(Graphics2D g, double t, double x, double y, int rgb, double alpha)
	{
		if (alpha < 0.01)
		{
			return;
		}
		int count = Math.min(LEAKS, 2 + stage * 2);
		double length = unit * (1.0 + 1.0 * charge + 0.6 * swell);
		double half = 0.035 + 0.008 * stage;
		for (int i = 0; i < count; i++)
		{
			double angle = leakAngle[i] + t * 0.25 * (i % 2 == 0 ? 1 : -1);
			double tipX = x + Math.cos(angle) * length;
			double tipY = y + Math.sin(angle) * length;
			Path2D.Double beam = new Path2D.Double();
			beam.moveTo(x, y);
			beam.lineTo(x + Math.cos(angle - half) * length, y + Math.sin(angle - half) * length);
			beam.lineTo(x + Math.cos(angle + half) * length, y + Math.sin(angle + half) * length);
			beam.closePath();
			g.setPaint(new GradientPaint((float) x, (float) y, palette.color(rgb, alpha),
				(float) tipX, (float) tipY, palette.color(rgb, 0)));
			g.fill(beam);
		}
	}

	/** Small shards circling the crystal; half are drawn behind it and half in front. */
	private void drawOrbiters(Graphics2D g, double x, double y, int rgb, double alpha, boolean behind)
	{
		double rx = unit * (0.78 - 0.25 * swell);
		double ry = unit * 0.24;
		for (int i = 0; i < ORBITERS; i++)
		{
			double angle = orbitPhase + i * (2 * Math.PI / ORBITERS);
			double depth = Math.sin(angle);
			if ((depth < 0) != behind)
			{
				continue;
			}
			double px = x + Math.cos(angle) * rx;
			double py = y + depth * ry + Math.sin(angle * 2 + i) * unit * 0.03;
			double s = unit * 0.06 * (1 + 0.35 * depth);
			Path2D.Double diamond = new Path2D.Double();
			diamond.moveTo(px, py - s * 1.6);
			diamond.lineTo(px + s * 0.7, py);
			diamond.lineTo(px, py + s * 1.6);
			diamond.lineTo(px - s * 0.7, py);
			diamond.closePath();
			g.setColor(palette.color(Easing.shade(rgb, behind ? 0.65 : 1.1), alpha));
			g.fill(diamond);
			Path2D.Double shine = new Path2D.Double();
			shine.moveTo(px, py - s * 1.6);
			shine.lineTo(px - s * 0.7, py);
			shine.lineTo(px, py);
			shine.closePath();
			g.setColor(palette.color(WHITE, alpha * (behind ? 0.15 : 0.4)));
			g.fill(shine);
		}
	}

	private static Path2D.Double polygon(double... xy)
	{
		Path2D.Double path = new Path2D.Double();
		path.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2)
		{
			path.lineTo(xy[i], xy[i + 1]);
		}
		path.closePath();
		return path;
	}

	private void drawCrystal(Graphics2D g, double x, double y, double size, int rgb, double alpha, double crackAmount, int crackRgb)
	{
		if (alpha < 0.01)
		{
			return;
		}
		double height = size * 1.3;
		double width = height * 0.44;
		double top = -height / 2;
		double bottom = height / 2;
		double left = -width / 2;
		double right = width / 2;
		double ridge = -width * 0.12;
		double shoulder = -height * 0.27;
		double waist = height * 0.25;
		double ridgeShoulder = -height * 0.33;
		double ridgeWaist = height * 0.31;

		AffineTransform oldTransform = g.getTransform();
		Composite oldComposite = g.getComposite();
		g.translate(x, y);
		// Taken after the translate on purpose: a clip is expressed in the coordinates in force
		// when it is read, and it is put back while this translate still applies. Reading it
		// before would shift the canvas's own clip by (x, y) and cut off everything drawn later.
		Shape oldClip = g.getClip();
		g.setComposite(AlphaComposite.SrcOver.derive((float) Easing.clamp01(alpha)));

		Path2D.Double outline = polygon(0, top, right, shoulder, right, waist, 0, bottom, left, waist, left, shoulder);
		// Filled first so the hairline gaps between facets show crystal rather than background.
		g.setColor(palette.color(Easing.shade(rgb, 0.85), 1));
		g.fill(outline);

		g.setColor(palette.color(Easing.shade(rgb, 1.35), 1));
		g.fill(polygon(0, top, left, shoulder, ridge, ridgeShoulder));
		g.setColor(palette.color(Easing.shade(rgb, 0.95), 1));
		g.fill(polygon(0, top, ridge, ridgeShoulder, right, shoulder));
		g.setColor(palette.color(Easing.shade(rgb, 1.10), 1));
		g.fill(polygon(left, shoulder, left, waist, ridge, ridgeWaist, ridge, ridgeShoulder));
		g.setColor(palette.color(Easing.shade(rgb, 0.70), 1));
		g.fill(polygon(ridge, ridgeShoulder, ridge, ridgeWaist, right, waist, right, shoulder));
		g.setColor(palette.color(Easing.shade(rgb, 0.80), 1));
		g.fill(polygon(left, waist, 0, bottom, ridge, ridgeWaist));
		g.setColor(palette.color(Easing.shade(rgb, 0.48), 1));
		g.fill(polygon(ridge, ridgeWaist, 0, bottom, right, waist));

		// A streak of reflected light down the lit face.
		g.setColor(palette.color(WHITE, 0.35));
		g.fill(polygon(
			left + width * 0.09, shoulder + height * 0.06,
			left + width * 0.17, shoulder + height * 0.035,
			left + width * 0.17, waist - height * 0.07,
			left + width * 0.09, waist - height * 0.035));

		if (crackAmount > 0)
		{
			g.clip(outline);
			float glowWidth = (float) Math.max(3, size * 0.05);
			float coreWidth = (float) Math.max(1.2, size * 0.016);
			for (int i = 0; i < CRACKS; i++)
			{
				double growth = Easing.clamp01(crackAmount - i);
				if (growth <= 0)
				{
					continue;
				}
				Path2D.Double crack = new Path2D.Double();
				crack.moveTo(crackX[i][0] * width / 2, crackY[i][0] * height / 2);
				double segments = growth * (CRACK_POINTS - 1);
				for (int k = 1; k < CRACK_POINTS; k++)
				{
					double part = Easing.clamp01(segments - (k - 1));
					if (part <= 0)
					{
						break;
					}
					double px = Easing.lerp(crackX[i][k - 1], crackX[i][k], part) * width / 2;
					double py = Easing.lerp(crackY[i][k - 1], crackY[i][k], part) * height / 2;
					crack.lineTo(px, py);
				}
				g.setStroke(new BasicStroke(glowWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.setColor(palette.color(crackRgb, 0.55));
				g.draw(crack);
				g.setStroke(new BasicStroke(coreWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.setColor(palette.color(WHITE, 0.95));
				g.draw(crack);
			}
			g.setClip(oldClip);
		}

		g.setStroke(new BasicStroke((float) Math.max(1.5, size * 0.014), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(palette.color(Easing.shade(rgb, 1.6), 0.9));
		g.draw(outline);

		g.setComposite(oldComposite);
		g.setTransform(oldTransform);
	}

	/** Everything behind the items once the crystal has burst: light rays, the pillar, a glow. */
	private void drawAftermath(Graphics2D g, double t)
	{
		drawRings(g, t, true);
		int revealIndex = timeline.revealAt(t);
		Tier chestTier = roll.getTier();
		Tier tier = revealIndex >= 0 ? reveals.get(revealIndex).getTier() : chestTier;
		boolean summary = t >= timeline.summary;
		double fade = summary ? Easing.lerp(1, 0.35, Easing.progress(t, timeline.summary, 0.4)) : 1;
		double since = revealIndex >= 0 ? t - timeline.revealStart[revealIndex] : t - timeline.shatter;
		double in = Easing.progress(since, 0, 0.25);
		if (summary)
		{
			in = 1;
		}

		// Rays are the most expensive thing on screen, so they fade away once the summary has
		// settled; it may stay open for a long time.
		double rayAlpha = RAY_ALPHA[tier.ordinal()] * in * fade * (1 - Easing.progress(t, timeline.summary + 0.6, 1.2));
		if (rayAlpha > 0.005)
		{
			double reach = Math.hypot(w, h) * 0.6;
			double half = RAY_HALF_ANGLE;
			Path2D.Double rays = new Path2D.Double();
			for (int i = 0; i < RAYS; i++)
			{
				double angle = t * 0.3 + i * (2 * Math.PI / RAYS);
				rays.moveTo(cx, cy);
				rays.lineTo(cx + Math.cos(angle - half) * reach, cy + Math.sin(angle - half) * reach);
				rays.lineTo(cx + Math.cos(angle + half) * reach, cy + Math.sin(angle + half) * reach);
				rays.closePath();
			}
			g.setColor(palette.color(tier.getRgb(), rayAlpha));
			g.fill(rays);
		}

		if (chestTier == Tier.LEGENDARY)
		{
			double ignite = Easing.outCubic(Easing.progress(t, timeline.shatter, 0.3));
			double flicker = 0.92 + 0.08 * Math.sin(t * 23);
			palette.drawPillar(g, chestTier.getRgb(), cx, unit * PILLAR_WIDTH, h, ignite * flicker * fade);
		}

		palette.drawGlow(g, tier.getRgb(), cx, cy, unit * REVEAL_GLOW, (summary ? 0.25 : 0.6) * Math.max(in, summary ? 1 : 0.4));

		// The bowl has done its work: it sinks away as the light takes over.
		double bowlOut = 1 - Easing.progress(t, timeline.shatter, 0.35);
		if (bowlOut > 0)
		{
			double by = bowlY() + (1 - bowlOut) * unit * 0.3;
			choir.draw(g, palette, cx, bowlY() + unit * BOWL_HEIGHT, unit, w, t, 1, chestTier.getRgb(), accent,
				1, 1, 1 - bowlOut, bowlOut, cx, crystalY());
			drawBowlBack(g, by, bowlOut, chestTier.getRgb(), chestTier.getRgb(), 1);
			drawBowlFront(g, by, bowlOut, chestTier.getRgb(), 1);
		}

		// Streaks flung outwards from the burst.
		double sinceShatter = t - timeline.shatter;
		if (sinceShatter < 0.32)
		{
			double y = crystalY();
			g.setStroke(new BasicStroke((float) Math.max(1, unit * 0.014)));
			g.setColor(palette.color(WHITE, 0.8 * (1 - sinceShatter / 0.32)));
			for (int i = 0; i < SPEED_LINES; i++)
			{
				double from = unit * (0.5 + 9 * sinceShatter + speedLength[i] * 0.6);
				double to = from + unit * (0.4 + speedLength[i]);
				double cos = Math.cos(speedAngle[i]);
				double sin = Math.sin(speedAngle[i]);
				g.drawLine((int) Math.round(cx + cos * from), (int) Math.round(y + sin * from),
					(int) Math.round(cx + cos * to), (int) Math.round(y + sin * to));
			}
		}
	}

	private void drawReveal(Graphics2D g, double t, int index)
	{
		RollItem item = reveals.get(index);
		Tier tier = item.getTier();
		int o = tier.ordinal();
		double since = t - timeline.revealStart[index];
		double duration = timeline.revealDuration[index];
		boolean last = index == reveals.size() - 1;
		double out = Easing.progress(since, duration - (last ? 0.25 : 0.18), last ? 0.25 : 0.18);
		double alpha = 1 - out;

		double tierSize = Easing.clamp(unit * 0.30, 18, 56);
		double nameSize = Easing.clamp(unit * 0.21, 14, 40);
		double valueSize = Easing.clamp(unit * 0.16, 12, 30);

		BufferedImage image = item.getImage();
		int scale = Math.max(2, (int) Math.round(unit * 1.05 / 36));
		double pop = Easing.outBack(Easing.clamp01(since / 0.32)) * (1 + 0.2 * out);
		double iconHeight = 32 * scale;
		double iy = cy + Math.sin(since * 2.2) * unit * 0.02;

		// A dark pool behind the icon keeps it readable against the coloured glow.
		palette.drawGlow(g, BLACK, cx, iy, iconHeight * 0.95, 0.55 * alpha);
		palette.drawGlow(g, WHITE, cx, iy, iconHeight * 0.75, 0.22 * alpha);

		// A lens flare behind the item and sparkles winking around it; more of both for better tiers.
		double flare = Easing.outBack(Easing.clamp01(since / 0.4));
		drawGlint(g, cx, iy, unit * (0.75 + 0.22 * o) * flare * (1 + 0.06 * Math.sin(since * 5)),
			Easing.lerpRgb(tier.getRgb(), WHITE, 0.6), 0.5 * alpha);
		int twinkles = Math.min(TWINKLES, 2 + 2 * o);
		for (int i = 0; i < twinkles; i++)
		{
			double wink = Math.sin(since * 4.5 + twinklePhase[i]);
			if (wink <= 0)
			{
				continue;
			}
			drawGlint(g,
				cx + Math.cos(twinkleAngle[i]) * unit * twinkleRadius[i],
				iy + Math.sin(twinkleAngle[i]) * unit * twinkleRadius[i] * 0.7,
				unit * 0.12 * wink, i % 2 == 0 ? WHITE : tier.getRgb(), alpha * wink);
		}

		if (image != null && image.getWidth() > 0)
		{
			int iw = (int) Math.round(image.getWidth() * scale * pop);
			int ih = (int) Math.round(image.getHeight() * scale * pop);
			if (iw > 0 && ih > 0)
			{
				int ix = (int) Math.round(cx - iw / 2.0);
				int iyTop = (int) Math.round(iy - ih / 2.0);
				Composite old = g.getComposite();
				g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
				g.drawImage(image, ix, iyTop, iw, ih, null);
				// The item arrives as a pure white shape and its colours bleed in a moment later.
				double white = 1 - Easing.progress(since, 0.12, 0.22);
				if (white > 0.01 && revealMask[index] != null)
				{
					g.setComposite(AlphaComposite.SrcOver.derive((float) (alpha * white)));
					g.drawImage(revealMask[index], ix, iyTop, iw, ih, null);
				}
				g.setComposite(old);
			}
		}

		double labelIn = Easing.outCubic(Easing.progress(since, 0.10, 0.25));
		double labelY = cy - iconHeight / 2 - unit * 0.22 - (1 - labelIn) * unit * 0.12;
		drawText(g, tier.getLabel().toUpperCase(Locale.ROOT), font(true, tierSize, true), cx, labelY, tier.getRgb(), labelIn * alpha);
		// The name sits on a ribbon that sweeps out across the screen.
		double textIn = Easing.outCubic(Easing.progress(since, 0.18, 0.25));
		double nameY = cy + iconHeight / 2 + unit * 0.16 + nameSize;
		boolean hasValue = item.getValue() > 0;
		double ribbonTop = nameY - nameSize * 1.2;
		double ribbonHeight = nameSize * 1.7 + (hasValue ? valueSize * 1.5 : 0);
		double ribbonWidth = w * Easing.outCubic(Easing.progress(since, 0.12, 0.3));
		if (ribbonWidth > 1)
		{
			int rx = (int) Math.round(cx - ribbonWidth / 2);
			int line = Math.max(1, (int) Math.round(unit / 80));
			g.setColor(palette.color(BLACK, 0.5 * alpha));
			g.fillRect(rx, (int) Math.round(ribbonTop), (int) Math.round(ribbonWidth), (int) Math.round(ribbonHeight));
			g.setColor(palette.color(tier.getRgb(), 0.7 * alpha));
			g.fillRect(rx, (int) Math.round(ribbonTop), (int) Math.round(ribbonWidth), line);
			g.fillRect(rx, (int) Math.round(ribbonTop + ribbonHeight) - line, (int) Math.round(ribbonWidth), line);
		}
		String name = item.getQuantity() > 1
			? item.getName() + " x " + numberFormat.format(item.getQuantity())
			: item.getName();
		drawText(g, name, font(true, nameSize, false), cx, nameY, WHITE, textIn * alpha);
		if (hasValue)
		{
			long shown = Math.round(item.getValue() * Easing.outCubic(Easing.progress(since, 0.2, Math.min(0.7, duration * 0.5))));
			drawText(g, numberFormat.format(shown) + " gp", font(false, valueSize, false), cx, nameY + valueSize * 1.5, GOLD_TEXT, textIn * alpha);
		}
	}

	private void drawSummary(Graphics2D g, double t)
	{
		double since = t - timeline.summary;
		double in = Easing.outCubic(Easing.progress(since, 0, 0.3));
		Tier tier = roll.getTier();

		double titleSize = Easing.clamp(unit * 0.30, 18, 52);
		double totalSize = Easing.clamp(unit * 0.21, 14, 40);
		double smallSize = Easing.clamp(unit * 0.13, 11, 22);

		double titleY = barHeight + titleSize * 1.3 - (1 - in) * unit * 0.1;
		drawText(g, roll.isCorrupted() ? "The Corrupted Gauntlet" : "The Gauntlet", font(true, titleSize, false), cx, titleY, accent, in);
		String sub = tier.getLabel().toUpperCase(Locale.ROOT) + " CHEST";
		if (roll.getKillCount() > 0)
		{
			sub += "   -   KC " + numberFormat.format(roll.getKillCount());
		}
		double subY = titleY + smallSize * 1.7;
		drawText(g, sub, font(true, smallSize, true), cx, subY, tier.getRgb(), in);

		boolean hasFootnote = roll.getFootnote() != null && !roll.getFootnote().isEmpty();
		double footerHeight = totalSize * 1.6 + (hasFootnote ? smallSize * 1.7 : 0) + smallSize;
		double areaTop = subY + smallSize;
		double areaBottom = h - barHeight - footerHeight;

		List<RollItem> items = roll.getItems();
		int count = items.size();
		double cardW = Easing.clamp(unit * 1.15, 96, 230);
		double cardH;
		double gap;
		int perRow;
		int rows;
		while (true)
		{
			cardH = cardW * 1.3;
			gap = cardW * 0.1;
			perRow = Math.max(1, (int) ((w * 0.92 + gap) / (cardW + gap)));
			rows = Math.max(1, (count + perRow - 1) / perRow);
			if (rows * cardH + (rows - 1) * gap <= areaBottom - areaTop || cardW <= 48)
			{
				break;
			}
			cardW *= 0.92;
		}

		// Spread the cards evenly rather than leaving one stranded on the last row.
		perRow = (count + rows - 1) / rows;
		double gridHeight = rows * cardH + (rows - 1) * gap;
		double gridTop = Math.max(areaTop, (areaTop + areaBottom - gridHeight) / 2);
		for (int i = 0; i < count; i++)
		{
			int row = i / perRow;
			int inRow = Math.min(perRow, count - row * perRow);
			double rowWidth = inRow * cardW + (inRow - 1) * gap;
			double x = cx - rowWidth / 2 + (i % perRow) * (cardW + gap) + cardW / 2;
			double y = gridTop + row * (cardH + gap) + cardH / 2;
			double p = Easing.progress(since, 0.12 + i * 0.07, 0.3);
			if (p > 0)
			{
				drawCard(g, items.get(i), i, x, y, cardW, cardH, p, since);
			}
		}

		double footerY = gridTop + gridHeight + totalSize * 1.5;
		double totalIn = Easing.progress(since, 0.3, 0.3);
		long shown = Math.round(roll.getTotalValue() * Easing.outCubic(Easing.progress(since, 0.3, 0.8)));
		drawText(g, "Total value: " + numberFormat.format(shown) + " gp", font(true, totalSize, false), cx, footerY, GOLD_TEXT, totalIn);
		if (hasFootnote)
		{
			drawText(g, roll.getFootnote(), font(false, smallSize, false), cx, footerY + smallSize * 1.7, MUTED_TEXT, Easing.progress(since, 0.5, 0.3));
		}

		// The closing hint sits inside the bottom bar.
		double hintIn = Easing.progress(since, 0.6, 0.4);
		double hintSize = Math.min(smallSize, Math.max(10, barHeight * 0.45));
		double hintY = h - barHeight / 2 + hintSize * 0.35;
		drawText(g, "Click or press Esc to close", font(false, hintSize, false), cx, hintY, WHITE, hintIn * (0.65 + 0.3 * Math.sin(since * 3)));
	}

	private void drawCard(Graphics2D g, RollItem item, int index, double x, double y, double cardW, double cardH, double p, double since)
	{
		Tier tier = item.getTier();
		double alpha = Math.min(1, p * 2);
		double flip = Math.max(0.02, Easing.outBack(p));
		int cw = (int) Math.round(cardW);
		int ch = (int) Math.round(cardH);

		if (tier.atLeast(Tier.RARE))
		{
			palette.drawGlow(g, tier.getRgb(), x, y, cw * 0.85, alpha * (0.40 + 0.10 * Math.sin(since * 2.5 + x)));
		}

		long key = ((long) index << 32) | cw;
		BufferedImage card = cards.get(key);
		if (card == null)
		{
			if (cards.size() > 64)
			{
				cards.clear();
			}
			card = createCard(item, cw, ch);
			cards.put(key, card);
		}

		AffineTransform oldTransform = g.getTransform();
		Composite oldComposite = g.getComposite();
		g.translate(Math.round(x), Math.round(y));
		if (p < 1)
		{
			g.scale(flip, 1);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		}
		g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
		g.drawImage(card, -card.getWidth() / 2, -card.getHeight() / 2, null);

		// The icon is drawn live because RuneLite may still be loading it when the card is built.
		BufferedImage image = item.getImage();
		if (image != null && image.getWidth() > 0)
		{
			int scale = Math.max(1, (int) Math.round(cw * 0.5 / 36));
			int iw = image.getWidth() * scale;
			int ih = image.getHeight() * scale;
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			g.drawImage(image, (int) Math.round(-iw / 2.0), (int) Math.round(-ch * 0.17 - ih / 2.0), iw, ih, null);
		}

		g.setComposite(oldComposite);
		g.setTransform(oldTransform);
	}

	/** Paints a card's frame and text once; cards never change after they appear. */
	private BufferedImage createCard(RollItem item, int cw, int ch)
	{
		Tier tier = item.getTier();
		int pad = 4;
		BufferedImage card = new BufferedImage(cw + pad * 2, ch + pad * 2, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = card.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.translate(pad + cw / 2.0, pad + ch / 2.0);

		double arc = cw * 0.14;
		RoundRectangle2D.Double body = new RoundRectangle2D.Double(-cw / 2.0, -ch / 2.0, cw, ch, arc, arc);
		g.setColor(palette.color(CARD, 0.94));
		g.fill(body);
		// A tint of the tier colour fading down from the top edge.
		g.setPaint(new GradientPaint(0, (float) (-ch / 2.0), palette.color(tier.getRgb(), tier == Tier.COMMON ? 0.10 : 0.30),
			0, (float) (ch * 0.1), palette.color(tier.getRgb(), 0)));
		g.fill(body);
		g.setStroke(new BasicStroke((float) Math.max(1.5, cw * 0.022)));
		g.setColor(palette.color(tier.getRgb(), tier == Tier.COMMON ? 0.55 : 1));
		g.draw(body);

		double tagSize = Easing.clamp(cw * 0.105, 9, 16);
		double nameSize = Easing.clamp(cw * 0.115, 10, 20);
		if (tier != Tier.COMMON)
		{
			drawText(g, tier.getLabel().toUpperCase(Locale.ROOT), font(true, tagSize, true), 0, -ch / 2.0 + tagSize * 1.6, tier.getRgb(), 1);
		}

		Font nameFont = font(false, nameSize, false);
		String[] lines = wrap(item.getName(), g.getFontMetrics(nameFont), (int) (cw * 0.9));
		double lineY = ch * 0.10 + nameSize;
		for (String line : lines)
		{
			drawText(g, line, nameFont, 0, lineY, WHITE, 1);
			lineY += nameSize * 1.15;
		}

		String value = item.getValue() > 0 ? compact(item.getValue()) + " gp" : "-";
		drawText(g, value, font(true, nameSize, false), 0, ch / 2.0 - nameSize * 0.7, item.getValue() > 0 ? GOLD_TEXT : MUTED_TEXT, 1);
		g.dispose();
		return card;
	}

	// ------------------------------------------------------------------------------------------
	// Text
	// ------------------------------------------------------------------------------------------

	private Font font(boolean bold, double size, boolean tracked)
	{
		int px = (int) Math.round(size);
		int key = (px << 2) | (bold ? 1 : 0) | (tracked ? 2 : 0);
		Font font = fonts.get(key);
		if (font == null)
		{
			Font base = bold ? options.getBoldFont() : options.getRegularFont();
			if (base == null)
			{
				base = new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, 16);
			}
			font = base.deriveFont((float) px);
			if (tracked)
			{
				Map<TextAttribute, Object> attributes = new HashMap<>();
				attributes.put(TextAttribute.TRACKING, 0.12f);
				font = font.deriveFont(attributes);
			}
			fonts.put(key, font);
		}
		return font;
	}

	/** Draws text centred on x with its baseline at y, over a dark drop shadow. */
	private void drawText(Graphics2D g, String text, Font font, double x, double y, int rgb, double alpha)
	{
		alpha = Easing.clamp01(alpha);
		if (alpha < 0.02 || text.isEmpty())
		{
			return;
		}
		g.setFont(font);
		int width = g.getFontMetrics().stringWidth(text);
		int tx = (int) Math.round(x - width / 2.0);
		int ty = (int) Math.round(y);
		int offset = Math.max(1, Math.round(font.getSize() / 22f));
		g.setColor(palette.color(BLACK, alpha * 0.85));
		g.drawString(text, tx + offset, ty + offset);
		g.setColor(palette.color(rgb, alpha));
		g.drawString(text, tx, ty);
	}

	/** Splits a name over at most two lines, shortening the second if it still does not fit. */
	static String[] wrap(String text, FontMetrics metrics, int maxWidth)
	{
		if (metrics.stringWidth(text) <= maxWidth)
		{
			return new String[]{text};
		}
		String[] words = text.split(" ");
		StringBuilder first = new StringBuilder();
		int i = 0;
		for (; i < words.length; i++)
		{
			String candidate = first.length() == 0 ? words[i] : first + " " + words[i];
			if (first.length() > 0 && metrics.stringWidth(candidate) > maxWidth)
			{
				break;
			}
			first.setLength(0);
			first.append(candidate);
		}
		if (i >= words.length)
		{
			return new String[]{first.toString()};
		}
		StringBuilder second = new StringBuilder();
		for (; i < words.length; i++)
		{
			second.append(second.length() == 0 ? "" : " ").append(words[i]);
		}
		String rest = second.toString();
		if (metrics.stringWidth(rest) > maxWidth)
		{
			while (rest.length() > 1 && metrics.stringWidth(rest + "..") > maxWidth)
			{
				rest = rest.substring(0, rest.length() - 1);
			}
			rest = rest.trim() + "..";
		}
		return new String[]{first.toString(), rest};
	}

	/** 1234 -> 1,234; 45200 -> 45.2K; 1230000 -> 1.23M. */
	static String compact(long value)
	{
		if (value < 10_000)
		{
			return NumberFormat.getIntegerInstance(Locale.US).format(value);
		}
		if (value < 100_000)
		{
			return String.format(Locale.US, "%.1fK", value / 1_000.0);
		}
		if (value < 1_000_000)
		{
			return (value / 1_000) + "K";
		}
		if (value < 1_000_000_000)
		{
			return String.format(Locale.US, "%.2fM", value / 1_000_000.0);
		}
		return String.format(Locale.US, "%.2fB", value / 1_000_000_000.0);
	}
}
