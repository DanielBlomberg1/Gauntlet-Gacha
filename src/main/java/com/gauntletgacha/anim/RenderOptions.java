package com.gauntletgacha.anim;

import java.awt.Font;
import lombok.Builder;
import lombok.Value;

/** Look-and-feel settings handed to the renderer. */
@Value
@Builder
public class RenderOptions
{
	/** Base fonts; the renderer derives the sizes it needs. */
	Font boldFont;
	Font regularFont;
	/**
	 * 0..1, how much of the game the backdrop hides. Fully opaque is both the best at hiding
	 * the inventory and chat (which would spoil the result) and by far the cheapest to draw.
	 */
	@Builder.Default
	double backdropOpacity = 1.0;
	@Builder.Default
	boolean screenShake = true;
	/** Caps full-screen flashes at a low brightness. */
	@Builder.Default
	boolean reduceFlashing = false;
}
