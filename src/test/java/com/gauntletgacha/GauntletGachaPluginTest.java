package com.gauntletgacha;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Starts the RuneLite client with this plugin loaded. Run with: gradlew run */
public class GauntletGachaPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(GauntletGachaPlugin.class);
		RuneLite.main(args);
	}
}
