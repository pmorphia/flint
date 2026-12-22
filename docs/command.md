# The flint command

| Command | Does |
|---|---|
| `flint new NAME` | starts a mod that has an item, a tool, a block, recipes, a command, and a test |
| `flint dev` | runs a server, and again with a new build whenever a file changes; `--client` (`-c`) also opens a game that joins it |
| `flint client` | opens the game with the mod, in a creative world, flat unless [`jar.cw`](project.md) says otherwise; `--menu` stays in the menu, `--fresh` makes a new world; `--hidden FILE` loads without a window and waits |
| `flint server` | runs a server you can type commands to; `--lan` lets others join, `--port N`, `--fresh` |
| `flint play` | a server and a client that joins it; both end when the client is closed |
| `flint test` | calls the `test_` functions in a server, or with `--client` in a game window |
| `flint check` | looks for mistakes only |
| `flint build` | writes `build/ID-VERSION.jar` |
| `flint add NAME`, `flint remove NAME` | run with other mods from modrinth.com, and what those need |
| `flint update` | gets the newest Fabric and the newest of those mods |
| `flint docs WORD` | shows a guide, or the functions that mention a word |
| `flint info`, `flint doctor`, `flint clean` | what the mod has; whether this computer is ready; remove `build/` and `.flint/` |

The first start downloads Minecraft and Fabric into `~/.cache/flint` (or `FLINT_HOME`), checked
against their published checksums where there are any. All mods share it, and later starts work
offline. `--no-sounds` leaves out about 400 MB.

A server asks once whether you accept [Minecraft's EULA](https://aka.ms/MinecraftEULA);
`--accept-eula` answers for scripts.

The development server does not check who joins, so it listens only to this computer, and the
name in `username` is an operator. With `--lan` it listens to the network, players must be signed
in to Minecraft, and nobody is an operator until you type `op NAME`.

When `flint dev` restarts the server, a client that is open is disconnected and can join again.
New items, blocks, keys, and pictures need the client restarted too: close it, and the next
change opens it again.

## A game that waits

`flint client --hidden FILE` is for editors: the game loads the mod and its world without showing a
window, makes no sound, pauses, and prints `[flint] ready, and hidden`. Write the process id of the
program it waits for into FILE before starting it. When FILE says `show`, the window appears and the
game goes on; players join the mod only then. When that program ends first, or FILE is deleted, the
game closes.
