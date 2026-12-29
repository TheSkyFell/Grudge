# Grudge (working name)

Monsters that keep up with each player. NeoForge 1.21.1.

- **Strength.** 0 with no gear, about 75 in netherite: armor, enchantments and the best weapon at hand, guns (TaCZ) and Ars Nouveau spells included, or what the player's fights have shown. Monsters spawn with more health near strong players, bosses get theirs when a fight starts, and every hit scales by the player it lands on.
- **Invasions.** Waves from data files (`data/<ns>/grudge/invasions/*.json`), started by drinking an item (`data/<ns>/grudge/invasion_drinks/*.json`) or by command, with a storm only the players nearby see.
- **Nemesis.** A monster that kills you comes back for you later, with an answer to the way you fight, until you beat it.

Settings: `serverconfig/grudge-server.toml`. Commands: `/grudge strength`, `/grudge invasion`, `/grudge nemesis`.

Based on [Adaptive Nemesis](https://github.com/LOVE-U987/Adaptive-Nemesis) by U_Love (MIT). See LICENSE.
