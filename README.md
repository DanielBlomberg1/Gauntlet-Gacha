# Gauntlet Gacha

A RuneLite plugin that turns opening the Gauntlet reward chest into a full-screen, gacha-style
loot reveal.

![Elven crystal singers around a singing bowl as the crystal charges](readme.png)

When you open the chest the screen goes dark. Elven crystal singers stand around a singing
bowl; the bowl is struck, rings out, and a crystal rises from it. The crystal charges and climbs
through the tier colours until it reaches the one your chest is worth, then shatters and reveals
your loot, followed by a summary of everything you got.

## Tiers

A chest's tier is the highest of its total value and any unique in it.

| Tier | Colour | Uniques | Default value |
|---|---|---|---|
| Common | white | | below 150k |
| Uncommon | green | | 150k+ |
| Rare | blue | crystal weapon seed, elite clue, Gauntlet cape | 500k+ |
| Epic | purple | crystal armour seed | 2m+ |
| Legendary | gold | enhanced crystal weapon seed, Youngllef | 20m+ |

Better tiers get a longer build-up. Epic and Legendary rolls also get a fake-out, where the
crystal appears to run out of energy just before the final upgrade, and Legendary rolls get a
pillar of light. Every Rare-or-better item gets its own reveal, weakest first.

## Using it

- Click, or press Esc, Space or Enter, to skip to the summary. Do it again to close.
- While a roll is on screen, clicks do not reach the game.
- Type `::gauntletroll <tier>` in chat to preview a roll with made-up loot. `<tier>` is one of
  `common`, `uncommon`, `rare`, `epic`, `legendary`, `pet` or `jackpot`; add `-c` for the
  Corrupted Gauntlet's colours. Previews do not touch your kill count or dry streak.

## Settings

- **Animation**: turn it on or off for the regular and Corrupted Gauntlet separately, playback
  speed, the lowest tier that triggers a roll, the lowest tier that gets the full build-up
  (anything below opens straight on the summary), and auto-closing the summary.
- **Tiers**: the value each tier starts at.
- **Look and sound**: sound volume, backdrop opacity, screen shake, and reduced flashing.

The summary also shows your kill count (read from the Chat Commands plugin, if it is on) and how
many chests you have opened since your last crystal armour seed or enhanced weapon seed. That
count starts when you install the plugin.

## Building and previewing

Needs a JDK from 11 to 21 to build (Gradle 8.10 does not run on newer ones).

| Command | What it does |
|---|---|
| `gradlew run` | Starts RuneLite with the plugin loaded. Log in through the Jagex Accounts button in the sidebar. |
| `gradlew test` | Runs the unit tests. |

To watch the animation without the game, run the `main` method of `PreviewWindow` (in
`src/test`) from your IDE. It plays rolls in a plain window, with sound, using stand-in item
icons. Keys: `1`-`5` tiers, `6` pet, `7` jackpot, `C` corrupted, `R` replay, `M` mute.

## How it is put together

- `anim/RollRenderer` draws everything. It only needs a `Graphics2D`, a canvas size and a time,
  which is why the same code runs in RuneLite and in the preview window.
- `anim/Timeline` decides when each beat happens for a given tier.
- `anim/ElfChoir` draws the singers; `anim/Palette` caches colours and glow images.
- `sound/SoundSynth` generates every sound effect in code, so the plugin ships no audio files.
- `GauntletGachaPlugin` listens for the chest's loot, works out the tiers and starts a roll.

All artwork is drawn in code; the only images used are the game's own item icons.

## Credits

The way the chest's loot is detected follows
[Gauntlet Chest Popup](https://github.com/ldavid432/gauntlet-loot-popup) by ldavid432
(BSD 2-Clause).

## Licence

BSD 2-Clause. See [LICENSE](LICENSE).
