package com.gauntletgacha.sound;

import com.gauntletgacha.anim.Cue;
import com.gauntletgacha.model.Tier;
import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.audio.AudioPlayer;

/** Plays the synthesised sound for each animation cue, off the game thread. */
@Slf4j
@Singleton
public class RollSounds
{
	private final AudioPlayer audioPlayer;
	private final ScheduledExecutorService executor;
	private final Map<String, byte[]> clips = new ConcurrentHashMap<>();

	@Inject
	RollSounds(AudioPlayer audioPlayer, ScheduledExecutorService executor)
	{
		this.audioPlayer = audioPlayer;
		this.executor = executor;
	}

	/** Generates every clip in the background so the first roll does not have to wait for them. */
	public void warmUp()
	{
		executor.execute(() ->
		{
			clip(Cue.STRIKE, Tier.COMMON);
			clip(Cue.SUMMON, Tier.COMMON);
			clip(Cue.FAKEOUT, Tier.COMMON);
			clip(Cue.SUMMARY, Tier.COMMON);
			for (Tier tier : Tier.values())
			{
				clip(Cue.PULSE, tier);
				clip(Cue.SHATTER, tier);
				clip(Cue.REVEAL, tier);
			}
		});
	}

	public void clear()
	{
		clips.clear();
	}

	/**
	 * @param volume 0..100
	 */
	public void play(Cue cue, Tier tier, int volume)
	{
		if (volume <= 0)
		{
			return;
		}
		// AudioPlayer takes a gain in decibels; 100% is 0 dB and each halving is about -6 dB.
		float gain = (float) Math.max(-40, 20 * Math.log10(Math.min(100, volume) / 100.0));
		executor.execute(() ->
		{
			try
			{
				audioPlayer.play(new ByteArrayInputStream(clip(cue, tier)), gain);
			}
			catch (Exception e)
			{
				log.debug("Could not play {} sound", cue, e);
			}
		});
	}

	private byte[] clip(Cue cue, Tier tier)
	{
		boolean perTier = cue == Cue.PULSE || cue == Cue.SHATTER || cue == Cue.REVEAL;
		String key = perTier ? cue.name() + tier.ordinal() : cue.name();
		return clips.computeIfAbsent(key, k ->
		{
			switch (cue)
			{
				case STRIKE:
					return SoundSynth.bowl();
				case SUMMON:
					return SoundSynth.summon();
				case PULSE:
					return SoundSynth.pulse(tier.ordinal());
				case FAKEOUT:
					return SoundSynth.fakeout();
				case SHATTER:
					return SoundSynth.shatter(tier.ordinal());
				case REVEAL:
					return SoundSynth.reveal(tier.ordinal());
				default:
					return SoundSynth.summary();
			}
		});
	}
}
