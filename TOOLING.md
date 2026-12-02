# Tooling

Helper scripts and workflows used to build, vendor, verify and release Compose
Desktop Native. This file is the single reference for them; README.md and
CLAUDE.md link here instead of repeating it. Architecture, source sets and
vendoring rules are in [CLAUDE.md](CLAUDE.md).

## Native libraries

SDL3 is built from source as a static library and linked straight into the
executable. One script does it on every OS; output lands in the gitignored
`libs/SDL3`, and the version is pinned in `scripts/build-sdl/build-sdl.properties`.

```bash
python3 scripts/build-sdl/build-all.py
```

Run it once per machine, and again after bumping the pinned version. Per-host
requirements (`ninja` is fetched when absent):

- **every host**: `git`, `cmake`, Python 3
- **macOS**: Xcode command line tools
- **Linux**: gcc and the X11 / Wayland / audio dev headers (the apt list is in
  `.github/workflows/publish.yml`, "Install Linux SDL build deps")
- **Windows**: a mingw-w64 `g++` on `PATH` (SDL's GameInput backend needs C++;
  Kotlin/Native's bundled mingw is C-only)

Any key of `build-sdl.properties` can be overridden by an environment variable
of the same name (`SDL_REF=main python3 scripts/build-sdl/build-all.py`), and a
`KEY_macos` / `KEY_linux` / `KEY_windows` key applies to one host only.

Unused SDL subsystems (audio, joystick, haptic, camera, GPU, ...) are switched
off in `build-all.py`; re-enable the matching `-DSDL_*` flag there if an app
needs one.

## Vendoring upstream code

Most `androidx.compose.*` code (and the vendored Koin / Coil / Pulse modules) is
copied byte for byte into each module's gitignored `src/vendor/`. A
`compose-fork.txt` manifest per module says what to copy; the pinned refs live
in `scripts/compose-fork/compose.properties`. Manifest format and sync details:
[scripts/compose-fork/README.md](scripts/compose-fork/README.md).

```bash
scripts/compose-fork/sync.sh                                 # every module
scripts/compose-fork/sync.sh compose/ui/ui/compose-fork.txt  # one module
```

Run it after a fresh checkout or a ref bump. Guardrails:

```bash
python3 scripts/compose-fork/check-vendor-clean.py  # src/vendor matches the pins (re-runs sync!)
python3 scripts/compose-fork/check-vendor-drift.py  # hand-edited copies vs their VENDOR-BASE
python3 scripts/compose-fork/audit-exclusions.py    # every `!` exclusion is classified
```

- `check-vendor-clean` runs a full sync and then diffs, so any hand edit under
  `src/vendor/` is **overwritten**, not just reported. Exit 0 clean, 1 drift,
  2 sync failed.
- `check-vendor-drift` reads the `// VENDOR-BASE:` header of every manual vendor
  and, with the local upstream clone, says whether upstream really changed since
  that base (reconcile by hand) or the stamp is just old (re-stamp).
- `audit-exclusions` classifies each `!` line as manual vendor (`VENDOR-BASE`),
  reimplementation (`VENDOR-REIMPL`, not drift-tracked) or orphan, and fails on a
  local counterpart with neither marker.

Run all three on every ref bump.

### Coverage against upstream

```bash
./gradlew apiDump && python3 scripts/compose-coverage.py   # per-module coverage tables
python3 scripts/compose-coverage.py --missing ui-text      # uncovered declarations
```

Also `--packages`, `--extras`, `--all`; see the script header.

## Verification

### One-command gate (macOS / Linux)

```bash
scripts/verify-mac.sh                          # run after any renderer or layout change
scripts/verify-mac.sh --update-perf-baseline   # re-seed the perf baseline first
```

It runs the vendor drift and clean checks, builds `:demo` and `:apidemo`, runs
the probes `--nav3test --backtest --clicktest --scrolltest --multiwintest`, the
parity sweep, a memory soak (`--soaktest`) and a frame-time spot check against
`build/verify-mac/perf-baseline.txt` (+20% fails). It needs an Apple Silicon Mac
or Linux: parity has no Intel macOS target.

### Parity: native vs JVM

`:demo` renders the same shared screens on this port and on stock JVM Compose
Desktop. `parity.py` screenshots every screen on both and pixel-diffs them; a
screen that diverges is a porting bug. It gates against
`scripts/parity/baselines.json`, keyed by native target: a screen fails when it
exceeds its baseline by more than max(3 points, 25%).

```bash
python3 scripts/parity/parity.py                     # all screens, host target
python3 scripts/parity/parity.py Buttons Shapes      # a subset
python3 scripts/parity/parity.py --no-build          # reuse the last renders
python3 scripts/parity/parity.py --update-baselines  # re-seed (say why in the commit)
```

Only `macosArm64` has baselines today; other targets run without gating. Reading
the output: [scripts/parity/README.md](scripts/parity/README.md).

### Demo probes

`:demo` has headless probes, one CLI flag per run. Most drive input through
injected SDL events and print a verdict; run them on every host you ship.

```bash
./demo/build/bin/macosArm64/debugExecutable/demo.kexe --clicktest
```

| Prints PASS / FAIL | What it covers |
|---|---|
| `--clicktest`, `--toggletest`, `--scrolltest`, `--keytest`, `--imetest`, `--cursortest` | pointer, toggleable, wheel, key + focus, IME, cursors |
| `--backtest` | Escape / back navigation |
| `--menudialogtest`, `--dialoganimtest` (screenshots) | menu -> dialog handoff, dialog buttons, scrim, dialog animation |
| `--nav3test`, `--adaptivetest`, `--sharedtest` | Navigation 3 + ViewModels, material3-adaptive on resize, shared elements |
| `--multiwintest`, `--hiddentest`, `--windowstatetest` | windows: lifecycle, hidden frames, `WindowState` sync |
| `--paragraphtest`, `--linemetricstest`, `--lineheighttest`, `--imagebytestest` | text layout and image decoding |
| `--soaktest` | memory soak (`CDN_SOAK_SCREEN`, `CDN_SOAK_STATIC`, `CDN_SOAK_CYCLES`) |

Trace or screenshot dumps, read by hand: `--searchesctest`, `--animvistest`, `--blendtest`
(`--blendshot=`), `--fonttest`, `--italictest`, `--localetest`,
`--winattrtest`, `--windowinfotest`, `--traytest`, `--metricsprobe` (text
metrics; compare with the JVM's `./gradlew :demo:run --args=--metrics`).
The full list is the dispatch in `demo/src/nativeMain/kotlin/MainNative.kt`.

Other demo flags (`demo/src/nativeMain/kotlin/utils/CliArgs.kt`):
`--gpu=auto|cpu|metal|opengl`, `--screen=<Name>`, `--screenshot=<path.bmp>`
(capture once settled, then quit), `--width=` / `--height=` (default 1000 x 700),
`--frames=<N>` (settle cap). The JVM side takes `--screenshot-all=<dir>`.

### Interaction probe (Windows only)

`scripts/probe/probe.py` launches a native app, sends window-relative input and
captures the client area through Win32 (`PrintWindow`), even when the window is
covered. On macOS and Linux, use the demo probes above or
`--screen=... --screenshot=...` instead. Details:
[scripts/probe/README.md](scripts/probe/README.md).

### Frame profiler

`CDN_PROFILE=1` (or `CDN_PROFILE=<path>`) writes average / max milliseconds per
main-loop phase (events, app, pump, render, and within render acquire, layout,
draw, present) to `cdn_profile.log` every couple of seconds. `CDN_FORCERENDER=1`
renders every frame so an idle screen still gives steady-state timings.

```bash
CDN_PROFILE=1 CDN_FORCERENDER=1 ./demo/build/bin/macosArm64/debugExecutable/demo.kexe
```

`present` waits for vsync, so profile at the target refresh rate before reading
anything into a frame-rate gap.

### Windows

The macOS gate can't cover mingwX64. On a Windows host, build and run both apps,
run the demo probes, and run `gradlew compileCommonMainKotlinMetadata` (only
Windows compiles the full common-metadata variant table, see "Cut a release").

```bat
gradlew.bat :demo:runDebugExecutableMingwX64
gradlew.bat :apidemo:runDebugExecutableMingwX64
```

mingwX64 links the bitsycore skiko fork (`skikoMingw` in the catalog, from the
public `https://maven.bitsycore.com/releases`); the bridge plugin puts
`skiko-windows-x64.dll` and `icudtl.dat` next to the exe. The fork is built and
published by its own repository (`bitsycore/skiko`), separately from this repo's
releases.

## Gradle properties

| Property | Effect |
|---|---|
| `-PskikoMingwVersion=<v>` | use another skiko fork build on mingwX64 |
| `-PsubsetIcons=true` | subset bundled Material Symbols fonts to the icons used (needs `hb-subset` on `PATH`; on in `gradle.properties`) |
| `-PcompressResources=true` | DEFLATE `data.kres` entries (on in `gradle.properties`) |
| `-PbundleDefaultFont=false` | don't bundle the Noto default fonts |
| `-PuseGithubPackages=true` (+ `-PconsumeVersion=<v>`) | build the apps against published klibs instead of project modules |
| `-PforceMingw=true` | declare mingwX64 on a non-Windows host |
| `composeDesktopNative.substitution=false` | bridge plugin keeps packaging / DSL but stops substituting (set in-repo) |
| `composeDesktopNative.version=<v>` | port klib version the bridge substitutes |

## Other scripts

- `scripts/make-app-icon.py` - PNG to `.rgba` runtime icons / `.ico` (the bridge
  plugin does the same in Kotlin for apps).
- `scripts/generate-material-symbols.py` - regenerates the Material Symbols
  codepoint maps in `:utils:material-symbols`.
- `scripts/subset-material-symbols.py` - the `hb-subset` step behind `-PsubsetIcons`.

## Consuming the port

Third-party apps apply the bridge Gradle plugin and declare the official Compose
coordinates: [gradle-plugin/compose-desktop-native-bridge/README.md](gradle-plugin/compose-desktop-native-bridge/README.md).

## Versioning and releasing

### Version map

| Version | Where | Notes |
|---|---|---|
| Release | The git tag `v<compose version>-<n>` (e.g. `v1.13.0-1`). `PUBLISH_VERSION` (from the tag) feeds `vPublishVersion` in `build.gradle.kts`, which strips the `v`. | Set by the tag. A non-publish build is `0.0.0-SNAPSHOT`. Publish groups are per area (`com.bitsycore.compose.ui:ui`, ...; `groupFor()` in the root build). |
| Vendored Compose | `COMPOSE_CORE_REF`, `COMPOSE_REF` in `compose.properties`, plus `compose` in `gradle/libs.versions.toml`. | Durable tags only (upstream may GC a `+dev` commit). The catalog's `compose` also drives the JVM parity leg, so it must be published on Maven Central. |
| Vendored ecosystem libs | `KOIN_REF`, `COIL_REF`, `PULSE_REF` in `compose.properties`, plus `koin` / `coil` in the catalog. | Each repo gets its own sibling clone (`../cmp-ref-koin`, ...). Re-sync, then `apiDump`. |
| Skiko | `skiko` (official) and `skikoMingw` (fork) in the catalog. | Keep the fork's `-mingw.N` base equal to `skiko`. The fork keeps upstream's `org.jetbrains.skiko.*` packages; only the Maven coordinate differs. |
| SDL3 | `scripts/build-sdl/build-sdl.properties` | Rebuild `libs/` after a change. |
| Bridge substituted version | The bridge plugin's own version; consumers override with `composeDesktopNative.version`. | Plugin and klibs ship from the same tag. |

### Bump an upstream ref

1. Edit the `*_REF` in `compose.properties` (and the matching catalog entry if
   the coordinate version moved).
2. `scripts/compose-fork/sync.sh`
3. `check-vendor-drift.py`: reconcile manual vendors whose upstream base really
   changed, re-stamp the rest. Then `audit-exclusions.py`, then
   `./gradlew apiDump` and review the klib API diff.
4. Build and fix the fallout.
5. `scripts/verify-mac.sh` green, plus the Windows checks above.
6. Re-seed parity baselines only if the difference legitimately moved
   (`parity.py --update-baselines`), and say why in the commit.

### Cut a release

1. Finish the ref-bump flow; the catalog's `compose` equals `COMPOSE_CORE_REF`.
2. On Windows: `gradlew compileCommonMainKotlinMetadata`. Only the Windows publish
   job declares every target, so it owns the root KotlinMultiplatform
   publications; a metadata error there breaks every consumer.
3. On Windows (JDK 21, like CI): `./gradlew apiDump` and commit the diff.
   `apiCheck` isn't a gate yet; regenerating each release keeps the baselines
   honest.
4. `git tag v<compose>-<n> && git push origin v<compose>-<n>` triggers
   `.github/workflows/publish.yml` (re-run by hand: `workflow_dispatch` with
   `--ref <tag>`).
5. Check a consumer build resolves the new version through the bridge (for
   example `bitsycore/compose-desktop-native-bridge-example`).

What the publish job does, so you can read a failure:

- Each host publishes its own target's publications to **GitHub Packages**, then
  to **maven.bitsycore.com** (`BITSYCORE_MAVEN_USER` / `BITSYCORE_MAVEN_TOKEN`
  secrets). Windows also publishes the root KotlinMultiplatform metadata and the
  bridge plugin.
- GitHub Packages forbids overwriting a file, so after a half-finished upload the
  job deletes this host's versions for the tag and retries. That needs the
  workflow's `MODULES` list to name every published module (`kPublishedLibs` in
  the root build; unpublished ones like `material-symbols` stay out). The
  maven.bitsycore.com step just retries.
- The Windows job builds from a copy on `C:`: the runner's `D:` drive is ReFS,
  where Kotlin/Native's linker can't write the exe.
- The demo and apidemo binaries are zipped and attached to the GitHub Release.
  `fail-fast` is off, so one failing host doesn't stop the others; check every
  job before announcing a release.
