<div align="center">

<img src="src/main/resources/assets/mentalitygm/icon.png" width="96" height="96" alt="MentalityGM icon" />

# MentalityGM

**Give a mob a glowing outline, a player a nameplate, or a distant target just a row of hearts.**

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-558B2F?style=flat-square)
![Fabric](https://img.shields.io/badge/Loader-Fabric-DBB68B?style=flat-square)
![Client-side](https://img.shields.io/badge/Side-Client-CAB6FF?style=flat-square)
[![License](https://img.shields.io/badge/License-GPL--3.0--only-62748D?style=flat-square)](LICENSE)
[![GitHub Releases](https://img.shields.io/github/v/release/MrMentality/MentalityGM?style=flat-square&logo=github&label=Release)](https://github.com/MrMentality/MentalityGM/releases)
[![Build](https://github.com/MrMentality/MentalityGM/actions/workflows/release.yml/badge.svg?branch=main)](https://github.com/MrMentality/MentalityGM/actions/workflows/release.yml)

</div>

## Getting started

1. Use **Minecraft Java 1.20.1**, **Fabric Loader 0.16.14 or newer**, and **Java 17+**. Nothing needs to be installed on the server.
2. Put the **MentalityGM mod JAR** in the client’s `mods/` folder. Remove the previous mod JAR before launching; do not install both versions together. A separate Fabric API install is not required.
3. Enter a world and press **Right Shift**. Try the **Classic** preset: green for passive mobs, red for hostile mobs, white for players. Search **Entities** to change one type, or **Players** to give a player their own color.

**Multiplayer is off by default.** Only on a server that permits this mod, enable **Settings → Display → Allow here**. The choice applies to that server alone.

## A closer look

| What you want to see | How to set it up |
| --- | --- |
| A silhouette behind a wall | Use **Outline** for the game’s glow, **Shader** to tint the whole model without a shader pack, or **Marker** for a pointer without a silhouette. |
| One arrow or a modded mob | Search the entity registry by name or ID, then set a color with the picker or a hex value. Save the rules as a named preset, or try **Texture colors** to pick colors from mob textures. |
| Health without a nameplate | Enable **Health hearts** and switch off **Name labels**. Under **Settings → Range**, set independent distances in blocks or chunks. |
| Invisible targets or aiming cues | Opt in to **Invisible mobs** and **Invisible players** separately. Melee and projectile guides color the predicted target; they never aim, attack, or fire for you. |

For example, set highlights to **16 blocks**, names to **32**, and hearts to **96**. At 24 blocks you’ll see a name and health; at 64 you’ll see only health, provided the target is still tracked. **A loaded chunk does not guarantee a tracked entity.** The mod cannot reveal mobs or players the server hasn’t sent to your client. On multiplayer, poison and wither colors appear only when the client knows the effect; normal hearts don’t prove a target is unaffected.

**Auto** works with the native outline. Rendering has been tested with Sodium, Iris, and GGTU; some custom renderers may supply no usable model geometry. In that case, try **Marker**. The menu supports English and Russian.

### Upgrading from 0.8.3 or earlier

The Fabric mod ID and resource namespace are now `mentalitygm`. On first launch, if `config/mentalitygm.properties` is absent, the mod imports valid settings and presets from `config/mentalitygl.properties`. The original file is left untouched. If the new file already exists, it takes precedence. Remove the old JAR, but leave the old config in place for the first launch. If the old file is malformed, it is preserved rather than silently replaced. If a valid file cannot be safely migrated (for example, in a read-only config directory), those settings remain available for that session but cannot be edited until safe saving is available.

## Build from source

With a JDK 17 installed, run `./gradlew build` (Windows: `gradlew.bat build`). The installable JAR is in `build/libs/`; the `-sources.jar` is for development. Run `./gradlew runClient` to open a development client. As an alternative, `python3 tools/build_portable.py` builds and tests the mod with Python 3.9+ and JDK 17.

Copyright © 2026 Mentality (sqwiziiy). Released under the [GNU General Public License v3.0 only](LICENSE).
