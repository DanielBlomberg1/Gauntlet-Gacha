package com.gauntletgacha;

public enum AnimationSpeed
{
	NORMAL("Normal", 1.0),
	FAST("Fast", 1.5),
	FASTEST("Fastest", 2.25);

	private final String label;
	private final double rate;

	AnimationSpeed(String label, double rate)
	{
		this.label = label;
		this.rate = rate;
	}

	public double getRate()
	{
		return rate;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
