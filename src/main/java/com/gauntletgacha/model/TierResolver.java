package com.gauntletgacha.model;

import java.util.Collection;
import lombok.Value;

/** Decides which tier an item stack and a whole chest belong to. */
public final class TierResolver
{
	/** Minimum gp value for each tier above Common. */
	@Value
	public static class Thresholds
	{
		long uncommon;
		long rare;
		long epic;
		long legendary;
	}

	private TierResolver()
	{
	}

	public static Tier forValue(long gp, Thresholds t)
	{
		if (t.getLegendary() > 0 && gp >= t.getLegendary())
		{
			return Tier.LEGENDARY;
		}
		if (t.getEpic() > 0 && gp >= t.getEpic())
		{
			return Tier.EPIC;
		}
		if (t.getRare() > 0 && gp >= t.getRare())
		{
			return Tier.RARE;
		}
		if (t.getUncommon() > 0 && gp >= t.getUncommon())
		{
			return Tier.UNCOMMON;
		}
		return Tier.COMMON;
	}

	/**
	 * @param fixedTier tier the item always has regardless of price (uniques), or null
	 */
	public static Tier forItem(Tier fixedTier, long stackValue, Thresholds t)
	{
		Tier byValue = forValue(stackValue, t);
		return fixedTier == null ? byValue : fixedTier.max(byValue);
	}

	/** A chest is as good as its best item, or its total value, whichever is higher. */
	public static Tier forChest(Collection<RollItem> items, Thresholds t)
	{
		long total = 0;
		Tier best = Tier.COMMON;
		for (RollItem item : items)
		{
			total += item.getValue();
			best = best.max(item.getTier());
		}
		return best.max(forValue(total, t));
	}
}
