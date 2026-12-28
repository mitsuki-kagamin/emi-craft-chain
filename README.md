# EMI Craft Chain

Minecraft 26.2 (Fabric) addon: hover any item, press `C`, and a recursive
crafting chain opens — what you already have, what still needs crafting, and
what base resources to gather. On a crafting table it can execute the whole
chain for you.

This is a fork of **[JEI Chain Craft](https://github.com/tidic84/jei-chain-craft) by Tidic**,
adapted for setups where **PF-EMI** is the recipe viewer.

## Why this fork exists

Upstream reads crafting recipes only from JEI's recipe manager. With PF-EMI
installed that lookup is nearly empty (EMI handles crafting recipes itself;
in our case JEI exposed `scanned=28` crafting recipes total), so every tree
came up empty. This fork merges recipes from three sources, deduplicated by
recipe id:

1. the PF-EMI synced recipe map (`dev.emi.emi.EmiPort#getRecipeMap()`,
   accessed reflectively — no compile-time dependency on EMI; on a PF-EMI
   server this is the full server map),
2. the client level's own recipe manager (full in singleplayer),
3. the JEI crafting lookup (upstream behaviour, kept as a fallback).

Placement still goes through JEI's recipe transfer (the "+" action), so
executing a chain works the same as upstream.

## Use

- Press `C` while hovering an item:
  - any slot in your inventory or a container,
  - JEI recipe views, JEI's right-side ingredient list, JEI bookmarks.
- The quantity field is what you want to **craft**, not the total to have.
  `qty = 2` with one already in your pack means crafting 2 more, ending with 3.
- Open a crafting table (or your inventory) and click **Execute chain**.
  Don't close the menu mid-run; reopen and click again to resume.
- Click **Pin** to copy the base-resource list onto an HUD overlay (top-left).
- A `+N` badge means other recipes produce that item — click to choose.
  A `#N` badge is a tag ingredient with variants — click to pick one.
- The hotkey is rebindable in Options → Controls → EMI Craft Chain.

Only shaped/shapeless crafting-table recipes are chained. Smelting,
stonecutting, smithing and modded machines (e.g. Create mixers/presses) stay
as leaf resources. Inherited upstream integrations (Tom's Simple Storage
crafting terminal, Refined Storage crafting grid) are unchanged.

## Localization & GUI

- Localizations: English (`en_us`, upstream), French (`fr_fr`, upstream),
  Russian (`ru_ru`, added in this fork).
- The tree/picker screens are restyled after EMI's default look: light
  vanilla-style window panel, inset areas, bevelled item slots, dark text.

## Installation

Drop the jar into `mods/`. Requires Minecraft 26.2, Fabric Loader, Fabric API
and JEI. EMI (PF-EMI) is recommended — on servers where JEI's crafting lookup
is empty it is the source that makes the chain work.

## Building

JDK 25:

```
./gradlew :fabric:build
```

The jar lands in `fabric/build/libs/`.

## Credits

- **JEI Chain Craft (original mod)** — [Tidic](https://github.com/tidic84).
  The tree planner, executor, screens and handlers are his work; this fork
  keeps the original MIT license and copyright (see `LICENSE`).
- **EMI fork, PF-EMI recipe source, Russian localization, EMI-style GUI** —
  [Mitsuki Kagamin](https://github.com/mitsuki-kagamin).
- Thanks to the EMI / PF-EMI, JEI and Fabric teams — EMI's synced recipe map
  is what makes this work on servers where JEI's crafting lookup is empty.

## License

MIT. See `LICENSE` (original copyright retained).
