# Truly Enough Items

A standalone, fast recipe viewer for Minecraft 1.21.1 on NeoForge and Fabric.

TEI replaces JEI and EMI. It bundles both APIs and runs their plugins itself, so mods that only ship a JEI or EMI plugin still show their recipes. Don't install JEI or EMI next to TEI: the loader will refuse to start.

## Features

- **Item list and search** with mod, tag and tooltip filters, search suggestions, aliases and item groups.
- **Recipe screen** for recipes and uses, with filling the crafting grid from any recipe (`+`, Shift for as many crafts as possible, Ctrl + Shift to put in everything you have).
- **Favorites sidebar** for items and whole pinned recipes, plus craftables and history sidebars.
- **Recipe tree** that plans a full crafting chain, shows the total cost and leftovers, and tracks progress while you craft.
- **Built-in pages** for loot tables (blocks, entities, chests, fishing, archaeology and more), villager trades, ore and geode generation, structures, multiblocks, effects, enchantments, tags, fuel, composting and more.
- **Data-driven menus**: every TEI window can be changed or created from a datapack. See [docs/recipe-menus.md](docs/recipe-menus.md).
- **Cheat mode** for giving and deleting items, with server permission checks.
- **Compatibility** with FTB Quests, FTB Library and LDLib 2 screens.
- **Translations** in English, Ukrainian and 12 other languages. Every text shown in game comes from lang keys.

## Controls

Every control can be rebound in TEI's settings (the TEI button in the bottom-left corner of an inventory). The defaults follow EMI:

| Action | Default |
| --- | --- |
| Show recipes / uses | `R` or left click / `U` or right click |
| Favorite | `A` |
| Focus search | `Ctrl + F` |
| Show / hide TEI | `Ctrl + O` |
| Back | `Backspace` |
| Fill one craft from a favorite | Left click |
| Fill as many as possible from a favorite or pinned recipe | `Shift + left click` |
| Fill one craft to the cursor | `Ctrl + left click` |
| Fill the recipe under the mouse, quick craft any item | Unbound |

The recipe tree has its own help button that lists its controls.

## Installation

1. Install NeoForge 21.1 or Fabric Loader 0.16 with Fabric API for Minecraft 1.21.1. Java 21 is required.
2. Put the TEI jar in the `mods` folder.
3. Remove JEI, EMI and REI if they're installed.

TEI works client-only. Install it on the server as well for data-driven menus, loot tables and structures.

## For mod and pack developers

- **JEI and EMI plugins** work as they are; nothing needs to change.
- **Native TEI plugins** implement `dev.lorp.tei.api.ITeiPlugin`. On NeoForge, annotate the class with `@TeiPlugin`. On Fabric, list it under the `tei` entrypoint in `fabric.mod.json`. Register categories and displays in `register(TeiRegistry)`.
- **Datapacks** can restyle any window, add information pages and replace pages built in code. The format is documented in [docs/recipe-menus.md](docs/recipe-menus.md).
- **Effect descriptions** come from the lang key `effect.<namespace>.<path>.description`.
- `/tei why <item>` explains why an item is or isn't shown, `/tei view recipe <id>` opens a recipe, and `/tei tree goal <item>` starts a recipe tree.

## Building

```bash
./gradlew build -x test
```

The jars end up in `neoforge/build/libs/` and `fabric/build/libs/`. The project has three Gradle modules: `common` (shared code), `neoforge` and `fabric`.

## License

MIT, by Lorp_OOO.
