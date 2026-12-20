package com.gauntletgacha.anim;

/** Small maths helpers for animation curves and colours. */
final class Easing
{
	private Easing()
	{
	}

	static double clamp01(double v)
	{
		return v < 0 ? 0 : (v > 1 ? 1 : v);
	}

	static double clamp(double v, double lo, double hi)
	{
		return v < lo ? lo : (v > hi ? hi : v);
	}

	static double lerp(double a, double b, double t)
	{
		return a + (b - a) * t;
	}

	/** How far through [start, start + dur] the time t is, clamped to 0..1. */
	static double progress(double t, double start, double dur)
	{
		return dur <= 0 ? (t >= start ? 1 : 0) : clamp01((t - start) / dur);
	}

	static double outCubic(double t)
	{
		double u = 1 - t;
		return 1 - u * u * u;
	}

	static double inCubic(double t)
	{
		return t * t * t;
	}

	static double smooth(double t)
	{
		return t * t * (3 - 2 * t);
	}

	/** Overshoots slightly past 1 before settling; gives a "pop". */
	static double outBack(double t)
	{
		final double c1 = 1.70158;
		final double c3 = c1 + 1;
		double u = t - 1;
		return 1 + c3 * u * u * u + c1 * u * u;
	}

	static int lerpRgb(int a, int b, double t)
	{
		t = clamp01(t);
		int r = (int) Math.round(lerp((a >> 16) & 0xFF, (b >> 16) & 0xFF, t));
		int g = (int) Math.round(lerp((a >> 8) & 0xFF, (b >> 8) & 0xFF, t));
		int bl = (int) Math.round(lerp(a & 0xFF, b & 0xFF, t));
		return (r << 16) | (g << 8) | bl;
	}

	/** Darkens for f below 1, blends towards white for f above 1. */
	static int shade(int rgb, double f)
	{
		if (f <= 1)
		{
			return lerpRgb(0x000000, rgb, f);
		}
		return lerpRgb(rgb, 0xFFFFFF, Math.min(1, f - 1));
	}

	/** Cheap repeatable wobble in -1..1 for shake and jitter. */
	static double noise(double t, double seed)
	{
		return Math.sin(t * 91.7 + seed * 12.9898) * Math.sin(t * 57.3 + seed * 4.1414 + 1.3);
	}
}
