package com.gauntletgacha;

import com.gauntletgacha.anim.RenderOptions;
import com.gauntletgacha.model.Roll;
import com.gauntletgacha.model.RollItem;
import com.gauntletgacha.model.Tier;
import com.gauntletgacha.model.TierResolver;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Made-up chests for the preview window and the tests, with stand-in item icons (the real ones need the game). */
final class PreviewData
{
	private static final TierResolver.Thresholds THRESHOLDS = new TierResolver.Thresholds(150_000, 500_000, 2_000_000, 20_000_000);

	private PreviewData()
	{
	}

	static Roll roll(String tierName, boolean corrupted)
	{
		List<RollItem> items = new ArrayList<>();
		items.add(item(1, "Crystal shard", 9, 0, null, 0x8FE8F0));
		items.add(item(2, "Nature rune", 140, 14_000, null, 0x3FA34D));
		items.add(item(3, "Rune platebody", 2, 76_000, null, 0x5C8F9C));
		items.add(item(4, "Uncut diamond", 12, 24_000, null, 0xE8E8F0));
		String name = tierName.toLowerCase(Locale.ROOT);
		switch (name)
		{
			case "common":
				break;
			case "uncommon":
				items.add(item(5, "Dragon arrow", 95, 170_000, null, 0xC0392B));
				break;
			case "rare":
				items.add(item(6, "Crystal weapon seed", 1, 120_000, Tier.RARE, 0x7FDBFF));
				break;
			case "epic":
				items.add(item(7, "Crystal armour seed", 1, 5_400_000, Tier.EPIC, 0x9AD8E8));
				break;
			case "legendary":
				items.add(item(8, "Enhanced crystal weapon seed", 1, 131_000_000, Tier.LEGENDARY, 0xF2F6FF));
				break;
			case "pet":
				items.add(item(9, "Youngllef", 1, 0, Tier.LEGENDARY, 0xD9534F));
				break;
			case "jackpot":
				items.add(item(10, "Scroll box (elite)", 1, 0, Tier.RARE, 0xD4A017));
				items.add(item(6, "Crystal weapon seed", 1, 120_000, Tier.RARE, 0x7FDBFF));
				items.add(item(7, "Crystal armour seed", 1, 5_400_000, Tier.EPIC, 0x9AD8E8));
				items.add(item(8, "Enhanced crystal weapon seed", 1, 131_000_000, Tier.LEGENDARY, 0xF2F6FF));
				items.add(item(9, "Youngllef", 1, 0, Tier.LEGENDARY, 0xD9534F));
				break;
			default:
				throw new IllegalArgumentException("Unknown tier '" + tierName + "'. Use common, uncommon, rare, epic, legendary, pet or jackpot.");
		}
		Tier tier = TierResolver.forChest(items, THRESHOLDS);
		String footnote = tier.atLeast(Tier.EPIC) ? "Seed after 87 chests!" : "Chests since last armour or enhanced seed: 87";
		return new Roll(items, tier, corrupted, 412, footnote, 1234L);
	}

	/** Plain system fonts; the game's own fonts are only available inside RuneLite. */
	static RenderOptions options()
	{
		return RenderOptions.builder()
			.boldFont(new Font(Font.SANS_SERIF, Font.BOLD, 16))
			.regularFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16))
			.build();
	}

	/** Something busy to stand in for the game, so that it is obvious if any of it shows through. */
	static void paintFakeGame(Graphics2D g, int width, int height)
	{
		g.setPaint(new GradientPaint(0, 0, new Color(0x4A6B3A), width, height, new Color(0x7A6A4A)));
		g.fillRect(0, 0, width, height);
		g.setColor(new Color(0x3E3529));
		g.fillRect(width - 250, height - 340, 250, 340);
		g.fillRect(0, height - 170, 520, 170);
		g.setColor(new Color(0xC8B48A));
		for (int i = 0; i < 28; i++)
		{
			g.fillRect(width - 235 + (i % 4) * 56, height - 325 + (i / 4) * 44, 40, 34);
		}
	}

	private static RollItem item(int id, String name, int quantity, long value, Tier fixedTier, int rgb)
	{
		return new RollItem(id, name, quantity, value, TierResolver.forItem(fixedTier, value, THRESHOLDS), icon(rgb));
	}

	/** A 36x32 blob in the item's colour, the same size as a real inventory icon. */
	private static BufferedImage icon(int rgb)
	{
		BufferedImage image = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		Color base = new Color(rgb);
		g.setColor(base.darker().darker());
		g.fillPolygon(new int[]{18, 30, 26, 10, 6}, new int[]{3, 12, 28, 28, 12}, 5);
		g.setColor(base);
		g.fillPolygon(new int[]{18, 28, 24, 12, 8}, new int[]{5, 13, 26, 26, 13}, 5);
		g.setColor(base.brighter());
		g.fillPolygon(new int[]{18, 12, 8}, new int[]{5, 26, 13}, 3);
		g.dispose();
		return image;
	}
}
