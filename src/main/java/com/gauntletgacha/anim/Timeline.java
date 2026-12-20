package com.gauntletgacha.anim;

import com.gauntletgacha.model.Tier;
import java.util.List;

/**
 * When each beat of the animation happens, in seconds from the start. Higher tiers get more
 * colour upgrades and longer holds; a Common chest is over in well under two seconds.
 *
 * <pre>
 * bowl intro -> summon -> charge (one stage per colour, optional fake-out before the last) -> shatter -> reveals -> summary
 * </pre>
 */
public final class Timeline
{
	private static final double[] SHATTER_DURATION = {0.25, 0.35, 0.45, 0.60, 0.90};
	private static final double[] FINAL_HOLD = {0.35, 0.45, 0.50, 0.60, 0.80};
	private static final double[] REVEAL_DURATION = {0.45, 0.70, 1.00, 1.40, 2.00};
	private static final double STAGE_DURATION = 0.50;
	private static final double FAKEOUT_DURATION = 0.60;
	/** The intro is the same length for every tier, so it gives nothing away. */
	private static final double STRIKE_TIME = 0.22;
	private static final double INTRO_DURATION = 1.00;

	/** The singing bowl is struck. */
	public final double strike = STRIKE_TIME;
	/** The crystal starts to rise out of the bowl. */
	public final double summonStart = INTRO_DURATION;

	/** The crystal has finished rising and starts to charge. */
	public final double chargeStart;
	/** stageStart[i] is the moment the crystal takes on tier i's colour. Index 0 is the opening white. */
	public final double[] stageStart;
	/** Start and end of the "it's over... or is it" lull before the final upgrade, or -1 if there is none. */
	public final double fakeoutStart;
	public final double fakeoutEnd;
	public final double shatter;
	/** One entry per reveal item. */
	public final double[] revealStart;
	public final double[] revealDuration;
	/** The summary screen starts here and lasts until dismissed. */
	public final double summary;

	public Timeline(Tier chestTier, List<Tier> revealTiers)
	{
		int n = chestTier.ordinal();
		double t = INTRO_DURATION + (n == 0 ? 0.30 : 0.50);
		chargeStart = t;

		stageStart = new double[n + 1];
		stageStart[0] = t;
		t += n == 0 ? FINAL_HOLD[0] : STAGE_DURATION;

		double fakeStart = -1;
		double fakeEnd = -1;
		for (int i = 1; i <= n; i++)
		{
			boolean last = i == n;
			if (last && chestTier.atLeast(Tier.EPIC))
			{
				fakeStart = t;
				t += FAKEOUT_DURATION;
				fakeEnd = t;
			}
			stageStart[i] = t;
			t += last ? FINAL_HOLD[n] : STAGE_DURATION;
		}
		fakeoutStart = fakeStart;
		fakeoutEnd = fakeEnd;

		shatter = t;
		t += SHATTER_DURATION[n];

		revealStart = new double[revealTiers.size()];
		revealDuration = new double[revealTiers.size()];
		for (int i = 0; i < revealStart.length; i++)
		{
			revealStart[i] = t;
			revealDuration[i] = REVEAL_DURATION[revealTiers.get(i).ordinal()];
			t += revealDuration[i];
		}
		summary = t;
	}

	/** Index of the colour stage showing at time t (0 before the first upgrade). */
	public int stageAt(double t)
	{
		int stage = 0;
		for (int i = 1; i < stageStart.length; i++)
		{
			if (t >= stageStart[i])
			{
				stage = i;
			}
		}
		return stage;
	}

	public int stageCount()
	{
		return stageStart.length;
	}

	public boolean inFakeout(double t)
	{
		return fakeoutStart >= 0 && t >= fakeoutStart && t < fakeoutEnd;
	}

	/** Index of the reveal showing at time t, or -1. */
	public int revealAt(double t)
	{
		for (int i = 0; i < revealStart.length; i++)
		{
			if (t >= revealStart[i] && t < revealStart[i] + revealDuration[i])
			{
				return i;
			}
		}
		return -1;
	}
}
