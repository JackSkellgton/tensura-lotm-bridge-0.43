# Tensura x LOTM Bridge

A NeoForge addon for Minecraft 1.21.1 that makes two big mods play as one game:
**Tensura** (That Time I Got Reincarnated as a Slime) and **LOTMCraft** (Lord of the Mysteries).

Both mods bring a full power system of their own: skills and magicules in Tensura,
Beyonder pathways and Sequences in LOTMCraft. In one modpack they ignore each other.
This bridge makes them react to each other: LOTM powers get Tensura counterparts,
barriers, cages and time stops of both mods interact, and artifacts, bosses and
Uniquenesses carry across.

This repository holds **version 0.43.0**.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.268 or newer
- LOTMCraft and Tensura (with their own requirements)

## Building

The jars of LOTMCraft, Tensura and the other mods it compiles against are not
included (they belong to their authors). Put them in `libs/`, then run
`./gradlew build`. The jar lands in `build/libs/`.

## Credits and license

The code, Blender scripts and models in this repository are original work, released
under the MIT License (see `LICENSE`). Sounds are either made for this mod or come
from the SFXMint library (CC0, AI-generated); see `SOUNDS.md`.

Tensura, LOTMCraft and every other mod named here belong to their own authors and
are not part of this repository. Lord of the Mysteries is by Cuttlefish That Loves
Diving; That Time I Got Reincarnated as a Slime is by Fuse. This is a fan-made addon.
