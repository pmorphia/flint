# A mod's files

```
ruby_tools/
  ruby_tools.fw            the mod
  tests.fw                 functions named test_..., for `flint test`
  jar.cw                   settings
  recipes.cw               recipes
  icon.png                 shown in lists of mods (optional)
  assets/textures/item/    pictures of items: ruby.png for flint.item("ruby")
  assets/textures/block/   pictures of blocks
  mods/                    jars of other mods to run with (optional)
  build/                   the finished jar
  .flint/                  development worlds, logs, and downloads; safe to delete
```

## Pictures, names, and drops

A 16 by 16 PNG is all an item or block needs. Flint writes the models, the item definitions, block
states, names (`ruby_sword` becomes "Ruby Sword"), drops (a block drops itself), and makes
pickaxes the tool for blocks. A file of your own replaces what Flint would write: `assets/` is the
mod's part of a resource pack and `data/` its part of a data pack. So
`assets/models/item/ruby.json` is another model, `assets/lang/en_us.json` has other names (only
those that differ), and `data/loot_table/blocks/ruby_ore.json` other drops. Files in `resources/`
go into the jar as they are, for anything outside the mod's own name.

## recipes.cw

Each section makes the item it is named after.

```markdown
# ruby_sword

> shape = R / R / S

> R = ruby

> S = stick

# ruby

> smelt = ruby_ore

> xp = 1.0
```

| Entry | Meaning |
|---|---|
| `shape` | rows of a crafting grid, separated by `/`; `.` is an empty place, and each letter has its own entry |
| `from` | ingredients in any order, separated by commas |
| `smelt`, `blast`, `smoke`, `campfire` | what is cooked; `xp` and `seconds` go with them |
| `count` | how many it makes (1) |
| `makes` | the item, when the section has another name: for a second recipe |

Names without a `:` are the mod's own or Minecraft's; `#planks` is any item with that tag.

## jar.cw

The `Jar` section is the compiler's (id, name, version, description); Flint adds its library to
`classpath` there. The others are Flint's:

| Section | Entry | Meaning |
|---|---|---|
| `Flint` | `main` | the mod's file; `ID.fw` otherwise |
| | `minecraft` | the game version, `26.4.1` |
| | `mods` | other mods to run with, from modrinth.com |
| | `requires` | ids of mods that players must have too |
| | `authors`, `license`, `website` | shown in lists of mods |
| | `username` | your name in the development game (`Dev`) |
| | `memory` | for each game process (`2G`) |
| `Server` | any | entries of `server.properties` for the development server |
| `World` | `type` | what new development worlds are: `flat` (the default), `normal`, `large_biomes`, or `amplified` |
| | `seed` | the same land every time; without one, each new world is different |

A world that exists stays as it is: `--fresh` makes a new one. `flint test` always has a flat one.
