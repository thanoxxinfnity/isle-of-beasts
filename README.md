# Isle of Beasts

A hand-painted monster-hunting game for Android, in landscape.
You are a lone hunter on an island full of beasts: survive the waves, slay
monsters, collect gold and potions, upgrade your blade every second wave.

Everything is rendered like an oil painting: warm parchment sea, layered
brush-stroke island rings, lantern-lit monsters. Built with Kotlin and
Jetpack Compose (Canvas), no game engine, no image assets: every shape is
drawn procedurally.

## Monsters

| Beast | Behaviour |
|---|---|
| Mire Crawler | fast, weak, swarms you |
| Bristle Boar | sturdy charger, hits hard |
| Shrieker | quick flier, erratic |
| Blood Brute | heavy tank, big damage |
| Ember Wyrm | boss-tier dragon, breathes fire when enraged |

Monsters enrage below 35% HP, drop gold and potions, and come in endless
waves that grow stronger.

## Controls

- **Left half of the screen**: drag to move (virtual joystick).
- **Right half**: drag to swing your weapon.
- **Tap the title / death screen**: start or restart.

## Build

The APK is built by GitHub Actions on every push to `main`:
`.github/workflows/build.yml` builds `assembleDebug` and publishes the APK
as a release artifact.

Locally:

```
cd android-app   # not needed: the module is at the repo root
gradle assembleDebug
```

Requires JDK 17 and Android SDK 34.

## Layout

```
app/src/main/java/com/inkandfang/isle/
  MainActivity.kt          entry point
  game/Vec.kt              tiny 2D vector
  game/Palette.kt          oil-painting colour palette + noise
  game/WorldMap.kt         island outline, forests, rocks, collision
  game/Model.kt            player, beasts, pickups, particles, combat math
  game/GameEngine.kt       game loop: waves, combat, pickups, state
  ui/IsleApp.kt            Compose canvas: painting renderer, HUD, input
```
