package com.gauntletgacha.anim;

import com.gauntletgacha.model.Tier;

@FunctionalInterface
public interface CueListener
{
	CueListener NONE = (cue, tier) -> { };

	/**
	 * @param tier the tier the cue relates to: the new colour for a pulse, the item's tier for a
	 *             reveal, otherwise the chest's tier
	 */
	void onCue(Cue cue, Tier tier);
}
