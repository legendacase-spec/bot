# SortBot (Minecraft 1.16.5 Fabric Mod)

An owner-bound autonomous inventory sorting and item delivery companion bot using Yarn mappings (`1.16.5+build.10`) and Fabric API (`0.42.0+1.16`).

## Build the JAR with Python

1. Ensure you have **Python 3.8+** and **JDK 17** installed (`JAVA_HOME` pointing to JDK 17).
   - Fabric Loom 0.10 runs Gradle on JDK 16/17 while compiling **Java 8 bytecode** for Minecraft 1.16.5.
2. Run:

```bash
python3 build_jar.py
```

The script automatically downloads Gradle `7.3.3` into `.gradle-local/` if you don't have Gradle 7.x installed, compiles the mod, and copies the finished `sortbot-1.0.0.jar` right next to `build_jar.py`.

Use `python3 build_jar.py --clean` for a clean rebuild.

## Install

Place `sortbot-1.0.0.jar` and **Fabric API `0.42.0+1.16`** inside your Minecraft 1.16.5 `mods/` folder.

## In-Game Chat Commands

Prefix any command with `bot.` (spacing like `bot. spawn` is also accepted):

- `bot.spawn` / `bot.recall` / `bot.home`
- `bot.come` / `bot.come collect` / `bot.collect nearby`
- `bot.bring <amount> <item>`
- `bot.sort` / `bot.deposit` / `bot.inventory` / `bot.clear`
- `bot.follow` / `bot.stay` / `bot.speed <1|2|3>`
- `bot.status` / `bot.name <text>` / `bot.silent` / `bot.talk` / `bot.help`
- `bot.autocollect <on|off>` / `bot.protect <on|off>`
- `bot.setchest <tools|blocks|food|valuables|combat|misc>` (look at a chest within 6 blocks)
