package com.gauntletgacha;

import com.gauntletgacha.model.Tier;
import java.util.Locale;
import lombok.Getter;
import net.runelite.api.gameval.ItemID;

/** Gauntlet drops whose tier is fixed by what they are rather than by their price. */
@Getter
enum UniqueItem
{
	CRYSTAL_WEAPON_SEED(ItemID.CRYSTAL_SEED_OLD, Tier.RARE, false),
	CRYSTAL_ARMOUR_SEED(ItemID.PRIF_ARMOUR_SEED, Tier.EPIC, true),
	ENHANCED_WEAPON_SEED(ItemID.PRIF_WEAPON_SEED_ENHANCED, Tier.LEGENDARY, true),
	YOUNGLLEF(ItemID.GAUNTLETPET, Tier.LEGENDARY, false),
	ELITE_SCROLL_BOX(ItemID.LEAGUE_CLUE_BOX_ELITE, Tier.RARE, false),
	GAUNTLET_CAPE(ItemID.GAUNTLET_CRYSTALLINE_CAPE, Tier.RARE, false);

	private final int itemId;
	private final Tier tier;
	/** Whether getting this resets the "chests since last seed" counter. */
	private final boolean endsDryStreak;

	UniqueItem(int itemId, Tier tier, boolean endsDryStreak)
	{
		this.itemId = itemId;
		this.tier = tier;
		this.endsDryStreak = endsDryStreak;
	}

	/**
	 * @param name the item's name, used to recognise elite clues, which come as many different
	 *             item ids
	 */
	static UniqueItem find(int itemId, String name)
	{
		for (UniqueItem item : values())
		{
			if (item.itemId == itemId)
			{
				return item;
			}
		}
		if (name != null)
		{
			String lower = name.toLowerCase(Locale.ROOT);
			if (lower.equals("clue scroll (elite)") || lower.equals("scroll box (elite)"))
			{
				return ELITE_SCROLL_BOX;
			}
		}
		return null;
	}
}
