package com.gauntletgacha;

import com.gauntletgacha.model.Tier;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class UniqueItemTest
{
	@Test
	public void theTopTierIsSharedByTheEnhancedSeedAndThePet()
	{
		assertEquals(Tier.LEGENDARY, UniqueItem.find(ItemID.PRIF_WEAPON_SEED_ENHANCED, "Enhanced crystal weapon seed").getTier());
		assertEquals(Tier.LEGENDARY, UniqueItem.find(ItemID.GAUNTLETPET, "Youngllef").getTier());
	}

	@Test
	public void seedsAndClues()
	{
		assertEquals(Tier.EPIC, UniqueItem.find(ItemID.PRIF_ARMOUR_SEED, "Crystal armour seed").getTier());
		assertEquals(Tier.RARE, UniqueItem.find(ItemID.CRYSTAL_SEED_OLD, "Crystal weapon seed").getTier());
		// Clues come as many different item ids, so they are also recognised by name.
		assertEquals(UniqueItem.ELITE_SCROLL_BOX, UniqueItem.find(12345, "Clue scroll (elite)"));
		assertEquals(UniqueItem.ELITE_SCROLL_BOX, UniqueItem.find(ItemID.LEAGUE_CLUE_BOX_ELITE, null));
		assertNull(UniqueItem.find(ItemID.NATURERUNE, "Nature rune"));
		assertNull(UniqueItem.find(12345, "Clue scroll (hard)"));
	}

	@Test
	public void onlyTheTwoChaseSeedsEndTheDryStreak()
	{
		assertTrue(UniqueItem.CRYSTAL_ARMOUR_SEED.isEndsDryStreak());
		assertTrue(UniqueItem.ENHANCED_WEAPON_SEED.isEndsDryStreak());
		for (UniqueItem item : new UniqueItem[]{UniqueItem.CRYSTAL_WEAPON_SEED, UniqueItem.YOUNGLLEF, UniqueItem.ELITE_SCROLL_BOX, UniqueItem.GAUNTLET_CAPE})
		{
			assertTrue(item + " should not reset the streak", !item.isEndsDryStreak());
		}
	}
}
