# Data-driven menus

Every window ("menu") TEI shows can be changed or created from a datapack, with no code. That includes
its title, icon and size, its slots, and everything drawn in it: textures, bars, fluid tanks, arrows,
text, items and tooltips.

## Where the files go

```
data/<namespace>/menu/recipe/<name>.json       recipe windows
data/<namespace>/menu/loot_table/<name>.json   loot windows
data/<namespace>/menu/other/<name>.json        every other window (trades, structures, ores, quests...)
data/<namespace>/menu/multiblock/<name>.json   one multiblock for the Multiblock Structures tab
```

The server reads the files on start and on `/reload`, then sends them to every player who has TEI. The
recipe index rebuilds automatically. Singleplayer works the same way. On a server without TEI no menus
arrive, and every window keeps its built-in look.

TEI ships a file for each of its own windows in `data/tei/menu/`. The anvil, grindstone, brewing,
world interaction, smelting, blasting, smoking, campfire, stonecutting, fuel, composting, oxidizing,
beacon payment and beacon base windows are written
completely in data: their files hold the layout, the drawings and where the content comes from, and
`replace` drops the pages the code would build for them. The other files hold the window's settings. Their content still comes from
code, and `replace` lets a datapack take any of them over.

- `recipe/`: crafting, smelting, blasting, smoking, campfire, stonecutting, smithing, fuel, composting,
  brewing, anvil, grindstone, world interaction, oxidizing, beacon, enchantments, tags and information.
- `loot_table/`: every loot window (block, plant, entity, chest, fishing, archaeology, hero of the
  village, shearing and so on).
- `multiblock/`: single multiblocks. TEI ships none. See [Multiblocks](#multiblocks).
- `other/`: villager trades, effects, multiblocks, ore and geode generation, structures and FTB Quests.

To change one, put a file with the same path in your datapack. A datapack higher in the list replaces
a lower one.

A file changes the category named by `category`. Without `category`, the id is
`<namespace>:<file name>`, so `data/mypack/menu/recipe/crushing.json` is `mypack:crushing`. When no
category with that id exists yet and the file brings its own recipes, it creates a new window.

## Menu fields

| Field | Meaning |
|---|---|
| `category` | Category to change or create. A file that changes several windows the same way can list them all: `["create:mixing", "create:packing"]`. |
| `title` | Window title (see [Text](#text)). |
| `icon` | Tab icon, as a [stack](#stacks), or a sprite: `{"texture": "tei:textures/gui/widgets.png", "u": 0, "v": 224, "width": 8, "height": 11, "scale": 1.25}` (optional `texture_width` and `texture_height`, 256 by default). A sprite is centred in the 16×16 icon. Replaces any icon the category draws itself. |
| `width`, `height` | Window size in pixels. A recipe that sets its own size keeps it. Leave them out on a data window and it fits its slots. |
| `order` | Tab order. Lower comes first. |
| `workstations` | Stacks shown as the category's workstations. |
| `slots` | Moves existing slots, or defines the slots of a new window. See [Slots](#slots). |
| `remove_slots` | Slot numbers (0 is the first) to take out of every recipe. |
| `add_slots` | Extra slots added to every recipe. See [Slots](#slots). |
| `background` | [Elements](#elements) drawn first, under the slots. |
| `decorations` | Elements drawn over the slot backgrounds and under the items. |
| `overlay` | Elements drawn on top of everything, items included. |
| `tooltips` | Areas that show a tooltip on hover. See [Tooltips](#tooltips). |
| `replace_decorations` | `true` hides the window's own drawings (arrows, flames, text) so only yours show. |
| `replace` | `true` drops every page TEI's own code builds for this window, so the whole window comes from this file. If this file also makes its own pages (`recipe_type`, `recipes`, `info`, `for_each` or `pages`), the pages a JEI or EMI plugin adds to the same window are dropped too. Otherwise they stay. |
| `add` | `true` adds this file's `recipes`, `info`, `pages` and `workstations` to another file for the same `category` instead of replacing it. Its other fields are ignored when that file exists. Lets several mods or packs add pages to one window, for example `tei:information`. |
| `info` | Information pages: items plus wrapped text, laid out for you. See [Information pages](#information-pages). |
| `for_each` | New window: repeat the page once per entry of a list. See [Pages from a list](#pages-from-a-list). |
| `pages` | Several page groups in one window, each with its own `for_each`, `recipe_type` or `recipes`, `slots` and elements. See [Page groups](#page-groups). |
| `id_prefix` | Recipe id start for `for_each` pages, for example `"tei:anvil/repair/"`. Default `<category>/`. |
| `split` | For `for_each` pages whose slots cycle through matching lists: a comma-separated list of names, one per position in those lists. When a player looks up an item, the page is shown as one row per name, and each row gets the id `<page id>/<name>`. Every slot with more than one item must have as many items as there are names. The anvil uses `"{rows}"` to list every enchantment of a tool. |
| `last` | `true` puts this window's tab after all the others when a player looks up an item, so it never opens first. TEI sets it on tags, world interaction, block drops and plant drops. `false` turns it off. |
| `recipe_tree` | `false` keeps the window's pages out of the recipe tree (for information pages such as fuels). Default `true`. |
| `alternative_inputs` | `true` means the recipe needs only **one** of its input slots, not all of them (for example "this aspect comes from any of these items"). The recipe tree uses one input, lets you cycle it, and clicking an input while picking a recipe for the tree selects that item. Works on any window, including ones from other mods. Default `false`. |
| `input_count_is_output` | With `alternative_inputs`, the count shown on each input is how much output one of that item gives (one input in, that many outputs). Default `false`. |
| `tools` | Inputs that are tools: used by the recipe but not used up. A list of `{ "input": 0, "wear": 1 }`, where `input` is the position among the recipe's inputs (starting at 0) and `wear` is the durability lost per craft (default 1, `0` for none). The recipe tree then counts how many tools the whole job needs. Works on any window, including ones from other mods. Crafting recipes that give the tool back need no entry. |
| `catalysts` | What the window's catalyst slots really are, when a mod labels them wrongly: `"kept"` (not used up), `"consumed"` (used up on every craft), `"optional"` (not needed, so the recipe tree skips it) or `"fuel"` (used up, but one lasts for several crafts). Only `"kept"` shows the "not consumed" icon. Without it, a catalyst counts as consumed when it turns into the output (the same item with different data, or the output's container), otherwise as kept. Works on any window, including ones from other mods. |
| `panel_color` | Color of the box around each recipe, for example `"#94B49B"`. Use it when a mod's own background isn't gray, so the box matches it. TEI sets it for Extended Crafting's Ender and Flux Crafting. Works on any window, including ones from other mods. |
| `click_areas` | Areas on a block's GUI that open this window when clicked. See [Opening from a GUI](#opening-from-a-gui). |
| `recipe_type` | New window: fill it from every recipe of this type. |
| `recipes` | New window: hand-written recipes. |
| `loot_tables` | New loot window (in `loot_table/` only): one page per loot table. |
| `columns` | Loot window grid width. Default 8. |

`background`, `decorations`, `overlay` and `tooltips` work on every window, including ones that come
from other mods' JEI or EMI plugins. `slots`, `remove_slots`, `add_slots` and `replace_decorations`
work on windows TEI builds itself: vanilla, TEI's own and data-made windows. Windows that draw their
own content completely (villager trades, structures, multiblocks) ignore them.

Hiding a category is done with the existing resource-pack files `assets/tei/category/properties/*.json`
(EMI's format, `"hidden": true`), not with menus.

## Slots

### Moving the slots of an existing window

`slots` lists one position per slot, in the order the recipe creates them. Write `null` to leave a slot
where it is.

```json
{
  "category": "minecraft:smelting",
  "slots": [
    { "x": 0, "y": 0 },
    null,
    { "x": 60, "y": 18 }
  ]
}
```

### Adding and removing slots

```json
{
  "category": "minecraft:smelting",
  "remove_slots": [1],
  "add_slots": [
    { "x": 60, "y": 0, "role": "catalyst", "stacks": ["minecraft:furnace", "minecraft:blast_furnace"] }
  ]
}
```

Added slots show the same `stacks` in every recipe.

### Slot fields

| Field | Meaning |
|---|---|
| `x`, `y` | Position. A slot is 18×18. |
| `role` | `input`, `output` or `catalyst`. Default `input`. Recipe lookups use it: inputs show under "uses", outputs under "recipes". |
| `source` | New windows only: what the slot shows. See [Sources](#sources). |
| `stacks` | Fixed contents (for `add_slots`, or instead of `source`). |
| `large` | `true` draws a 26×26 output slot. |
| `background` | `false` hides the slot's frame, so only the item shows. |
| `amount` | A number printed on the slot, for example a fluid amount. |
| `grid` | Spread the stacks into one slot each, `grid` per row, starting at `x`,`y`. A tag in a grid shows every item of the tag in its own slot. |
| `gap` | Grid step in pixels. Default 18 (26 for `large`). |
| `note` | A line added to the slot's tooltip. Can use [values](#values). |

## Creating a new window

### From a recipe type

```json
{
  "category": "mypack:crushing",
  "title": "Crushing",
  "icon": "minecraft:iron_ore",
  "width": 100,
  "height": 30,
  "workstations": ["mymod:crusher"],
  "recipe_type": "mymod:crushing",
  "slots": [
    { "x": 0, "y": 6, "source": "ingredient:0" },
    { "x": 78, "y": 6, "role": "output", "source": "result" }
  ],
  "decorations": [
    { "type": "arrow", "x": 30, "y": 7, "time": 2000 },
    { "type": "text", "x": 50, "y": 22, "text": "{field:processingTime:seconds}", "align": "center" }
  ]
}
```

A recipe type that a menu covers no longer gets TEI's automatic "unknown recipe type" page, so it is not
shown twice. Recipe types that already have a JEI or EMI plugin keep that plugin's window.

#### Sources

| Source | Shows |
|---|---|
| `ingredient:N` | The recipe's N-th ingredient (0 is the first). Default for inputs: the slot's own number. |
| `result` | The recipe's result. Default for outputs. |
| `workstation` | The menu's `workstations`. |
| `none` | Nothing (an empty slot). |
| any stack | That stack, for example `"minecraft:water_bucket"` or `"#c:ingots"`. Can use values. |

### Hand-written recipes

Each recipe lists the contents of every slot, in the order of the menu's `slots`. A recipe can also have
its own `values`, `background`, `decorations`, `overlay` and `tooltips`, added on top of the menu's.

```json
{
  "category": "mypack:ritual",
  "title": "Ritual",
  "icon": "minecraft:enchanting_table",
  "width": 120,
  "height": 40,
  "slots": [
    { "x": 0, "y": 0 },
    { "x": 18, "y": 0 },
    { "x": 100, "y": 0, "role": "output" }
  ],
  "decorations": [
    { "type": "arrow", "x": 60, "y": 1, "time": 3000 },
    { "type": "bar", "x": 0, "y": 26, "width": 120, "height": 6, "value": "{mana}", "max": 1000, "color": "#3F7FFF", "background": "#30000000" }
  ],
  "tooltips": [
    { "x": 0, "y": 26, "width": 120, "height": 6, "lines": ["Mana: {mana} / 1000"] }
  ],
  "recipes": [
    {
      "id": "mypack:ritual/blaze",
      "values": { "mana": 400 },
      "slots": [
        "minecraft:gold_ingot 4",
        { "stacks": "#minecraft:soul_fire_base_blocks", "note": "Not consumed" },
        "minecraft:blaze_rod"
      ]
    }
  ]
}
```

`id` is optional (recipes are numbered `<category>/0`, `<category>/1`...). Favorites, bookmarks and the
recipe tree remember recipes by id, so keep it stable once players use it.

### Information pages

`info` makes pages that explain an item, like JEI's information pages. Each entry puts its `items` in a
row at the top (one slot per entry, so a tag cycles in one slot) and its `text` underneath, wrapped to the
window width. The page grows as tall as its text. Write the text as lang keys so it can be translated.

`data/mypack/tei/menu/recipe/info.json`:

```json
{
  "category": "tei:information",
  "add": true,
  "info": [
    {
      "id": "mypack:info/clibano",
      "items": ["forbidden_arcanus:clibano_core", "#forbidden_arcanus:clibano_fuel"],
      "text": ["mypack.info.clibano.build", "mypack.info.clibano.fuel"]
    },
    {
      "id": "mypack:info/ore",
      "items": "mymod:strange_ore",
      "text": { "translate": "mypack.info.ore", "with": ["12"] }
    }
  ]
}
```

`assets/mypack/lang/en_us.json`:

```json
{
  "mypack.info.clibano.build": "Build a 3x3x3 Clibano out of Clibano Bricks with the core in the middle of one side.",
  "mypack.info.clibano.fuel": "Put fuel in the core. Soul fire and enchanted fire unlock more recipes.",
  "mypack.info.ore": "Found below Y %s near lava lakes."
}
```

| Field | Meaning |
|---|---|
| `id` | Page id. Default `<category>/<number>`. |
| `items` | One [stack](#stacks), or a list with one entry per slot. |
| `text` | One [text](#text), or a list of texts shown as separate paragraphs. |
| `role` | Slot role for the items. Default `output`, so the page shows under the item's recipes. Use `input` to show it under uses. |
| `color` | Text color. Default `#404040`. |
| `height` | Fixed page height. Leave it out and the page fits its text. |
| `values`, `decorations`, `tooltips`, `background`, `overlay` | As in [hand-written recipes](#hand-written-recipes), added on top. |

The window's `width` (default 160) sets how wide the text wraps. With `"add": true` and the category
`tei:information`, the pages join TEI's Information tab next to the ones mods add through JEI. Several
files can each add to it. Without `add`, the file makes or replaces the window on its own.

### Pages from a list

`for_each` builds one page per entry. Each entry provides [values](#values) that the slots, elements and
tooltips use.

| `for_each` | One page per | Values |
|---|---|---|
| `fuel` | furnace fuel | `{item}`, `{burn_time}` (ticks), `{smelts}` (items one fuel smelts) |
| `compostables` | compostable item | `{item}`, `{chance}` (0 to 1) |
| `oxidation` | copper oxidation step | `{from}`, `{to}` |
| `#tag` | item in an item tag, for example `#c:ingots` | `{item}` |
| `anvil_repair` | tool that something can repair in an anvil | `{item}`, `{materials}` (list of repair items) |
| `brewing` | brewing stand mix (potion, container and loader-added mixes) | `{input}`, `{ingredient}`, `{output}` (lists) |
| `grindstone_disenchant` | enchantment that is not a curse | `{enchantment}`, `{level}` (max level) |
| `stripping` | block an axe strips | `{from}`, `{to}` |
| `waxing`, `unwaxing` | waxable copper block | `{from}`, `{to}` |
| `scraping` | oxidised copper block an axe scrapes | `{from}`, `{to}` |
| `flattening` | block a shovel turns into a path | `{from}`, `{to}` |
| `fluids` | fluid with a bucket | `{fluid}`, `{bucket}` |
| `tall_flowers` | tall flower bone meal duplicates | `{item}` |
| `dye_colors` | dye colour | `{color}` (`white`, `orange`...) |
| `anvil_combine` | damageable item | `{item}` |
| `anvil_enchant` | enchantable item | `{item}`, `{books}` (one book per enchantment that fits, at max level), `{results}` (the item with that enchantment), `{rows}` (the enchantment ids, for `split`) |
| `structures` | world structure (dungeons, villages, mod structures; sent by the server) | see [Structure values](#structure-values) |
| `biomes` | biome (every registered biome plus any a structure or ore mentions) | see [Biome values](#biome-values) |

#### Structure values

| Value | Meaning |
|---|---|
| `{structure}` | Structure id, for example `minecraft:mineshaft` |
| `{name}` | Translated structure name |
| `{icon}` | Item TEI uses as the structure's icon |
| `{namespace}`, `{type}`, `{step}`, `{terrain}` | Mod id, structure type id, generation step and terrain adaptation |
| `{templates}` | Number of building pieces |
| `{biomes}`, `{biome_count}` | List of biome ids it spawns in, and how many |
| `{dimensions}`, `{dimension_count}`, `{dimension_names}` | List of dimension ids, how many, and their names joined with commas |
| `{placement}` | Short placement text ("Every 32 chunks"...) |
| `{structure_set}`, `{placement_type}`, `{spacing}`, `{separation}`, `{rings}`, `{spread}`, `{frequency}`, `{set_weight}`, `{set_total}` | Raw placement numbers of its first structure set |
| `{loot}`, `{loot_count}` | List of every item its chests can contain, and how many |
| `{loot_tables}`, `{loot_table_count}` | List of its loot table ids, and how many |
| `{mobs}`, `{mob_count}` | List of spawn eggs of the mobs that spawn in it, and how many |
| `{entities}`, `{entity_count}`, `{mob_names}` | List of every entity id in it (also ones without eggs), how many, and their names joined with commas |

#### Biome values

| Value | Meaning |
|---|---|
| `{biome}`, `{name}`, `{namespace}` | Biome id, translated name and mod id |
| `{structures}`, `{structure_count}`, `{structure_names}` | List of structure ids that spawn there, how many, and their names joined with commas |
| `{structure_icons}` | List of the icon items of those structures (one per structure, for slot grids) |
| `{ores}`, `{ore_count}` | List of ore blocks that generate there, and how many |
| `{ore_features}` | List of ore feature ids |
| `{dimensions}`, `{dimension_count}` | List of dimensions the biome was seen in, and how many |

Item lists (`{loot}`, `{mobs}`, `{ores}`, `{structure_icons}`) work as a slot `source`. With `"grid": 9` on the
slot they spread out into one slot per item instead of one cycling slot. Id lists (`{biomes}`,
`{dimensions}`, `{structures}`, `{entities}`...) are made for [list tooltips](#tooltips).

`{materials}`, `{books}` and `{results}` are lists. Used as a slot `source` they fill the slot with every
stack in the list (the slot cycles through them). Two slots that use lists of the same length cycle
together, so each book shows next to its own result.

TEI's fuel window, `data/tei/menu/recipe/minecraft_fuel.json`:

```json
{
  "category": "minecraft:fuel",
  "title": "tei.category.minecraft.fuel",
  "icon": "minecraft:coal",
  "width": 144,
  "height": 18,
  "workstations": ["minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker"],
  "replace": true,
  "for_each": "fuel",
  "recipe_tree": false,
  "slots": [{ "x": 18, "y": 0, "role": "output", "source": "{item}" }],
  "decorations": [
    { "type": "flame", "x": 1, "y": 1, "time": "{burn_time:ms}" },
    { "type": "text", "x": 38, "y": 5, "text": { "translate": "tei.recipe.fuel.smelts", "with": ["{smelts}"] }, "color": "#FFFFFF", "shadow": true, "max_width": 106 }
  ]
}
```

### Page groups

`pages` puts several kinds of page in one window. Every group takes the same fields as a menu (`for_each`,
`recipe_type`, `recipes`, `slots`, `decorations`, `tooltips`, `id_prefix`...). `width`, `height`,
`recipe_tree`, `slots`, `background`, `decorations`, `overlay` and `tooltips` are taken from the window
unless a group sets its own.

Layers written at the top of a window file also draw on pages that other mods add to the same window. To
draw only on your own pages, put the layers inside the groups, as the grindstone file does.

TEI's anvil, `data/tei/menu/recipe/minecraft_anvil.json`, has three groups: repairing, combining two
damaged tools, and enchanting with a book:

```json
{
  "category": "minecraft:anvil",
  "title": "tei.category.minecraft.anvil",
  "icon": "minecraft:anvil",
  "width": 125,
  "height": 18,
  "workstations": ["minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil"],
  "replace": true,
  "recipe_tree": false,
  "pages": [
    {
      "for_each": "anvil_repair",
      "id_prefix": "tei:anvil/repair/",
      "slots": [
        { "x": 0, "y": 0, "source": { "item": "{item}", "damage": 0.75 } },
        { "x": 49, "y": 0, "source": "{materials}" },
        { "x": 107, "y": 0, "role": "output", "source": { "item": "{item}", "damage": 0.5 } }
      ],
      "decorations": [
        { "type": "plus", "x": 27, "y": 3 },
        { "type": "arrow", "x": 75, "y": 1 }
      ]
    },
    { "for_each": "anvil_combine", "id_prefix": "tei:anvil/combine/", "slots": ["..."] },
    { "for_each": "anvil_enchant", "id_prefix": "tei:anvil/enchant/", "split": "{rows}", "slots": ["..."] }
  ]
}
```

Remove a group to hide that kind of page, add a group (for example hand-written `recipes`) to add your
own anvil pages, or change any slot, position or drawing.

A slot `source` can be a stack object like `{ "item": "{item}", "damage": 0.75 }`. Values inside it are
filled in per page.

### Windows made only from a workstation

A window does not need a recipe type. Give it `workstations` and write its pages by hand. Each page can
have its own `layout` (its own slots), `width` and `height`, so every page of the window can look
different. This works for blocks with a GUI and for blocks without one.

TEI's beacon windows are written this way. `data/tei/menu/recipe/beacon_payment.json`:

```json
{
  "category": "tei:beacon_payment",
  "title": "tei.category.tei.beacon_payment",
  "icon": "minecraft:beacon",
  "width": 144,
  "workstations": ["minecraft:beacon"],
  "replace": true,
  "click_areas": [{ "screen": "minecraft:beacon", "x": 18, "y": 107, "width": 92, "height": 18 }],
  "recipes": [
    {
      "id": "tei:beacon_payment",
      "layout": [
        { "x": 63, "y": 0, "role": "catalyst", "source": "workstation" },
        { "x": 0, "y": 24, "grid": 8, "stacks": "#minecraft:beacon_payment_items" }
      ]
    },
    {
      "id": "tei:beacon_effects",
      "height": 92,
      "layout": [
        { "x": 63, "y": 0, "role": "catalyst", "source": "workstation" },
        { "x": 63, "y": 22, "role": "output", "stacks": "effect:minecraft:speed" },
        { "x": 83, "y": 22, "role": "output", "stacks": "effect:minecraft:haste" }
      ],
      "decorations": [
        { "type": "text", "x": 0, "y": 27, "text": { "translate": "tei.beacon.tier", "with": ["1"] } }
      ]
    }
  ]
}
```

Change the payment items by changing the `minecraft:beacon_payment_items` tag, or edit the file. Add,
remove or move effects by editing the effects page. `replace` hides the window TEI built in code, so only
these pages show.

A page's slots take their contents from `stacks` in the layout, or from the page's `slots` list (one
entry per layout slot, like a recipe). A slot with `"source": "workstation"` shows the window's
workstations.

### From loot tables

Only in `menu/loot_table/`. The server reads each table and makes one page per table showing every drop.
Each drop's tooltip shows its count and chance.

```json
{
  "category": "mypack:dungeon_chests",
  "title": "Dungeon Chests",
  "icon": "minecraft:chest",
  "loot_tables": ["minecraft:chests/simple_dungeon", "/^mymod:chests/.*/"],
  "columns": 9
}
```

An entry written as `/regex/` adds every loot table whose id matches. Without `slots`, drops fill a grid
`columns` wide and the window sizes itself. With `slots`, drop N goes into slot N. Every element type
works here too.

## Multiblocks

The Multiblock Structures tab collects structures from three places:

- multiblock files in datapacks, described here;
- the `multiblock` pages of Patchouli books, plus every multiblock a mod registers with Patchouli.
  Books are read even when Patchouli is not installed, but multiblocks registered in code need it.
  Structures that are really one placed block are left out;
- Modern Industrialization machines.

One file is one multiblock. Its id is `<namespace>:<file name>`, so
`data/mypack/menu/multiblock/coke_oven.json` is `mypack:coke_oven`. The window itself (title, icon,
size, order) is changed in `data/tei/menu/other/multiblocks.json`.

```json
{
  "title": "Coke Oven",
  "text": ["Turns coal into coke.", "Hollow in the middle."],
  "pattern": [
    ["BBB", "BBB", "BBB"],
    ["BBB", "B 0", "BBB"],
    ["BBB", "BBB", "BBB"]
  ],
  "mapping": {
    "B": "minecraft:bricks",
    "0": { "block": "minecraft:blast_furnace[facing=south]", "controller": true }
  }
}
```

| Field | Meaning |
|---|---|
| `pattern` | Layers from top to bottom. A layer is a list of rows and a row is a string, one character per block. The same format as Patchouli. A single layer can be written without the outer list. |
| `sparse_pattern` | Instead of `pattern`: `{ "B": [[0, 0, 0], [1, 0, 0]] }`, the `[x, y, z]` positions of each character. |
| `structure` | Instead of a pattern: the id of a structure file saved with a structure block, for example `"mypack:coke_oven"` for `data/mypack/structure/coke_oven.nbt`. |
| `replace` | With `structure`: `{ "minecraft:bricks": <mapping entry> }` swaps a block of the file for a mapping entry, to give it alternatives, notes or a colour. The key is a block id or a full state such as `minecraft:furnace[facing=south,lit=false]`. |
| `mapping` | What each character is. A space, `_` and an unmapped `0` are empty. |
| `title` | Name (see [Text](#text)). Default: the controller's name. |
| `text` | Description, shown by the `i` button. A string or a list. |
| `controller` | [Stack](#stacks) the multiblock is found under. Default: the mapping entry marked `controller`, or TEI's best guess. |
| `view` | Starting camera: `{ "yaw": 135, "pitch": 30, "zoom": 1 }`. |
| `variants` | Several versions on one page, switched with arrows. Each entry can change any field above and add a `label`. Its `mapping` is added to the shared one. |
| `hide` | `true` removes the multiblock with this id. |

A mapping entry is a block (`"minecraft:bricks"`), a block state (`"minecraft:furnace[facing=south]"`),
a block tag (`"#minecraft:planks"`, cycles through its blocks), or an object:

| Field | Meaning |
|---|---|
| `block` | A block, state or tag, or a list of them to cycle through. |
| `item` | [Stack](#stacks) shown in the parts list. Default: the block's own item. |
| `controller` | `true` marks the main block. |
| `text` | Extra tooltip lines. |
| `accepts` | Lines listed under "Also accepts:", for example hatches. The position gets an outline. |
| `color` | Outline colour, for example `"#FF8040"`. |

A file without `pattern`, `sparse_pattern`, `structure` or `variants` changes a multiblock that comes
from somewhere else: its `title`, `text`, `controller` and `view`. Use the id it already has:

- Patchouli page: `<book namespace>:<entry path>`, for example `ad_astra:the_first_launch/your_first_rocket`.
  More multiblocks with other titles in the same entry get `/2`, `/3` and so on;
- registered with Patchouli: the id the mod gave it, for example `railcraft:coke_oven`;
- Modern Industrialization: the machine id.

A file with a mistake is skipped, and the log says what is wrong. One multiblock can have up to 32768
blocks.

## Elements

`background`, `decorations` and `overlay` are lists of elements. Every element has a `type`, and `x`
and `y` inside the window (top-left is `0, 0`). Any number can also be written as a [value](#values)
string such as `"{time}"`.

| `type` | Fields | Draws |
|---|---|---|
| `texture` | `texture`, `u`, `v`, `width`, `height`, `texture_width`, `texture_height`, `draw_width`, `draw_height`, `frames`, `frame_time` | Part of a texture. `draw_width`/`draw_height` stretch it. With `frames` it animates through that many frames stacked below each other, `frame_time` ms each (default 100). The texture size defaults to 256×256. |
| `bar` | `width`, `height`, `value`, `max`, `time`, `direction`, `reverse`, `color`, `background`, `border`, `texture`, `u`, `v`, `background_u`, `background_v`, `texture_width`, `texture_height` | A progress or energy bar. Filled part = `value` / `max`, or with `time` (ms) it fills in a loop. `direction`: `right` (default), `left`, `up`, `down`. `reverse` empties instead. Colors, or a `texture` where `u`,`v` is the full sprite and `background_u`,`background_v` the empty one. |
| `fluid` | `fluid`, `width`, `height`, `amount`, `capacity` | A fluid tank filled to `amount` / `capacity`. |
| `rect` | `width`, `height`, `color`, `border` | A filled rectangle, an outline, or both. |
| `text` | `text`, `color`, `shadow`, `align`, `scale`, `max_width`, `wrap`, `paragraphs`, `line_height` | Text. `align`: `left`, `center` (`x` is the middle) or `right` (`x` is the right edge). Longer than `max_width`, it shrinks to fit. `wrap: true` breaks it into lines at `max_width` instead of shrinking it (in hand-written recipes and `info` pages `max_width` defaults to the rest of the page width); `paragraphs` is a list of texts shown below `text`, a blank line apart, and turns on `wrap`. In hand-written recipes and `info` pages, the page grows to fit wrapped text. `line_height` sets the line spacing (default 10). |
| `item` | `stack`, `scale` | An item, not a slot (no tooltip, no lookup). |
| `effect` | `effect`, `size` | A status effect's icon, for example `"effect": "minecraft:speed"`. `size` defaults to 18. |
| `slot` | `size` | An empty slot frame. `size` defaults to 18. |
| `arrow` | `time`, `full` | The recipe arrow (24×17). With `time` (ms) it fills in a loop. `full` draws it filled. |
| `flame` | `time`, `full` | The furnace flame (14×14). With `time` it burns down in a loop. |
| `plus` | | A plus sign. |
| `shapeless` | | The "shapeless" marker. |

Colors are hex: `"#RRGGBB"` or `"#AARRGGBB"`. The default text color is `#404040`.

## Opening from a GUI

`click_areas` makes part of a block's GUI clickable. Clicking it opens this window, and hovering it shows
"Show recipes".

```json
{
  "click_areas": [
    { "screen": "minecraft:furnace", "x": 78, "y": 32, "width": 28, "height": 23 }
  ]
}
```

| Field | Meaning |
|---|---|
| `screen` | The GUI's menu type id (`minecraft:furnace`, `minecraft:beacon`, `mymod:crusher`...), `inventory` for the player inventory, or the screen's Java class name. |
| `x`, `y`, `width`, `height` | The area, measured from the top-left corner of the GUI texture. Default size 22×15. |

A block without a GUI needs no click area. Its window opens from the workstation item's "uses", like any
other window.

## Tooltips

```json
{
  "tooltips": [
    { "x": 30, "y": 7, "width": 24, "height": 17, "lines": ["Takes {field:cookingTime:seconds}", "Gives {field:experience} XP"] }
  ]
}
```

`lines` is a list of [text](#text). A single line can be written as `"text"` instead.

A tooltip can also show a list from a [value](#values), one entry per line:

```json
{ "x": 0, "y": 21, "width": 79, "height": 10, "text": "Biomes ({biome_count})", "list": "{biomes}", "list_kind": "biome", "list_limit": 30 }
```

| Field | Meaning |
|---|---|
| `list` | A JSON list (most list values) or a comma-separated text. |
| `list_kind` | How each entry is named: `biome`, `dimension`, `structure`, `entity`, `item`, `translate` (entry is a translation key) or `text` (shown as written, default). |
| `list_limit` | Entries shown before "...and N more (hold Shift to see all)". Holding Shift shows every entry, several per line. Default 30. |
| `list_color` | Colour name of the entries, for example `gray` or `dark_aqua`. Default `gray`. |

## Text

A string that has a dot and no spaces is a translation key. Any other string is literal text.
`{"translate": "key", "with": ["{value}"]}` and `{"text": "literal"}` also work. A `with` entry can itself
be a `translate` object.

## Values

Text, notes, sources and numbers can contain `{name}` placeholders, filled in per recipe:

| Placeholder | Value |
|---|---|
| `{id}` | The recipe id. |
| `{name}` | A hand-written recipe's `values` entry. |
| `{cooking_time}`, `{experience}` | Furnace, blast furnace, smoker and campfire recipes: cook time in ticks, and XP. |
| `{field:name}` | A field of the recipe object, for recipe-type windows. Dots go deeper: `{field:result.count}`. Uses the Mojang field names, so it works on NeoForge. On Fabric use the named values above. |
| the `for_each` values | See [Pages from a list](#pages-from-a-list). |

Add a format after a colon:

| Format | Example |
|---|---|
| `:seconds` | ticks to seconds with a unit: `200` → `10s` |
| `:sec` | ticks to seconds, number only: `200` → `10` |
| `:ms` | ticks to milliseconds, for `time` fields: `200` → `10000` |
| `:percent` | `0.25` → `25%` |
| `:int` | drops decimals |

For example `"time": "{cooking_time:ms}"` makes an arrow fill in exactly the recipe's cook time.

Placeholders work in a new window's menu and recipes. On existing windows the elements are the same for
every recipe, so placeholders there stay as written.

## Stacks

| Form | Meaning |
|---|---|
| `"minecraft:stone"` | One item. `"item:minecraft:stone"` also works. |
| `"minecraft:stone 16"` | Item with a count. |
| `"#c:ingots"` | Every item in the item tag (the slot cycles through them, or a `grid` spreads them). `"#item:c:ingots"` also works. |
| `"#block:minecraft:beacon_base_blocks"` | The items of every block in a block tag. |
| `"effect:minecraft:speed"` | A status effect. In a slot it shows the effect's icon and tooltip, and the effect's "recipes" and "uses" find this window. |
| `"fluid:minecraft:water"` | A fluid. |
| `{"item": "minecraft:stone", "count": 16}` | Object form. `{"tag": "c:ingots"}` and `{"fluid": "minecraft:water"}` also work. |
| `{"item": "minecraft:diamond_sword", "damage": 0.75}` | A damaged item. Below 1 it is a fraction of the durability, from 1 up it is the damage value. |
| `{"item": "minecraft:diamond_sword", "enchantments": {"minecraft:sharpness": 5}}` | An enchanted item. |
| `{"item": "minecraft:enchanted_book", "stored_enchantments": {"minecraft:mending": 1}}` | An enchanted book. |
| `{"item": "minecraft:name_tag", "name": "Dinnerbone"}` | An item with a custom name (follows the [text](#text) rules). |
| `{"item": "minecraft:potion", "potion": "minecraft:swiftness"}` | A potion, splash potion, lingering potion or tipped arrow. |
| `{"item": "minecraft:leather_helmet", "dyed": "red"}` | A dyed item. A dye colour name or a hex colour. |
| `[ ... ]` | A list of any of the above. |
| `{"stacks": ..., "note": "text"}` | In a hand-written recipe: the slot's stacks plus a tooltip line. |

## Examples

### Furnace with a looping fuel bar

`data/tei/menu/recipe/minecraft_smelting.json`:

```json
{
  "category": "minecraft:smelting",
  "title": "tei.category.minecraft.smelting",
  "icon": "minecraft:furnace",
  "width": 82,
  "height": 54,
  "order": 10,
  "workstations": ["minecraft:furnace"],
  "decorations": [
    { "type": "bar", "x": 0, "y": 50, "width": 82, "height": 3, "time": 10000, "reverse": true, "color": "#FFAA3F", "background": "#40000000" }
  ]
}
```

### Rename a loot window

`data/tei/menu/loot_table/hero_loot.json`:

```json
{ "category": "tei:hero_loot", "title": "Village Gifts" }
```

### Your own structure window

`replace: true` turns off TEI's built-in structure window, and this file builds a new one from the
`structures` list. Drop `replace` to add it as a second window next to TEI's.
`data/mypack/menu/other/structures.json`:

```json
{
  "category": "tei:structures",
  "replace": true,
  "title": "Dungeons",
  "icon": "minecraft:filled_map",
  "for_each": "structures",
  "id_prefix": "tei:structure/",
  "width": 162,
  "height": 112,
  "slots": [
    { "x": 0, "y": 0, "source": "{icon}", "role": "catalyst" },
    { "x": 0, "y": 22, "source": "{mobs}", "grid": 9, "role": "output" },
    { "x": 0, "y": 58, "source": "{loot}", "grid": 9, "role": "output" }
  ],
  "decorations": [
    { "type": "text", "x": 22, "y": 1, "text": "{name}" },
    { "type": "text", "x": 22, "y": 11, "text": "{dimension_names}", "color": "#555555" }
  ],
  "tooltips": [
    { "x": 22, "y": 0, "width": 140, "height": 10, "lines": ["{structure}", "{placement}"] },
    { "x": 22, "y": 10, "width": 140, "height": 10, "text": "Biomes ({biome_count})", "list": "{biomes}", "list_kind": "biome" }
  ]
}
```

### A window per biome

`data/mypack/menu/other/biomes.json`:

```json
{
  "category": "mypack:biomes",
  "title": "Biomes",
  "icon": "minecraft:grass_block",
  "for_each": "biomes",
  "width": 162,
  "height": 64,
  "slots": [
    { "x": 0, "y": 12, "source": "{structure_icons}", "grid": 9, "role": "output" },
    { "x": 0, "y": 46, "source": "{ores}", "grid": 9, "role": "output" }
  ],
  "decorations": [
    { "type": "text", "x": 0, "y": 1, "text": "{name}" },
    { "type": "text", "x": 0, "y": 36, "text": "Ores: {ore_count}", "color": "#555555" }
  ],
  "tooltips": [
    { "x": 0, "y": 0, "width": 162, "height": 10, "text": "Structures ({structure_count})", "list": "{structures}", "list_kind": "structure" }
  ]
}
```

## Troubleshooting

- The server log says `[TEI] Loaded N menu file(s)` after start and every `/reload`. The game log says
  `[TEI] Received N recipe menu(s)` when they arrive.
- A broken file is logged as `Could not read menu`, a broken element as `Bad menu element`, and an
  unknown type as `Unknown menu element type`. Only the broken part is skipped.
- A placeholder that can't be filled stays as written, for example `{field:typo}`.
