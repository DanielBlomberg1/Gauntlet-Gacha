package com.gauntletgacha.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import lombok.Getter;

/** Everything the animation needs to know about one opened chest. Immutable. */
@Getter
public final class Roll
{
	private static final Comparator<RollItem> BEST_FIRST = Comparator
		.comparing(RollItem::getTier)
		.thenComparingLong(RollItem::getValue)
		.reversed();

	/** Items ordered best first. */
	private final List<RollItem> items;
	private final Tier tier;
	private final boolean corrupted;
	private final long totalValue;
	/** Kill count to show, or 0 if unknown. */
	private final int killCount;
	/** Optional extra line for the summary, e.g. the dry streak. May be null. */
	private final String footnote;
	/** Seed for all cosmetic randomness, so a roll always plays back the same way. */
	private final long seed;

	public Roll(Collection<RollItem> items, Tier tier, boolean corrupted, int killCount, String footnote, long seed)
	{
		List<RollItem> sorted = new ArrayList<>(items);
		sorted.sort(BEST_FIRST);
		this.items = List.copyOf(sorted);
		this.tier = tier;
		this.corrupted = corrupted;
		this.totalValue = sorted.stream().mapToLong(RollItem::getValue).sum();
		this.killCount = killCount;
		this.footnote = footnote;
		this.seed = seed;
	}

	/**
	 * Items that get their own big reveal, in the order they are shown: every item that is
	 * Rare or better, weakest first so the best is the climax. If there are none, the single
	 * best item is shown so that every chest has a payoff.
	 */
	public List<RollItem> getRevealItems()
	{
		List<RollItem> reveals = new ArrayList<>();
		for (RollItem item : items)
		{
			if (item.getTier().atLeast(Tier.RARE))
			{
				reveals.add(0, item);
			}
		}
		if (reveals.isEmpty() && !items.isEmpty())
		{
			reveals.add(items.get(0));
		}
		return reveals;
	}
}
