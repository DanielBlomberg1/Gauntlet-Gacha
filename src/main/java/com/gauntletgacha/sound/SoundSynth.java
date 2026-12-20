package com.gauntletgacha.sound;

import java.io.ByteArrayOutputStream;
import java.util.Random;

/**
 * Generates the plugin's sound effects from scratch as WAV data, so no audio files have to be
 * shipped. Everything is built from bell-like tones and filtered noise.
 */
public final class SoundSynth
{
	static final int RATE = 44100;

	private static final double C5 = 523.25;
	private static final double D5 = 587.33;
	private static final double E5 = 659.25;
	private static final double G5 = 783.99;
	private static final double C6 = 1046.50;
	private static final double E6 = 1318.51;
	private static final double G6 = 1567.98;
	private static final double C7 = 2093.00;

	/** Note the crystal rings at when it upgrades to each tier (index 0 is unused). */
	private static final double[] PULSE_NOTE = {C5, E5, G5, C6, E6};
	private static final double[] REVEAL_NOTE = {C5, D5, E5, G5, C6};
	private static final double[][] SHATTER_CHORD = {
		{C5},
		{C5, G5},
		{C5, E5, G5},
		{C5, E5, G5, C6},
		{C5, E5, G5, C6},
	};
	private static final double[] FANFARE = {C5, E5, G5, C6, E6, G6, C7};

	private SoundSynth()
	{
	}

	/**
	 * A struck crystal singing bowl: a soft "ting", then a long hum that slowly wavers because
	 * each of its tones is doubled slightly out of tune.
	 */
	public static byte[] bowl()
	{
		float[] buf = new float[(int) (RATE * 2.8)];
		double f = 261.63;
		for (int i = 0; i < buf.length; i++)
		{
			double s = i / (double) RATE;
			double w = 2 * Math.PI * f * s;
			double tone = Math.sin(w) + Math.sin(w * 1.004)
				+ 0.45 * (Math.sin(w * 2.71) + Math.sin(w * 2.716)) * Math.exp(-s * 0.8)
				+ 0.18 * Math.sin(w * 5.2) * Math.exp(-s * 2.5);
			buf[i] = (float) (tone * (1 - Math.exp(-s * 14)) * Math.exp(-s * 1.15));
		}
		bell(buf, 0, f * 2.71, 0.5, 9);
		return wav(buf, 0.5);
	}

	/** A soft rising whoosh as the crystal appears. */
	public static byte[] summon()
	{
		float[] buf = new float[(int) (RATE * 0.55)];
		Random random = new Random(1);
		double phase = 0;
		double lp = 0;
		for (int i = 0; i < buf.length; i++)
		{
			double p = i / (double) buf.length;
			phase += 2 * Math.PI * (110 * Math.pow(2.4, p)) / RATE;
			lp += (random.nextDouble() * 2 - 1 - lp) * 0.08;
			double env = Math.sin(Math.PI * p);
			buf[i] = (float) (Math.sin(phase) * 0.5 * env + lp * 1.4 * p * env);
		}
		return wav(buf, 0.45);
	}

	/** A bell chime, higher for each tier the crystal climbs to. */
	public static byte[] pulse(int tierOrdinal)
	{
		float[] buf = new float[(int) (RATE * 0.9)];
		double note = PULSE_NOTE[clampTier(tierOrdinal)];
		bell(buf, 0, note, 1.0, 5);
		bell(buf, 0, note / 2, 0.35, 7);
		return wav(buf, 0.55);
	}

	/** A sagging tone, as if the crystal had run out of energy. */
	public static byte[] fakeout()
	{
		float[] buf = new float[(int) (RATE * 0.6)];
		double phase = 0;
		for (int i = 0; i < buf.length; i++)
		{
			double p = i / (double) buf.length;
			double seconds = i / (double) RATE;
			phase += 2 * Math.PI * (392 * Math.pow(0.5, p)) / RATE;
			buf[i] = (float) (Math.sin(phase) * (1 - p) * (1 + 0.3 * Math.sin(2 * Math.PI * 9 * seconds)));
		}
		return wav(buf, 0.3);
	}

	/** The crystal bursting: a crack of noise, a thump and a chord that grows with the tier. */
	public static byte[] shatter(int tierOrdinal)
	{
		int tier = clampTier(tierOrdinal);
		boolean legendary = tier == 4;
		float[] buf = new float[(int) (RATE * (legendary ? 3.4 : 1.3 + 0.15 * tier))];
		Random random = new Random(2);
		double previous = 0;
		double thumpPhase = 0;
		for (int i = 0; i < buf.length; i++)
		{
			double seconds = i / (double) RATE;
			if (seconds < 0.8)
			{
				double white = random.nextDouble() * 2 - 1;
				buf[i] += (float) ((white - previous) * 0.35 * Math.exp(-seconds * 10));
				previous = white;
				thumpPhase += 2 * Math.PI * (40 + 70 * Math.exp(-seconds * 8)) / RATE;
				buf[i] += (float) (Math.sin(thumpPhase) * 0.7 * Math.exp(-seconds * 7));
			}
		}
		for (double note : SHATTER_CHORD[tier])
		{
			bell(buf, 0.02, note, 0.35, legendary ? 1.4 : 3);
		}
		if (legendary)
		{
			for (int i = 0; i < FANFARE.length; i++)
			{
				bell(buf, 0.25 + i * 0.085, FANFARE[i], 0.42, 2.2);
			}
		}
		return wav(buf, 0.5 + 0.08 * tier);
	}

	/** Two rising notes as an item is shown. */
	public static byte[] reveal(int tierOrdinal)
	{
		int tier = clampTier(tierOrdinal);
		float[] buf = new float[(int) (RATE * 0.8)];
		bell(buf, 0, REVEAL_NOTE[tier], 0.8, 5);
		bell(buf, 0.07, REVEAL_NOTE[tier] * 1.5, 0.7, 5);
		return wav(buf, 0.3 + 0.07 * tier);
	}

	/** A low, quiet chime when the summary opens. */
	public static byte[] summary()
	{
		float[] buf = new float[(int) (RATE * 0.7)];
		bell(buf, 0, 392.0, 0.8, 4);
		bell(buf, 0, C5, 0.4, 5);
		return wav(buf, 0.25);
	}

	private static int clampTier(int tierOrdinal)
	{
		return Math.max(0, Math.min(4, tierOrdinal));
	}

	/**
	 * Adds a struck-bell tone: a fundamental plus a few slightly detuned overtones that die away
	 * faster than it does.
	 */
	private static void bell(float[] buf, double start, double freq, double amp, double decay)
	{
		int from = (int) (start * RATE);
		for (int i = from; i < buf.length; i++)
		{
			double s = (i - from) / (double) RATE;
			double attack = 1 - Math.exp(-s * 400);
			double w = 2 * Math.PI * freq * s;
			double tone = Math.sin(w) * Math.exp(-s * decay)
				+ 0.50 * Math.sin(w * 2.0) * Math.exp(-s * decay * 1.6)
				+ 0.25 * Math.sin(w * 3.01) * Math.exp(-s * decay * 2.4)
				+ 0.12 * Math.sin(w * 4.2) * Math.exp(-s * decay * 3.5);
			buf[i] += (float) (amp * attack * tone);
		}
	}

	/** Scales the samples so the loudest hits the given peak, fades the tail out and wraps them as a WAV file. */
	static byte[] wav(float[] samples, double peak)
	{
		float max = 0;
		for (float sample : samples)
		{
			max = Math.max(max, Math.abs(sample));
		}
		double gain = max > 0 ? peak / max : 0;
		int fade = Math.min(samples.length, RATE / 20);
		int dataBytes = samples.length * 2;
		ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataBytes);
		writeAscii(out, "RIFF");
		writeInt(out, 36 + dataBytes);
		writeAscii(out, "WAVE");
		writeAscii(out, "fmt ");
		writeInt(out, 16);
		writeShort(out, 1); // PCM
		writeShort(out, 1); // mono
		writeInt(out, RATE);
		writeInt(out, RATE * 2);
		writeShort(out, 2);
		writeShort(out, 16);
		writeAscii(out, "data");
		writeInt(out, dataBytes);
		for (int i = 0; i < samples.length; i++)
		{
			double tail = Math.min(1.0, (samples.length - i) / (double) fade);
			int value = (int) Math.round(Math.max(-1, Math.min(1, samples[i] * gain * tail)) * 32767);
			writeShort(out, value);
		}
		return out.toByteArray();
	}

	private static void writeAscii(ByteArrayOutputStream out, String text)
	{
		for (int i = 0; i < text.length(); i++)
		{
			out.write(text.charAt(i));
		}
	}

	private static void writeInt(ByteArrayOutputStream out, int value)
	{
		out.write(value & 0xFF);
		out.write((value >> 8) & 0xFF);
		out.write((value >> 16) & 0xFF);
		out.write((value >> 24) & 0xFF);
	}

	private static void writeShort(ByteArrayOutputStream out, int value)
	{
		out.write(value & 0xFF);
		out.write((value >> 8) & 0xFF);
	}
}
