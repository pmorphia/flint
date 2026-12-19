# What a mod can use

Mods are compiled with `flywheel --jar`, which is experimental and supports a part of Flywheel:
functions, `int`, `double`, `bool`, `string`, `if`, `while`, `for` over ranges, top-level variables,
and modules. Not yet: arrays, maps, classes, `try`, lambdas, and the standard library. Anything
missing is an error that says so when you build.

What to do meanwhile:

| Instead of | Use |
|---|---|
| string methods | `flint.contains`, `flint.part`, `flint.replace`, ... (`flint docs api`) |
| `int(text)`, `double(text)` | `flint.to_int(text)`, `flint.to_number(text)` |
| a list | one text, with `flint.part` and `flint.part_count` |
| a map | `flint.save_int("coins/" + flint.uuid(player), 5)` and the like, which also last |
| a lambda | the name of a function, and the `data` text many calls pass on to it |
| anything the game's commands do | `flint.run("...")` |

Java's own static methods and constructors are available with `import java` (see Flywheel's
documentation of jars).
