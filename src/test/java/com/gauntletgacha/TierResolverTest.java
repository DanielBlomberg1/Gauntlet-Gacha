package com.gauntletgacha;

import com.gauntletgacha.model.Roll;
import com.gauntletgacha.model.RollItem;
import com.gauntletgacha.model.Tier;
import com.gauntletgacha.model.TierResolver;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class TierResolverTest
{
	private static final TierResolver.Thresholds T = new TierResolver.Thresholds(150_000, 500_000, 2_000_000, 20_000_000);

	private static RollItem item(String name, long value, Tier tier)
	{
		return new RollItem(name.hashCode(), name, 1, value, tier, null);
	}

	@Test
	public void valueThresholds()
	{
		assertEquals(Tier.COMMON, TierResolver.forValue(0, T));
		assertEquals(Tier.COMMON, TierResolver.forValue(149_999, T));
		assertEquals(Tier.UNCOMMON, TierResolver.forValue(150_000, T));
		assertEquals(Tier.RARE, TierResolver.forValue(500_000, T));
		assertEquals(Tier.EPIC, TierResolver.forValue(2_000_000, T));
		assertEquals(Tier.LEGENDARY, TierResolver.forValue(20_000_000, T));
	}

	@Test
	public void aThresholdOfZeroDisablesThatTier()
	{
		TierResolver.Thresholds uniquesOnly = new TierResolver.Thresholds(150_000, 0, 0, 0);
		assertEquals(Tier.UNCOMMON, TierResolver.forValue(999_999_999L, uniquesOnly));
	}

	@Test
	public void uniquesKeepTheirTierWhateverTheyAreWorth()
	{
		// A pet has no price at all.
		assertEquals(Tier.LEGENDARY, TierResolver.forItem(Tier.LEGENDARY, 0, T));
		// A cheap weapon seed is still Rare.
		assertEquals(Tier.RARE, TierResolver.forItem(Tier.RARE, 120_000, T));
		// But a price can lift an item above its fixed tier.
		assertEquals(Tier.EPIC, TierResolver.forItem(Tier.RARE, 3_000_000, T));
		assertEquals(Tier.COMMON, TierResolver.forItem(null, 10_000, T));
	}

	@Test
	public void chestIsItsBestItemOrItsTotal()
	{
		List<RollItem> manySmall = Arrays.asList(
			item("a", 60_000, Tier.COMMON), item("b", 60_000, Tier.COMMON), item("c", 60_000, Tier.COMMON));
		assertEquals("three ordinary stacks add up to an uncommon chest", Tier.UNCOMMON, TierResolver.forChest(manySmall, T));

		List<RollItem> withPet = Arrays.asList(item("a", 10_000, Tier.COMMON), item("Youngllef", 0, Tier.LEGENDARY));
		assertEquals(Tier.LEGENDARY, TierResolver.forChest(withPet, T));
	}

	@Test
	public void rollOrdersItemsBestFirstAndRevealsWeakestFirst()
	{
		Roll roll = new Roll(Arrays.asList(
			item("runes", 14_000, Tier.COMMON),
			item("weapon seed", 120_000, Tier.RARE),
			item("enhanced", 130_000_000, Tier.LEGENDARY),
			item("platebody", 76_000, Tier.COMMON),
			item("armour seed", 5_000_000, Tier.EPIC)), Tier.LEGENDARY, true, 0, null, 1);

		assertEquals("enhanced", roll.getItems().get(0).getName());
		assertEquals("armour seed", roll.getItems().get(1).getName());
		assertEquals("weapon seed", roll.getItems().get(2).getName());
		assertEquals("platebody", roll.getItems().get(3).getName());
		assertEquals(135_210_000L, roll.getTotalValue());

		List<RollItem> reveals = roll.getRevealItems();
		assertEquals(3, reveals.size());
		assertEquals("the climax comes last", "enhanced", reveals.get(2).getName());
		assertEquals("weapon seed", reveals.get(0).getName());
	}

	@Test
	public void anOrdinaryChestStillRevealsItsBestItem()
	{
		Roll roll = new Roll(Arrays.asList(item("runes", 14_000, Tier.COMMON), item("platebody", 76_000, Tier.COMMON)),
			Tier.COMMON, false, 0, null, 1);
		assertEquals(1, roll.getRevealItems().size());
		assertEquals("platebody", roll.getRevealItems().get(0).getName());
	}
}
