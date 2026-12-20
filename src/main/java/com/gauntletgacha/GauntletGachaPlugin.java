package com.gauntletgacha;

import com.gauntletgacha.anim.CueListener;
import com.gauntletgacha.anim.RenderOptions;
import com.gauntletgacha.anim.RollRenderer;
import com.gauntletgacha.anim.RollSession;
import com.gauntletgacha.model.Roll;
import com.gauntletgacha.model.RollItem;
import com.gauntletgacha.model.Tier;
import com.gauntletgacha.model.TierResolver;
import com.gauntletgacha.sound.RollSounds;
import com.google.inject.Provides;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Gauntlet Gacha",
	description = "Gacha-style full-screen loot reveal when you open the Gauntlet reward chest",
	tags = {"gauntlet", "loot", "chest", "gacha", "animation", "hunllef", "hunlef", "corrupted"}
)
public class GauntletGachaPlugin extends Plugin
{
	private static final String HUNLLEF = "Crystalline Hunllef";
	private static final String CORRUPTED_HUNLLEF = "Corrupted Hunllef";
	/** Type "::gauntletroll legendary" (optionally with -c) in chat to preview a roll. */
	private static final String PREVIEW_COMMAND = "gauntletroll";

	@Inject
	private Client client;

	@Inject
	private ItemManager itemManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private MouseManager mouseManager;

	@Inject
	private KeyManager keyManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private GauntletGachaConfig config;

	@Inject
	private RollOverlay overlay;

	@Inject
	private RollSounds sounds;

	/** The roll on screen, or null. Written on the client thread, read by the input listeners. */
	@Getter
	private volatile RollSession session;

	private int lastLootTick = -10;

	@Provides
	GauntletGachaConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(GauntletGachaConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		mouseManager.registerMouseListener(mouseListener);
		keyManager.registerKeyListener(keyListener);
		sounds.warmUp();
	}

	@Override
	protected void shutDown()
	{
		session = null;
		overlayManager.remove(overlay);
		mouseManager.unregisterMouseListener(mouseListener);
		keyManager.unregisterKeyListener(keyListener);
		sounds.clear();
	}

	void endSession(RollSession ended)
	{
		if (session == ended)
		{
			session = null;
		}
	}

	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		if (event.getComposition() == null || event.getComposition().getName() == null)
		{
			return;
		}
		handleLoot(Text.removeTags(event.getComposition().getName()), event.getItems());
	}

	/** Fallback for when the loot arrives through the Loot Tracker plugin instead. */
	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		if (event.getName() != null)
		{
			handleLoot(event.getName(), event.getItems());
		}
	}

	private void handleLoot(String source, Collection<ItemStack> items)
	{
		boolean corrupted = CORRUPTED_HUNLLEF.equals(source);
		if (!corrupted && !HUNLLEF.equals(source))
		{
			return;
		}
		// With Loot Tracker on, the same chest is announced twice in the same tick.
		int tick = client.getTickCount();
		if (Math.abs(tick - lastLootTick) <= 1)
		{
			return;
		}
		lastLootTick = tick;

		if (items == null || items.isEmpty() || !(corrupted ? config.showCorrupted() : config.showRegular()))
		{
			return;
		}
		start(buildRoll(items, corrupted, true, Tier.COMMON));
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (!PREVIEW_COMMAND.equalsIgnoreCase(event.getCommand()))
		{
			return;
		}
		String tierName = "legendary";
		boolean corrupted = false;
		for (String argument : event.getArguments())
		{
			if (argument.equalsIgnoreCase("-c") || argument.equalsIgnoreCase("corrupted"))
			{
				corrupted = true;
			}
			else
			{
				tierName = argument.toLowerCase(Locale.ROOT);
			}
		}

		List<ItemStack> items = new ArrayList<>();
		items.add(new ItemStack(ItemID.PRIF_CRYSTAL_SHARD, 9));
		items.add(new ItemStack(ItemID.NATURERUNE, 140));
		// The id after an item's is its banknote form.
		items.add(new ItemStack(ItemID.RUNE_PLATEBODY + 1, 2));
		items.add(new ItemStack(ItemID.UNCUT_DIAMOND + 1, 12));
		Tier forced = Tier.COMMON;
		switch (tierName)
		{
			case "common":
				break;
			case "uncommon":
				items.add(new ItemStack(ItemID.DRAGON_ARROW, 95));
				forced = Tier.UNCOMMON;
				break;
			case "rare":
				items.add(new ItemStack(ItemID.CRYSTAL_SEED_OLD, 1));
				break;
			case "epic":
				items.add(new ItemStack(ItemID.PRIF_ARMOUR_SEED, 1));
				break;
			case "pet":
				items.add(new ItemStack(ItemID.GAUNTLETPET, 1));
				break;
			case "jackpot":
				items.add(new ItemStack(ItemID.LEAGUE_CLUE_BOX_ELITE, 1));
				items.add(new ItemStack(ItemID.CRYSTAL_SEED_OLD, 1));
				items.add(new ItemStack(ItemID.PRIF_ARMOUR_SEED, 1));
				items.add(new ItemStack(ItemID.PRIF_WEAPON_SEED_ENHANCED, 1));
				items.add(new ItemStack(ItemID.GAUNTLETPET, 1));
				break;
			default:
				items.add(new ItemStack(ItemID.PRIF_WEAPON_SEED_ENHANCED, 1));
				break;
		}
		start(buildRoll(items, corrupted, false, forced));
	}

	/**
	 * @param real     false for preview rolls, which must not touch the kill count or dry streak
	 * @param minimum  lowest tier the chest may come out as (previews use it to force a tier)
	 */
	private Roll buildRoll(Collection<ItemStack> stacks, boolean corrupted, boolean real, Tier minimum)
	{
		TierResolver.Thresholds thresholds = new TierResolver.Thresholds(
			config.uncommonValue(), config.rareValue(), config.epicValue(), config.legendaryValue());

		// The same item can be rolled twice; show it as one stack like the inventory does.
		Map<Integer, Integer> merged = new LinkedHashMap<>();
		for (ItemStack stack : stacks)
		{
			merged.merge(stack.getId(), stack.getQuantity(), Integer::sum);
		}

		List<RollItem> items = new ArrayList<>();
		boolean endsDryStreak = false;
		for (Map.Entry<Integer, Integer> entry : merged.entrySet())
		{
			int id = entry.getKey();
			int quantity = entry.getValue();
			ItemComposition composition = itemManager.getItemComposition(id);
			String name = composition.getName();
			long value = itemManager.getItemPrice(id) * quantity;
			UniqueItem unique = UniqueItem.find(id, name);
			BufferedImage image = quantity > 1 || composition.isStackable()
				? itemManager.getImage(id, quantity, true)
				: itemManager.getImage(id);
			Tier tier = TierResolver.forItem(unique == null ? null : unique.getTier(), value, thresholds);
			items.add(new RollItem(id, name, quantity, value, tier, image));
			endsDryStreak |= unique != null && unique.isEndsDryStreak();
		}

		Tier tier = TierResolver.forChest(items, thresholds).max(minimum);
		int killCount = real ? killCount(corrupted) : 0;
		String footnote = real ? updateDryStreak(corrupted, endsDryStreak) : "Preview roll";
		return new Roll(items, tier, corrupted, killCount, footnote, System.nanoTime());
	}

	/** Reads the count the Chat Commands plugin keeps; 0 if it is not available. */
	private int killCount(boolean corrupted)
	{
		try
		{
			Integer count = configManager.getRSProfileConfiguration("killcount", corrupted ? "corrupted gauntlet" : "gauntlet", Integer.class);
			return count == null ? 0 : Math.max(0, count);
		}
		catch (RuntimeException e)
		{
			return 0;
		}
	}

	/** Counts chests opened since the last armour or enhanced seed, per account and per mode. */
	private String updateDryStreak(boolean corrupted, boolean gotSeed)
	{
		String key = corrupted ? "dryStreakCorrupted" : "dryStreakRegular";
		int chests = 1;
		try
		{
			Integer stored = configManager.getRSProfileConfiguration(GauntletGachaConfig.GROUP, key, Integer.class);
			chests = (stored == null ? 0 : Math.max(0, stored)) + 1;
			configManager.setRSProfileConfiguration(GauntletGachaConfig.GROUP, key, gotSeed ? 0 : chests);
		}
		catch (RuntimeException e)
		{
			log.debug("Could not update dry streak", e);
			return null;
		}
		if (gotSeed)
		{
			return chests > 1 ? "Seed after " + chests + " chests!" : "Back-to-back seeds!";
		}
		return "Chests since last armour or enhanced seed: " + chests;
	}

	private void start(Roll roll)
	{
		if (roll.getItems().isEmpty() || !roll.getTier().atLeast(config.minimumTier()))
		{
			return;
		}
		log.debug("Starting {} loot roll with {} items", roll.getTier(), roll.getItems().size());

		RenderOptions options = RenderOptions.builder()
			.boldFont(FontManager.getRunescapeBoldFont())
			.regularFont(FontManager.getRunescapeFont())
			.backdropOpacity(config.backdropOpacity() / 100.0)
			.screenShake(config.screenShake())
			.reduceFlashing(config.reduceFlashing())
			.build();
		int volume = config.soundVolume();
		CueListener listener = (cue, tier) -> sounds.play(cue, tier, volume);
		boolean straightToSummary = !roll.getTier().atLeast(config.fullAnimationTier());
		session = new RollSession(new RollRenderer(roll, options, listener), config.animationSpeed().getRate(), straightToSummary);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			session = null;
		}
	}

	/** While a roll is up it owns the mouse: a click skips or closes, and nothing reaches the game. */
	private final MouseListener mouseListener = new MouseAdapter()
	{
		@Override
		public MouseEvent mousePressed(MouseEvent event)
		{
			RollSession current = session;
			if (current != null)
			{
				if (SwingUtilities.isLeftMouseButton(event))
				{
					current.advance();
				}
				event.consume();
			}
			return event;
		}

		@Override
		public MouseEvent mouseReleased(MouseEvent event)
		{
			if (session != null)
			{
				event.consume();
			}
			return event;
		}

		@Override
		public MouseEvent mouseClicked(MouseEvent event)
		{
			if (session != null)
			{
				event.consume();
			}
			return event;
		}
	};

	private final KeyListener keyListener = new KeyListener()
	{
		@Override
		public void keyPressed(KeyEvent event)
		{
			RollSession current = session;
			if (current == null)
			{
				return;
			}
			int code = event.getKeyCode();
			if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_SPACE || code == KeyEvent.VK_ENTER)
			{
				current.advance();
				event.consume();
			}
		}

		@Override
		public void keyTyped(KeyEvent event)
		{
		}

		@Override
		public void keyReleased(KeyEvent event)
		{
		}
	};
}
