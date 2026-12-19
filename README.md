# Flint

Minecraft mods in [Flywheel](https://flywheel.polymorphia.dev), and a command that runs the game
with them.

```flywheel
import flint

flint.item("ruby")
flint.on("join", "welcome")
flint.command("heal [who:player]", "heal", op=true)
flint.key("dash", "r", "dash")

function welcome(flint.Player player)
    flint.title(player, "&cHello {flint.name(player)}")
    flint.give(player, "mymod:ruby", 3)
end

function heal(flint.Player who)
    flint.heal(who)
end

function dash(flint.Player player)
    if flint.ready(player, "dash", 3.0) do
        flint.dash(player, 1.5)
        flint.particles(flint.place_of(player), "cloud")
    end
end
```

**Flint is experimental.** It makes mods for Minecraft 26.4.1 with [Fabric](https://fabricmc.net),
compiled to Java bytecode by `flywheel --jar`. A mod can use
[all of Flywheel but a few modules](docs/limits.md).

## Start

You need Flywheel 2.37 or later, a JDK (version 25 or later), and `curl`.

```sh
pulley pull polymorphia.flint     # answer yes to installing the flint command
flint doctor                      # checks what is needed
flint new ruby_tools
cd ruby_tools
flint dev --client                # the game with your mod, restarted when you save
```

To use another Flywheel than the one in your PATH, set `FLYWHEEL_COMPILER` to it. From a
checkout, the command is `flywheel /path/to/flint/command.fw -- new ruby_tools`.

| | |
|---|---|
| `flint client` | the game with your mod, in a flat world |
| `flint server` | a local server with your mod |
| `flint play` | a server and a client that joins it |
| `flint test` | your `test_` functions, run inside the game |
| `flint add sodium` | play with other mods from Modrinth |
| `flint build` | the jar to publish |

## What is in it

- **Events**: joining, chat, breaking and using blocks, damage, death, ticks, and more; return
  `false` to stop one. [Events](docs/events.md)
- **Commands** from one line, `"bank give <who:player> <amount:int> [reason:text]"`, with the
  game's own completion and checks.
- **Items, food, tools, and blocks** from a name and a picture. Models, names, drops, and a
  creative tab are written for you, and recipes are a few lines. [A mod's files](docs/project.md)
- **Menus** made of items, sidebars, boss bars, titles, text on the screen, and keys.
- **Players, entities, worlds**: teleport, launch, heal, spawn, explode, fill, particles, sounds,
  effects, and `flint.run` for every command the game has.
- **Time**: `flint.after`, `flint.every`, and cooldowns with `flint.ready`.
- **Saved values** kept in the world, and **settings** that server owners can edit.
- **Tests** that run in a real game, with a pretend player.

[All functions](docs/api.md) · [The command](docs/command.md) · [Limits](docs/limits.md) ·
[Colors](docs/colors.md)

## Working on Flint

`java/` is the part that runs in the game. `flint.fw` and `docs/api.md` are written from
`java/polymorphia/flint/Flint.java` by `flywheel tools/bindings.fw`. `flywheel --test tests/`
checks the command's parts, and `flint test` in `tests/game` tries the functions in the game.

Flint is not affiliated with Mojang or Microsoft. Minecraft is downloaded from Mojang, never
shipped with Flint.
