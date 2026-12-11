# Auto Fish

A client-side Minecraft Forge 1.8.9 mod with OneConfig settings.

## Features

- Enable or disable auto fishing from the OneConfig menu.
- Automatically casts a fishing rod when enabled and a rod is held.
- Tracks your bobber and detects bites from its downward motion, with a nearby splash-event fallback.
- Randomized reel reaction and recast delays, each with adjustable minimum and maximum values.
- Disable delay randomization to use each delay's minimum value.
- Only operates while holding a fishing rod.

Auto fishing is disabled by default. Enable **Enable auto fishing** in OneConfig; hold a fishing rod and the mod will cast it for you. This runtime toggle always resets off after restarting Minecraft.

## Build

Requires JDK 17 or newer. On Windows, run:

```text
gradlew.bat build
```

The remapped mod jar is written to `build/libs/`.
