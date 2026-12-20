package com.gauntletgacha.model;

/**
 * Loot rarity tiers, lowest first. The ordinal is used as the number of colour upgrades
 * the crystal goes through before it shatters.
 */
public enum Tier
{
	COMMON("Common", 0xDDE7F2),
	UNCOMMON("Uncommon", 0x4FE07A),
	RARE("Rare", 0x3D8BFF),
	EPIC("Epic", 0xB866FF),
	LEGENDARY("Legendary", 0xFFC233);

	private final String label;
	private final int rgb;

	Tier(String label, int rgb)
	{
		this.label = label;
		this.rgb = rgb;
	}

	public String getLabel()
	{
		return label;
	}

	/** Signature colour as 0xRRGGBB. */
	public int getRgb()
	{
		return rgb;
	}

	public boolean atLeast(Tier other)
	{
		return ordinal() >= other.ordinal();
	}

	public Tier max(Tier other)
	{
		return other.ordinal() > ordinal() ? other : this;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
