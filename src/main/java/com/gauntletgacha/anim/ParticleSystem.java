package com.gauntletgacha.anim;

import java.awt.BasicStroke;
import java.awt.Graphics2D;

/**
 * Fixed-capacity particle pool. Everything lives in flat arrays so that a frame allocates
 * nothing; when the pool is full new particles are simply dropped.
 */
final class ParticleSystem
{
	/** A glowing dot drawn as a short streak along its direction of travel. */
	static final byte SPARK = 0;
	/** A spinning triangular crystal fragment. */
	static final byte SHARD = 1;

	private final int capacity;
	private final float[] x;
	private final float[] y;
	private final float[] vx;
	private final float[] vy;
	private final float[] life;
	private final float[] maxLife;
	private final float[] size;
	private final float[] rot;
	private final float[] vrot;
	private final float[] gravity;
	private final float[] drag;
	private final int[] rgb;
	private final byte[] kind;
	private int count;

	private final int[] polyX = new int[3];
	private final int[] polyY = new int[3];

	ParticleSystem(int capacity)
	{
		this.capacity = capacity;
		x = new float[capacity];
		y = new float[capacity];
		vx = new float[capacity];
		vy = new float[capacity];
		life = new float[capacity];
		maxLife = new float[capacity];
		size = new float[capacity];
		rot = new float[capacity];
		vrot = new float[capacity];
		gravity = new float[capacity];
		drag = new float[capacity];
		rgb = new int[capacity];
		kind = new byte[capacity];
	}

	void clear()
	{
		count = 0;
	}

	void spawn(byte kind, double x, double y, double vx, double vy, double life, double size, int rgb,
		double gravity, double drag, double rot, double vrot)
	{
		if (count >= capacity || life <= 0)
		{
			return;
		}
		int i = count++;
		this.kind[i] = kind;
		this.x[i] = (float) x;
		this.y[i] = (float) y;
		this.vx[i] = (float) vx;
		this.vy[i] = (float) vy;
		this.life[i] = (float) life;
		this.maxLife[i] = (float) life;
		this.size[i] = (float) size;
		this.rgb[i] = rgb;
		this.gravity[i] = (float) gravity;
		this.drag[i] = (float) drag;
		this.rot[i] = (float) rot;
		this.vrot[i] = (float) vrot;
	}

	void update(double dtSeconds)
	{
		float dt = (float) dtSeconds;
		if (dt <= 0)
		{
			return;
		}
		int i = 0;
		while (i < count)
		{
			life[i] -= dt;
			if (life[i] <= 0)
			{
				// Swap the last live particle into this slot and re-check it.
				int last = --count;
				kind[i] = kind[last];
				x[i] = x[last];
				y[i] = y[last];
				vx[i] = vx[last];
				vy[i] = vy[last];
				life[i] = life[last];
				maxLife[i] = maxLife[last];
				size[i] = size[last];
				rgb[i] = rgb[last];
				gravity[i] = gravity[last];
				drag[i] = drag[last];
				rot[i] = rot[last];
				vrot[i] = vrot[last];
				continue;
			}
			if (drag[i] > 0)
			{
				float k = Math.max(0f, 1f - drag[i] * dt);
				vx[i] *= k;
				vy[i] *= k;
			}
			vy[i] += gravity[i] * dt;
			x[i] += vx[i] * dt;
			y[i] += vy[i] * dt;
			rot[i] += vrot[i] * dt;
			i++;
		}
	}

	void draw(Graphics2D g, Palette palette)
	{
		float lastWidth = -1;
		for (int i = 0; i < count; i++)
		{
			// Full brightness for the first half of the life, then fade out.
			double alpha = Math.min(1.0, 2.0 * life[i] / maxLife[i]);
			g.setColor(palette.color(rgb[i], alpha));
			if (kind[i] == SHARD)
			{
				double s = size[i];
				double a = rot[i];
				for (int k = 0; k < 3; k++)
				{
					// An uneven triangle reads as a sliver of crystal rather than a regular shape.
					double ang = a + k * 2.0944 + (k == 1 ? 0.5 : 0);
					double r = k == 0 ? s * 1.5 : s * 0.7;
					polyX[k] = (int) Math.round(x[i] + Math.cos(ang) * r);
					polyY[k] = (int) Math.round(y[i] + Math.sin(ang) * r);
				}
				g.fillPolygon(polyX, polyY, 3);
			}
			else
			{
				if (size[i] != lastWidth)
				{
					lastWidth = size[i];
					// Butt caps: round ones cost about four times as much to draw and look the same at this size.
					g.setStroke(new BasicStroke(lastWidth, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
				}
				float dx = vx[i] * 0.025f;
				float dy = vy[i] * 0.025f;
				if (dx * dx + dy * dy < size[i] * size[i])
				{
					// Too slow to leave a streak: draw a dot, since a zero-length line draws nothing.
					int s = Math.max(1, Math.round(size[i]));
					g.fillRect(Math.round(x[i] - s / 2f), Math.round(y[i] - s / 2f), s, s);
				}
				else
				{
					g.drawLine(Math.round(x[i]), Math.round(y[i]), Math.round(x[i] - dx), Math.round(y[i] - dy));
				}
			}
		}
	}
}
