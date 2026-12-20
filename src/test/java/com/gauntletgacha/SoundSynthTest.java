package com.gauntletgacha;

import com.gauntletgacha.sound.SoundSynth;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SoundSynthTest
{
	private static Map<String, byte[]> allClips()
	{
		Map<String, byte[]> clips = new LinkedHashMap<>();
		clips.put("bowl", SoundSynth.bowl());
		clips.put("summon", SoundSynth.summon());
		clips.put("fakeout", SoundSynth.fakeout());
		clips.put("summary", SoundSynth.summary());
		for (int tier = 0; tier < 5; tier++)
		{
			clips.put("pulse" + tier, SoundSynth.pulse(tier));
			clips.put("shatter" + tier, SoundSynth.shatter(tier));
			clips.put("reveal" + tier, SoundSynth.reveal(tier));
		}
		return clips;
	}

	/** Every clip must be a file Java's own audio system accepts, since that is what plays it. */
	@Test
	public void everyClipIsAValidWavFile() throws Exception
	{
		for (Map.Entry<String, byte[]> clip : allClips().entrySet())
		{
			try (AudioInputStream audio = AudioSystem.getAudioInputStream(new ByteArrayInputStream(clip.getValue())))
			{
				AudioFormat format = audio.getFormat();
				assertEquals(clip.getKey(), 44100f, format.getSampleRate(), 0);
				assertEquals(clip.getKey(), 16, format.getSampleSizeInBits());
				assertEquals(clip.getKey(), 1, format.getChannels());
				double seconds = audio.getFrameLength() / 44100.0;
				assertTrue(clip.getKey() + " length " + seconds, seconds > 0.3 && seconds < 4);
			}
		}
	}

	/** Not silent, never clipping, and ending in silence so that nothing clicks when it stops. */
	@Test
	public void everyClipIsAudibleUnclippedAndEndsQuietly()
	{
		for (Map.Entry<String, byte[]> clip : allClips().entrySet())
		{
			byte[] wav = clip.getValue();
			int peak = 0;
			int last = 0;
			for (int i = 44; i + 1 < wav.length; i += 2)
			{
				int sample = (short) ((wav[i] & 0xFF) | (wav[i + 1] << 8));
				peak = Math.max(peak, Math.abs(sample));
				last = sample;
			}
			assertTrue(clip.getKey() + " is silent", peak > 3000);
			assertTrue(clip.getKey() + " clips", peak < 32000);
			assertTrue(clip.getKey() + " ends abruptly", Math.abs(last) < 400);
		}
	}

	@Test
	public void theBellsClimbAsTheTierDoes()
	{
		// A higher note packs more cycles into the same time, so it crosses zero more often.
		int previous = 0;
		for (int tier = 1; tier < 5; tier++)
		{
			byte[] wav = SoundSynth.pulse(tier);
			int crossings = 0;
			int before = 0;
			for (int i = 44; i + 1 < 44 + 2 * 8000; i += 2)
			{
				int sample = (short) ((wav[i] & 0xFF) | (wav[i + 1] << 8));
				if ((sample >= 0) != (before >= 0))
				{
					crossings++;
				}
				before = sample;
			}
			assertTrue("tier " + tier + " should ring higher than the one below", crossings > previous);
			previous = crossings;
		}
	}
}
