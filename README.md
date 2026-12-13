# SkipoKT

Application Builder & Composition Engine (`Skipo`) for Kotlin / Android in the **ULTRST Armada** ecosystem.

## Responsibilities
- Composes `KloksKT` services and `FloksKT` UI planes (`AUTH`, `WORKSPACES`, `MAIN`, `SETTINGS`)
- Capability resolution & `.skipo` manifest contracts (`SkipoManifest`)
- Composition drift verification (`SkipoComposer.verifyDrift()`)

## Layering
`GutKT` -> `KrnlKT` -> `FrnlKT` -> `KloksKT` -> `FloksKT` -> `SkipoKT`.

## Build & Test
```bash
gradle test --no-daemon
```
