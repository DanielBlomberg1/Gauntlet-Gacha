package com.gauntletgacha.model;

import java.awt.image.BufferedImage;
import lombok.Value;

/** One stack of loot, fully resolved so the renderer never has to touch the game client. */
@Value
public class RollItem
{
	int id;
	String name;
	int quantity;
	/** Total value of the stack in gp; 0 for untradeables. */
	long value;
	Tier tier;
	/** Item icon. May still be loading when first drawn (RuneLite fills it in asynchronously). */
	BufferedImage image;
}
