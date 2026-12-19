# Events

`flint.on(EVENT, FUNCTION)` at the top level of a mod calls a function, given by its name, each
time something happens:

```flywheel
import flint
flint.on("chat", "no_shouting")

function no_shouting(flint.Player player, string message) returns bool
    if message == flint.upper(message) and flint.length(message) > 5 do
        flint.tell(player, "&cPlease don't shout")
        return false          # nobody sees the message
    end
    return true
end
```

A function may leave out parameters from the end. A wrong name or parameter is reported when the
game starts.

| Event | Parameters | Return false to |
|---|---|---|
| `start` | | |
| `stop` | | |
| `tick` (20 times a second) | | |
| `join` | `flint.Player player` | |
| `leave` | `flint.Player player` | |
| `chat` | `flint.Player player, string message` | hide the message |
| `break_block` | `flint.Player player, flint.Place place, string block` | keep the block |
| `use_block` (right click) | `flint.Player player, flint.Place place, string block` | ignore the click |
| `use_item` (right click) | `flint.Player player, flint.Stack stack` | ignore the click |
| `use_entity` (right click) | `flint.Player player, flint.Entity entity` | ignore the click |
| `attack` | `flint.Player player, flint.Entity target` | stop the attack |
| `hurt` | `flint.Entity entity, double amount, string cause` | prevent the damage (but not `/kill` or the void) |
| `death` | `flint.Entity entity, string cause` | |
| `respawn` | `flint.Player player` | |
| `change_world` | `flint.Player player, flint.World world` | |

`death` and `hurt` are for mobs and players alike: ask `flint.is_player(entity)`, then
`flint.as_player(entity)`. Causes are the game's names, such as `fall`, `lava`, or `player`.

Other ways to have a function called: `flint.after` and `flint.every` (time), `flint.command`,
`flint.key`, `flint.when_used` (one item), and `flint.button` (menus).

Functions may be in other modules of the mod. An error in one is logged with its line, and the
game goes on.
