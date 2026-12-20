package com.gauntletgacha;

import com.gauntletgacha.anim.Cue;
import com.gauntletgacha.anim.RollRenderer;
import com.gauntletgacha.anim.Timeline;
import com.gauntletgacha.model.Roll;
import com.gauntletgacha.model.Tier;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Plays whole rolls off-screen and checks what happened, since nobody is watching a test run. */
public class RollRendererTest
{
	private static final String[] ROLLS = {"common", "uncommon", "rare", "epic", "legendary", "pet", "jackpot"};

	private static final class Playback
	{
		final List<Cue> cues = new ArrayList<>();
		final List<Tier> cueTiers = new ArrayList<>();
		BufferedImage frame;
		RollRenderer renderer;
	}

	private static Playback start(String name, boolean corrupted, int width, int height)
	{
		Playback playback = new Playback();
		Roll roll = PreviewData.roll(name, corrupted);
		playback.renderer = new RollRenderer(roll, PreviewData.options(), (cue, tier) ->
		{
			playback.cues.add(cue);
			playback.cueTiers.add(tier);
		});
		playback.frame = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		return playback;
	}

	private static void play(Playback playback, double from, double to)
	{
		for (double t = from; t <= to; t += 1 / 30.0)
		{
			Graphics2D g = playback.frame.createGraphics();
			playback.renderer.render(g, playback.frame.getWidth(), playback.frame.getHeight(), t);
			g.dispose();
		}
	}

	private static int count(List<Cue> cues, Cue wanted)
	{
		return Collections.frequency(cues, wanted);
	}

	@Test
	public void everyRollPlaysThroughAndFiresItsCuesInOrder()
	{
		for (String name : ROLLS)
		{
			for (boolean corrupted : new boolean[]{false, true})
			{
				Playback playback = start(name, corrupted, 640, 360);
				Roll roll = PreviewData.roll(name, corrupted);
				Timeline tl = playback.renderer.getTimeline();
				play(playback, 0, tl.summary + 1.5);

				List<Cue> cues = playback.cues;
				assertEquals(name, Cue.STRIKE, cues.get(0));
				assertEquals(name, Cue.SUMMON, cues.get(1));
				assertEquals(name, Cue.SUMMARY, cues.get(cues.size() - 1));
				assertEquals(name, 1, count(cues, Cue.SHATTER));
				assertEquals(name + ": one colour upgrade per tier above common", roll.getTier().ordinal(), count(cues, Cue.PULSE));
				assertEquals(name, roll.getRevealItems().size(), count(cues, Cue.REVEAL));
				assertEquals(name, roll.getTier().atLeast(Tier.EPIC) ? 1 : 0, count(cues, Cue.FAKEOUT));
				assertTrue(name, cues.indexOf(Cue.SHATTER) < cues.indexOf(Cue.REVEAL));

				// The upgrades climb one tier at a time and end on the chest's own tier.
				Tier expected = Tier.COMMON;
				for (int i = 0; i < cues.size(); i++)
				{
					if (cues.get(i) == Cue.PULSE)
					{
						expected = Tier.values()[expected.ordinal() + 1];
						assertEquals(name, expected, playback.cueTiers.get(i));
					}
				}
				assertEquals(name, roll.getTier(), expected);
			}
		}
	}

	@Test
	public void skippingGoesStraightToTheSummaryWithoutReplayingWhatWasMissed()
	{
		Playback playback = start("legendary", true, 640, 360);
		Timeline tl = playback.renderer.getTimeline();
		play(playback, 0, tl.chargeStart + 0.1);
		playback.cues.clear();

		playback.renderer.skipToSummary();
		play(playback, tl.summary, tl.summary + 1);
		assertEquals(Collections.singletonList(Cue.SUMMARY), playback.cues);
	}

	@Test
	public void theSummaryActuallyDrawsSomething()
	{
		Playback playback = start("epic", false, 640, 360);
		Timeline tl = playback.renderer.getTimeline();
		play(playback, 0, tl.summary + 1.5);

		int lit = 0;
		for (int y = 0; y < 360; y += 4)
		{
			for (int x = 0; x < 640; x += 4)
			{
				int rgb = playback.frame.getRGB(x, y);
				if (((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF) > 200)
				{
					lit++;
				}
			}
		}
		assertTrue("expected cards and text on screen, found " + lit + " bright samples", lit > 300);
	}

	/**
	 * RuneLite hands overlays a graphics object that is already clipped to the game canvas,
	 * unlike a bare off-screen image. Anything that changes the clip has to put it back
	 * exactly, or everything drawn afterwards is cut off.
	 */
	@Test
	public void coversTheWholeCanvasWhenTheGraphicsArrivesClipped()
	{
		int width = 640;
		int height = 360;
		int gameColour = 0xFF00FF;
		for (String name : new String[]{"common", "legendary"})
		{
			Playback playback = start(name, true, width, height);
			Timeline tl = playback.renderer.getTimeline();
			double end = tl.summary + 1;
			for (double t = 0; t <= end; t += 1 / 30.0)
			{
				Graphics2D g = playback.frame.createGraphics();
				g.setColor(new java.awt.Color(gameColour));
				g.fillRect(0, 0, width, height);
				g.setClip(0, 0, width, height);
				playback.renderer.render(g, width, height, t);
				g.dispose();

				// Once the fade-in is over, none of the game may show through anywhere,
				// including the strips under the black bars at the top and bottom.
				if (t < 0.5)
				{
					continue;
				}
				for (int y = 0; y < height; y += 7)
				{
					for (int x = 0; x < width; x += 7)
					{
						int rgb = playback.frame.getRGB(x, y) & 0xFFFFFF;
						if (rgb == gameColour)
						{
							throw new AssertionError(String.format("%s: the game shows through at (%d, %d) at t=%.2fs", name, x, y, t));
						}
					}
				}
			}
		}
	}

	@Test
	public void survivesAwkwardCanvasSizes()
	{
		int[][] sizes = {{765, 503}, {320, 240}, {200, 900}, {3840, 400}, {1, 1}};
		for (int[] size : sizes)
		{
			Playback playback = start("jackpot", true, size[0], size[1]);
			play(playback, 0, playback.renderer.getTimeline().summary + 0.5);
		}
	}
}
