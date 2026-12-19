# What a mod can use

Mods are compiled with `flywheel --jar`, so they can use the whole language: classes, arrays, maps,
lambdas, `try`, `spawn`, and the rest. Of the standard library, only `sqlite`, `desktop`, and `ffi`
are missing, and so are imports of C, C++, Rust, and Zig sources: they need native code. Using one
is an error that says so when you build.

Things to know:

- Flint calls your functions by name, so `flint.on("join", "welcome")` takes the name of a function,
  not a lambda. A function that Flint calls has parameters of the types its documentation lists.
- An array or a map lasts while the server runs. To keep something longer, use `flint.save_int`,
  `flint.save_text`, and the like (`flint docs api`).
- The game waits for your functions. Work that takes long belongs in a task (`spawn`), but the game
  itself may be changed only by the functions that Flint calls.
- `flint.contains`, `flint.part`, `flint.to_int`, and the other text functions do what Flywheel's own
  string methods and casts do now.

Java's own classes are available with `import java` (see Flywheel's documentation of jars).
