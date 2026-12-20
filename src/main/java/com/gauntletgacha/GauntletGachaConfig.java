package com.gauntletgacha;

import com.gauntletgacha.model.Tier;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(GauntletGachaConfig.GROUP)
public interface GauntletGachaConfig extends Config
{
	String GROUP = "gauntletgacha";

	@ConfigSection(
		name = "Animation",
		description = "When and how the loot roll plays",
		position = 0
	)
	String animationSection = "animation";

	@ConfigItem(
		keyName = "showRegular",
		name = "Gauntlet",
		description = "Play the loot roll for the regular Gauntlet chest",
		section = animationSection,
		position = 0
	)
	default boolean showRegular()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showCorrupted",
		name = "Corrupted Gauntlet",
		description = "Play the loot roll for the Corrupted Gauntlet chest",
		section = animationSection,
		position = 1
	)
	default boolean showCorrupted()
	{
		return true;
	}

	@ConfigItem(
		keyName = "animationSpeed",
		name = "Speed",
		description = "How fast the roll plays",
		section = animationSection,
		position = 2
	)
	default AnimationSpeed animationSpeed()
	{
		return AnimationSpeed.NORMAL;
	}

	@ConfigItem(
		keyName = "minimumTier",
		name = "Show from",
		description = "Chests below this tier do not trigger the loot roll at all",
		section = animationSection,
		position = 3
	)
	default Tier minimumTier()
	{
		return Tier.COMMON;
	}

	@ConfigItem(
		keyName = "fullAnimationTier",
		name = "Full animation from",
		description = "Chests below this tier skip the build-up and open straight on the summary",
		section = animationSection,
		position = 4
	)
	default Tier fullAnimationTier()
	{
		return Tier.COMMON;
	}

	@Range(max = 120)
	@Units(Units.SECONDS)
	@ConfigItem(
		keyName = "autoCloseSeconds",
		name = "Auto-close summary",
		description = "Close the summary by itself after this long. 0 keeps it open until you click or press Esc",
		section = animationSection,
		position = 5
	)
	default int autoCloseSeconds()
	{
		return 0;
	}

	@ConfigSection(
		name = "Tiers",
		description = "How valuable a chest has to be for each tier.<br>"
			+ "Uniques always get their own tier whatever they are worth:<br>"
			+ "Rare: crystal weapon seed, elite clue, Gauntlet cape<br>"
			+ "Epic: crystal armour seed<br>"
			+ "Legendary: enhanced crystal weapon seed, Youngllef",
		position = 1
	)
	String tierSection = "tiers";

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(
		keyName = "uncommonValue",
		name = "Uncommon (gp)",
		description = "Chests worth at least this much are Uncommon (green). 0 disables the tier",
		section = tierSection,
		position = 0
	)
	default int uncommonValue()
	{
		return 150_000;
	}

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(
		keyName = "rareValue",
		name = "Rare (gp)",
		description = "Chests worth at least this much are Rare (blue). 0 leaves the tier to uniques only",
		section = tierSection,
		position = 1
	)
	default int rareValue()
	{
		return 500_000;
	}

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(
		keyName = "epicValue",
		name = "Epic (gp)",
		description = "Chests worth at least this much are Epic (purple). 0 leaves the tier to uniques only",
		section = tierSection,
		position = 2
	)
	default int epicValue()
	{
		return 2_000_000;
	}

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(
		keyName = "legendaryValue",
		name = "Legendary (gp)",
		description = "Chests worth at least this much are Legendary (gold). 0 leaves the tier to uniques only",
		section = tierSection,
		position = 3
	)
	default int legendaryValue()
	{
		return 20_000_000;
	}

	@ConfigSection(
		name = "Look and sound",
		description = "Visual intensity and volume",
		position = 2
	)
	String lookSection = "look";

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "soundVolume",
		name = "Sound volume",
		description = "Volume of the roll's sound effects. 0 turns them off",
		section = lookSection,
		position = 0
	)
	default int soundVolume()
	{
		return 60;
	}

	@Range(min = 50, max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(
		keyName = "backdropOpacity",
		name = "Backdrop",
		description = "How much of the game the backdrop hides. 100% fully hides your inventory and chat,<br>"
			+ "which would otherwise spoil the result, and is also the lightest on your frame rate",
		section = lookSection,
		position = 1
	)
	default int backdropOpacity()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "screenShake",
		name = "Screen shake",
		description = "Shake the screen on upgrades and when the crystal shatters",
		section = lookSection,
		position = 2
	)
	default boolean screenShake()
	{
		return true;
	}

	@ConfigItem(
		keyName = "reduceFlashing",
		name = "Reduce flashing",
		description = "Dim the full-screen flashes",
		section = lookSection,
		position = 3
	)
	default boolean reduceFlashing()
	{
		return false;
	}
}
