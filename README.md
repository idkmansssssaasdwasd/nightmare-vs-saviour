# Nightmare Night (Fabric 1.21.11)

A votable, server-side horror event. Players vote, two wheels spin (blue = **Saviour**, red = **Nightmare**) and pick
**creatures**. Everyone is teleported into untouched spruce/taiga forest, the moon is forced full, sleeping is blocked,
and a "NIGHTMARES LEFT" counter ticks down until dawn. Structure inspired by the reference video; the creatures,
mechanics, art and sounds are original takes on public folklore.

> **Status: prototype, uncompiled and unplaytested.** Written and syntax-checked only (the authoring environment can't
> reach Fabric's Maven or run Minecraft). Expect a few mapping/signature fixes on first build - see *Known risk points*.
> Version-sensitive calls are isolated in `McCompat.java`.

## How it plays
1. `/nightmare start` (admin) or a random chance at dusk opens a vote:
   *"A nightmare is coming to invade you, do you accept the nightmare night or do you ignore it?"* with clickable **[Accept] [Ignore]**
   (also `/nightmareAccept`, `/nightmareIgnore`). Progress: `Accept 1/N | Ignore 0/N`.
   More than half accept -> go; accepting becomes impossible -> cancelled; timeout -> accepts must beat ignores.
2. Accepted: time jumps to a full-moon midnight, the daylight cycle freezes, beds say **"Nightmare Night is unskippable."**
3. **Both wheels spin** on every screen (blue line = saviour wheel, red line = nightmare wheel), slow down, tick, and land.
   The wheels land on the *lead* creature of each side; the rest of each roster is drawn at random and announced in chat.
4. Everyone is teleported to one base (original position, dimension, rotation, gamemode saved first). **Players stay players.**
   Your **saviour creatures** (default 2, one shared team) spawn beside you, follow you, and attack nightmares.
   **Nightmares** (default 5) spawn scattered 48-150 blocks away and hunt both players and saviours.
5. Fight with normal Minecraft weapons. Every creature uses its own ability automatically. Friendly fire is off between
   players and saviours. Players who die become spectators.
6. You win by banishing every nightmare or surviving until dawn; you lose if every player falls.
7. Everyone is returned (safe-position checked), creatures and model parts removed, daylight cycle restored.

### Special wave (10 vs 1)
Rare (default 12%) or `/nightmare start special`: **one** powered saviour (4x health, 1.5x damage, Strength III, Resistance III,
Speed II, Regeneration II) against **ten nightmares**, and every player gets temporary buffs (Strength, Speed, Regeneration, Night Vision).

### Creatures
| Saviours (blue) | Ability | Nightmares (red) | Ability |
|---|---|---|---|
| Sasquatch | Forest Roar - knockback + weakness | Wendigo | Famine Howl - hunger, darkness, slow |
| Mothman | Red-Eyed Omen - outlines all nightmares nearby | Banshee (flies) | Death Wail - damage, nausea, blind |
| El Silbón | The Whistle - stun + damage | Kuchisake-Onna | Am I Pretty? - blink behind target |
| Krampus | Chain Lash - yank target into reach | Doppelgänger | Borrowed Place - swap places, vanish |
| Kitsune | Foxfire Veil - vanish + speed | The Hollow Warden (original) | Lights Out - darkness + vanish |

Players hear a **heartbeat** that speeds up as a nightmare closes in, plus random whispers.

## How the custom creatures work (no client mod, no Polymer)
Each creature is an **invisible vanilla mob** (Zombie / Husk / Vex) that provides pathfinding, hitbox and combat, plus **six
`item_display` entities** (head, body, 2 arms, 2 legs) that the server teleports and rotates every 3 ticks (`Creature.java`).
Walking swings the limbs by speed, targets raise the arms, attacks swing the right arm, abilities throw the arms up, and the head
tracks the mob's look direction. The parts are items from the resource pack (`custom_model_data` strings `part_<creature>_<part>`).
The identical approach works on Paper (see `docs/PAPER_PORT.md`), so this Fabric build doubles as a preview of the Paper plugin.

## Commands
| Command | Who | |
|---|---|---|
| `/nightmareAccept`, `/nightmareIgnore` | all | vote |
| `/nightmare start [special]` | op | open a vote now (ignores cooldown) |
| `/nightmare stop` | op | abort and return everyone |
| `/nightmare status` | op | debug state |
| `/nightmare reload` | op | reload `config/nightmare_night.json` |

## Config (`config/nightmare_night.json`)
Chances, cooldown, vote timeout, saviour/nightmare counts per wave, buffs, event/wheel length, search radius, spacing, crowd limits,
taiga preference, creature health/damage/speed, name tags, and four **rig calibration** values (`modelYawOffset`, `limbSign`,
`partBlockLight`, `partSkyLight`). `minPlayers: 1` lets you solo-test.

## Install
**Singleplayer / LAN (simplest):** Java 21, Minecraft **1.21.11** with Fabric Loader ≥0.18.0 and Fabric API in your normal `mods` folder,
plus `nightmare-night-0.1.0.jar`. That's it - the creature models and sounds are bundled in the jar and load automatically.
Create a world with **cheats on** (or Open to LAN with cheats allowed) so `/nightmare start` works. `minPlayers: 1` lets you solo-test.
For LAN, friends need the same jar installed (they only need the models/sounds; the event itself runs on the host).

**Dedicated server:** same jar in the server's `mods` folder. Vanilla players need nothing extra if you host
`NightmareNight-resourcepack.zip` (built by CI) via `server.properties` (`resource-pack`, `resource-pack-sha1`, `require-resource-pack=true`).
Players who install the jar themselves don't need the zip.

## Build
```
gradle wrapper --gradle-version 9.2.1     # once, then commit the wrapper
./gradlew build                            # -> build/libs/nightmare-night-0.1.0.jar
python3 tools/gen_assets.py                # regenerates src/main/resources/assets (Pillow + ffmpeg); already committed
./gradlew runServer                        # dev server
```
GitHub Actions (`.github/workflows/build.yml`) builds the jar (assets included) and the standalone pack zip on every push and attaches both to `v*` releases.

## Safety / robustness
* Return points are written to `config/nightmare_night_state.json` **before** anyone moves (atomic write).
* Crash/restart mid-event: daylight cycle is re-enabled on start; each player is sent home when they join.
* Disconnect mid-event: counted as fallen; sent home on rejoin.
* Tagged creature mobs (`nn_mob`) and model parts (`nn_part`) are deleted whenever their chunk loads and no event owns them.
* Unsafe original spot at return time -> nearest safe spot + brief Resistance. `SERVER_STOPPING` ends the event cleanly.

## First things to calibrate in-game (likely, and each is one config value)
1. Creature faces backwards -> change `modelYawOffset` (180 <-> 0).
2. Arms raise backwards / legs swing wrong way -> `limbSign` 1 <-> -1.
3. Head turns the wrong way -> negate `headYaw` in `Creature.tick`.
4. Models too dark -> raise `partBlockLight`.

## Known risk points (check first if the build fails)
`McCompat`: `ServerLevel.getDayTime()`, gamerule names, `CommandSourceStack.hasPermission`, `Entity.teleportTo`. Elsewhere:
`ClickEvent.RunCommand`/`HoverEvent.ShowText`, `LivingEntity.hurtServer`, `EntityType.spawn(level,pos,reason)`, `Entity.getTags()`,
`LivingEntity.getAttackAnim`, `yBodyRot`, item-display NBT in the `summon`/`data merge` commands, `pack_format 75`.

## Limitations
* Not compiled or playtested.
* Models are **simple blocky placeholders** (Steve-proportioned with horns/antlers/wings/tails), animated procedurally - no Blockbench
  keyframes. Better models drop into the same part names. Paper + BetterModel would give smoother animation than this rig.
* Rig updates run as `/data merge` commands every 3 ticks per part (6 per creature): fine for ~15 creatures, heavy for dozens.
* The wheel is title-screen text with sound, not a graphical wheel.
* Sounds are synthesized, atmospheric but rough; replace any `.ogg` in `src/main/resources/assets/nightmare_night/sounds/`.
* Daylight cycle is restored to *on*; players in the Nether/End are pulled to the Overworld and returned afterwards.
