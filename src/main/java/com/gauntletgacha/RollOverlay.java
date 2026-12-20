package com.gauntletgacha;

import com.gauntletgacha.anim.RollSession;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Covers the whole game canvas while a roll is playing. */
class RollOverlay extends Overlay
{
	private final GauntletGachaPlugin plugin;
	private final GauntletGachaConfig config;
	private final Client client;

	@Inject
	RollOverlay(GauntletGachaPlugin plugin, GauntletGachaConfig config, Client client)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(PRIORITY_HIGHEST);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		RollSession session = plugin.getSession();
		if (session == null)
		{
			return null;
		}
		int autoClose = config.autoCloseSeconds();
		if (session.isClosed() || (autoClose > 0 && session.summarySeconds() > autoClose))
		{
			plugin.endSession(session);
			return null;
		}
		session.render(graphics, client.getCanvasWidth(), client.getCanvasHeight());
		return null;
	}
}
