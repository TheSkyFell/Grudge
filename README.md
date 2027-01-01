# Grudge

Monsters that keep up with each player. NeoForge 1.21.1.

- **Strength.** 0 with no gear, about 75 in netherite: armor, enchantments and the best weapon at hand, guns (TaCZ) and Ars Nouveau spells included, or what the player's fights have shown. Monsters spawn with more health near strong players, bosses get theirs when a fight starts, and every hit scales by the player it lands on.
- **Armed monsters.** From 5% of the zombies, skeletons, piglins and vindicators near players with no gear to 30% near strong ones carry a weapon that fits those players, some a bow. Which weapons: data files `data/<ns>/grudge/arms/*.json`, items or parts to craft one from. They add half of the weapon's damage and drop it 1 time in 50.
- **Invasions.** Waves from data files (`data/<ns>/grudge/invasions/*.json`), started by drinking an item (`data/<ns>/grudge/invasion_drinks/*.json`) or by command, with a storm only the players nearby see.
- **Nemesis.** A monster that kills you comes back for you later, with an answer to the way you fight, until you beat it. It carries weapons of its own that grow with you, and takes out a bow when it can't get to you. At the top level it dodges with a roll, 12 ticks like ParCool's, and climbs up walls of up to 5 blocks; never while it swings. A player without the armor and weapon for a fight only gets taunted, unless they hit it.
- **It casts.** With Ars Nouveau, from level III: one spell of its kind and up to two it was hit with by you. It winds up for 24 ticks and any hit of yours breaks it. Nothing happens to blocks, a cast does at most 5 + level damage, and a snare holds for 2.5 seconds. Settings: `spells`, `spells_from_level`, `spell_seconds`.
- **It learns you.** From level II it aims arrows and spells at where you will be. It misjudges your speed by up to 90% at first and gets a third better with each level (`aim_error`), and about one shot in seven goes to where you are instead (`stray_shots`). From level III it goes by what you did in its fights: how you turn, when you jump out of the way, how low you are when you eat. It counts and bets on what you do most often, so doing something else beats it. `/grudge nemesis` shows what it has learned. Settings: `aims_ahead_from_level`, `predicts_from_level`.

Settings: `config/grudge-server.toml`. Commands: `/grudge strength`, `/grudge invasion`, `/grudge nemesis`.

Based on [Adaptive Nemesis](https://github.com/LOVE-U987/Adaptive-Nemesis) by U_Love (MIT). See LICENSE.
