# Colors in text

Every text Flint shows understands these codes, until the next one:

| | | | |
|---|---|---|---|
| `&0` black | `&1` dark blue | `&2` dark green | `&3` dark aqua |
| `&4` dark red | `&5` dark purple | `&6` gold | `&7` gray |
| `&8` dark gray | `&9` blue | `&a` green | `&b` aqua |
| `&c` red | `&d` pink | `&e` yellow | `&f` white |
| `&l` bold | `&o` italic | `&n` underlined | `&m` struck through |
| `&k` scrambled | `&r` plain again | `&&` the character & | |

A color ends bold and the like, so write `&c&lWarning`, not `&l&cWarning`.
