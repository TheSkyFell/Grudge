# Grudge

Monsters that keep up with each player. NeoForge 1.21.1.

- **Strength.** 0 with no gear, about 75 in netherite: armor, enchantments and the best weapon at hand, guns (TaCZ) and Ars Nouveau spells included, or what the player's fights have shown. Monsters spawn with more health near strong players, bosses get theirs when a fight starts, and every hit scales by the player it lands on.
- **Armed monsters.** From 5% of the zombies, skeletons, piglins and vindicators near players with no gear to 30% near strong ones carry a weapon that fits those players, some a bow. Which weapons: data files `data/<ns>/grudge/arms/*.json`, items or parts to craft one from. They add half of the weapon's damage and drop it 1 time in 50.
- **Invasions.** Waves from data files (`data/<ns>/grudge/invasions/*.json`), started by drinking an item (`data/<ns>/grudge/invasion_drinks/*.json`) or by command, with a storm only the players nearby see.
- **Nemesis.** A monster that kills you comes back for you later, with an answer to the way you fight, until you beat it. It carries weapons of its own that grow with you, and takes out a bow when it can't get to you. At the top level it dodges with a roll, 12 ticks like ParCool's, and climbs up walls of up to 5 blocks; never while it swings. A player without the armor and weapon for a fight only gets taunted, unless they hit it.

Settings: `config/grudge-server.toml`. Commands: `/grudge strength`, `/grudge invasion`, `/grudge nemesis`.

Based on [Adaptive Nemesis](https://github.com/LOVE-U987/Adaptive-Nemesis) by U_Love (MIT). See LICENSE.
