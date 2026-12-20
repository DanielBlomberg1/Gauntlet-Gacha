package com.gauntletgacha;

import com.gauntletgacha.anim.Cue;
import com.gauntletgacha.anim.CueListener;
import com.gauntletgacha.anim.RollRenderer;
import com.gauntletgacha.anim.RollSession;
import com.gauntletgacha.model.Tier;
import com.gauntletgacha.sound.SoundSynth;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Plays the loot roll in a plain window, with sound, so the animation can be watched and tuned
 * without logging into the game. Item icons are stand-ins.
 *
 * Run this class's main method from your IDE. Arguments are optional: a roll name (common,
 * uncommon, rare, epic, legendary, pet or jackpot) and -c for the Corrupted Gauntlet.
 * <p>
 * Keys: 1-5 roll Common..Legendary, 6 pet, 7 jackpot, C toggle Corrupted, R or Space replay,
 * M mute, click to skip or close.
 */
public final class PreviewWindow extends JPanel
{
	private static final String[] ROLLS = {"common", "uncommon", "rare", "epic", "legendary", "pet", "jackpot"};

	private String tier;
	private boolean corrupted;
	private boolean muted;
	private RollSession session;

	private PreviewWindow(String tier, boolean corrupted)
	{
		this.tier = tier;
		this.corrupted = corrupted;
		setPreferredSize(new Dimension(1280, 720));
		setFocusable(true);
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				requestFocusInWindow();
				if (session == null)
				{
					roll();
				}
				else
				{
					session.advance();
				}
			}
		});
		addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				int index = e.getKeyCode() - KeyEvent.VK_1;
				if (index >= 0 && index < ROLLS.length)
				{
					PreviewWindow.this.tier = ROLLS[index];
					roll();
				}
				else if (e.getKeyCode() == KeyEvent.VK_C)
				{
					PreviewWindow.this.corrupted = !PreviewWindow.this.corrupted;
					roll();
				}
				else if (e.getKeyCode() == KeyEvent.VK_R || e.getKeyCode() == KeyEvent.VK_SPACE)
				{
					roll();
				}
				else if (e.getKeyCode() == KeyEvent.VK_M)
				{
					muted = !muted;
				}
				else if (e.getKeyCode() == KeyEvent.VK_ESCAPE && session != null)
				{
					session.advance();
				}
			}
		});
		new Timer(10, e -> repaint()).start();
		roll();
	}

	private void roll()
	{
		CueListener listener = (cue, cueTier) ->
		{
			if (!muted)
			{
				play(cue, cueTier);
			}
		};
		session = new RollSession(new RollRenderer(PreviewData.roll(tier, corrupted), PreviewData.options(), listener), 1.0, false);
	}

	private static void play(Cue cue, Tier tier)
	{
		byte[] wav;
		switch (cue)
		{
			case STRIKE:
				wav = SoundSynth.bowl();
				break;
			case SUMMON:
				wav = SoundSynth.summon();
				break;
			case PULSE:
				wav = SoundSynth.pulse(tier.ordinal());
				break;
			case FAKEOUT:
				wav = SoundSynth.fakeout();
				break;
			case SHATTER:
				wav = SoundSynth.shatter(tier.ordinal());
				break;
			case REVEAL:
				wav = SoundSynth.reveal(tier.ordinal());
				break;
			default:
				wav = SoundSynth.summary();
				break;
		}
		new Thread(() ->
		{
			try
			{
				Clip clip = AudioSystem.getClip();
				clip.open(AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav)));
				clip.addLineListener(event ->
				{
					if (event.getType() == LineEvent.Type.STOP)
					{
						clip.close();
					}
				});
				clip.start();
			}
			catch (Exception e)
			{
				System.err.println("No sound: " + e);
			}
		}, "preview-sound").start();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics;
		PreviewData.paintFakeGame(g, getWidth(), getHeight());
		if (session != null && session.isClosed())
		{
			session = null;
		}
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
		if (session != null)
		{
			session.render(g, getWidth(), getHeight());
		}
		else
		{
			g.setColor(Color.WHITE);
			g.drawString("This grey-green area stands in for the game. Click to roll again.", 20, 30);
		}
		g.setColor(new Color(255, 255, 255, 150));
		g.drawString("1 Common  2 Uncommon  3 Rare  4 Epic  5 Legendary  6 Pet  7 Jackpot   |   C corrupted: "
			+ (corrupted ? "on" : "off") + "   R replay   M " + (muted ? "unmute" : "mute") + "   click: skip / close", 20, getHeight() - 12);
	}

	public static void main(String[] args)
	{
		String tier = "legendary";
		boolean corrupted = false;
		for (String arg : args)
		{
			if (arg.equals("-c"))
			{
				corrupted = true;
			}
			else
			{
				tier = arg;
			}
		}
		final String startTier = tier;
		final boolean startCorrupted = corrupted;
		SwingUtilities.invokeLater(() ->
		{
			JFrame frame = new JFrame("Gauntlet Gacha preview");
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			PreviewWindow panel = new PreviewWindow(startTier, startCorrupted);
			frame.setContentPane(panel);
			frame.pack();
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
			panel.requestFocusInWindow();
		});
	}
}
