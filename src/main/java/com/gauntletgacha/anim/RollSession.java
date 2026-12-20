package com.gauntletgacha.anim;

import java.awt.Graphics2D;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One playing roll: owns the clock and turns "the player clicked" into skip or close.
 * <p>
 * {@link #advance()} may be called from any thread; {@link #render} must stay on one thread.
 */
public final class RollSession
{
	/** Input is ignored for this long so that spam-clicking the chest does not skip the roll. */
	private static final double INPUT_GRACE_SECONDS = 0.35;

	private final RollRenderer renderer;
	private final double speed;
	private final long startNanos = System.nanoTime();
	private final AtomicBoolean skipRequested = new AtomicBoolean();
	private volatile double offset;
	private volatile boolean closed;

	/**
	 * @param speed         playback rate; 1 is normal, 2 is twice as fast
	 * @param startAtSummary skip the build-up and open directly on the summary screen
	 */
	public RollSession(RollRenderer renderer, double speed, boolean startAtSummary)
	{
		this.renderer = renderer;
		this.speed = speed;
		if (startAtSummary)
		{
			offset = renderer.getTimeline().summary;
			renderer.skipToSummary();
		}
	}

	private double realSeconds()
	{
		return (System.nanoTime() - startNanos) / 1e9;
	}

	/** Animation time in seconds. */
	public double time()
	{
		return realSeconds() * speed + offset;
	}

	public boolean isClosed()
	{
		return closed;
	}

	/** Seconds the summary screen has been showing, or a negative number if not there yet. */
	public double summarySeconds()
	{
		return (time() - renderer.getTimeline().summary) / speed;
	}

	/** The player pressed something: skip to the summary, or close it if already there. */
	public void advance()
	{
		if (realSeconds() < INPUT_GRACE_SECONDS)
		{
			return;
		}
		double sinceSummary = summarySeconds();
		if (sinceSummary < 0)
		{
			skipRequested.set(true);
		}
		else if (sinceSummary > INPUT_GRACE_SECONDS)
		{
			closed = true;
		}
	}

	public void render(Graphics2D graphics, int width, int height)
	{
		if (skipRequested.getAndSet(false))
		{
			double summary = renderer.getTimeline().summary;
			double now = time();
			if (now < summary)
			{
				offset += summary - now;
				renderer.skipToSummary();
			}
		}
		renderer.render(graphics, width, height, time());
	}
}
