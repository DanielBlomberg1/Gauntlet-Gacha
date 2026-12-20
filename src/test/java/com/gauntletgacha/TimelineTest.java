package com.gauntletgacha;

import com.gauntletgacha.anim.Timeline;
import com.gauntletgacha.model.Tier;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class TimelineTest
{
	private static Timeline timeline(Tier tier)
	{
		return new Timeline(tier, Collections.singletonList(tier));
	}

	@Test
	public void beatsHappenInOrder()
	{
		for (Tier tier : Tier.values())
		{
			Timeline tl = timeline(tier);
			assertTrue(tl.strike < tl.summonStart);
			assertTrue(tl.summonStart < tl.chargeStart);
			assertEquals(tl.chargeStart, tl.stageStart[0], 1e-9);
			for (int i = 1; i < tl.stageStart.length; i++)
			{
				assertTrue(tier + " stage " + i, tl.stageStart[i] > tl.stageStart[i - 1]);
			}
			assertTrue(tl.shatter > tl.stageStart[tl.stageStart.length - 1]);
			assertTrue(tl.revealStart[0] > tl.shatter);
			assertEquals(tl.revealStart[0] + tl.revealDuration[0], tl.summary, 1e-9);
		}
	}

	@Test
	public void oneColourStagePerTier()
	{
		for (Tier tier : Tier.values())
		{
			assertEquals(tier.ordinal() + 1, timeline(tier).stageCount());
		}
	}

	@Test
	public void introIsTheSameForEveryTierSoItGivesNothingAway()
	{
		Timeline common = timeline(Tier.COMMON);
		for (Tier tier : Tier.values())
		{
			assertEquals(common.strike, timeline(tier).strike, 1e-9);
			assertEquals(common.summonStart, timeline(tier).summonStart, 1e-9);
		}
	}

	@Test
	public void betterTiersTakeLonger()
	{
		double previous = 0;
		for (Tier tier : Tier.values())
		{
			double summary = timeline(tier).summary;
			assertTrue(tier + " should be longer than the tier below", summary > previous);
			previous = summary;
		}
		assertTrue("a common chest must stay quick", timeline(Tier.COMMON).summary < 2.6);
		assertTrue("a legendary chest must not drag", timeline(Tier.LEGENDARY).summary < 8.5);
	}

	@Test
	public void onlyEpicAndAboveGetTheFakeOut()
	{
		assertTrue(timeline(Tier.COMMON).fakeoutStart < 0);
		assertTrue(timeline(Tier.UNCOMMON).fakeoutStart < 0);
		assertTrue(timeline(Tier.RARE).fakeoutStart < 0);
		for (Tier tier : new Tier[]{Tier.EPIC, Tier.LEGENDARY})
		{
			Timeline tl = timeline(tier);
			assertTrue(tl.fakeoutStart > 0);
			// It ends exactly when the final colour arrives.
			assertEquals(tl.stageStart[tier.ordinal()], tl.fakeoutEnd, 1e-9);
			assertTrue(tl.inFakeout((tl.fakeoutStart + tl.fakeoutEnd) / 2));
			assertFalse(tl.inFakeout(tl.fakeoutEnd));
		}
	}

	@Test
	public void stageAtFollowsTheUpgrades()
	{
		Timeline tl = timeline(Tier.LEGENDARY);
		assertEquals(0, tl.stageAt(0));
		assertEquals(0, tl.stageAt(tl.stageStart[1] - 0.001));
		assertEquals(1, tl.stageAt(tl.stageStart[1]));
		assertEquals(4, tl.stageAt(tl.shatter));
	}

	@Test
	public void everyRevealGetsItsOwnSlot()
	{
		Timeline tl = new Timeline(Tier.LEGENDARY, Arrays.asList(Tier.RARE, Tier.EPIC, Tier.LEGENDARY));
		assertEquals(-1, tl.revealAt(tl.shatter));
		assertEquals(0, tl.revealAt(tl.revealStart[0]));
		assertEquals(1, tl.revealAt(tl.revealStart[1] + 0.01));
		assertEquals(2, tl.revealAt(tl.summary - 0.01));
		assertEquals(-1, tl.revealAt(tl.summary));
		assertTrue("better items are shown for longer", tl.revealDuration[2] > tl.revealDuration[0]);
	}
}
