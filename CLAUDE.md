# CLAUDE.md

Guidance for agents working in this repository. Read this first, then the files
it points to.

## Documentation map

- [README.md](README.md) - public overview, quickstart, versions.
- [TOOLING.md](TOOLING.md) - every script and workflow: SDL build, vendor sync and
  guardrails, verify-mac, parity, demo probes, profiler, Gradle properties,
  version map, ref-bump and release runbooks. **Commands live there, not here.**
- [PLAN.md](PLAN.md) - open work only (verification owed, native-actual gaps,
  build/CI cleanup, accepted gaps). Delete an item when it's done.
- [gradle-plugin/compose-desktop-native-bridge/README.md](gradle-plugin/compose-desktop-native-bridge/README.md) -
  the consumer-side bridge plugin.
- [scripts/compose-fork/README.md](scripts/compose-fork/README.md) - manifest format.
- This file - architecture, module layout, vendoring rules, source sets, density
  flow, conventions, pitfalls.

## What this project is

**Compose Desktop Native** (`rootProject.name = "ComposeDesktopNative"`) - Compose
Multiplatform as Kotlin/Native binaries, no JVM: macosArm64, linuxX64,
linuxArm64, mingwX64.

- **Runtime**: the official `org.jetbrains.compose.runtime` klibs from Maven
  (composition, snapshots, recomposer). Never vendored, never reimplemented.
- **UI layers** (`androidx.compose.ui.*`, `.foundation.*`, `.animation.*`,
  `.material3.*`): vendored from upstream, plus project actuals where upstream's
  platform layer (AWT / UIKit / skiko windowing) doesn't apply.
- **Rendering**: Skia everywhere behind one `RenderBackend` - Metal on macOS,
  OpenGL on Linux and Windows, CPU raster as an automatic fallback. Retained
  per-node display lists: transform / alpha / clip changes replay without
  re-recording; only a content change or resize re-records. Dirty-region
  rendering is a non-goal.
  - macOS + Linux link the **official Skiko** klibs.
  - mingwX64 links the **bitsycore skiko fork** (`com.bitsycore.skiko:skiko`,
    version `skikoMingw` in the catalog): skiko + Skia built into
    `skiko-windows-x64.dll`, bound through an embedded GNU import lib. The bridge
    plugin puts the DLL and Skia's `icudtl.dat` next to the exe.
- **Text**: upstream's skiko engine (`SkikoParagraph`, `FontCache`), vendored into
  `:compose:ui:ui-skiko` since CMP 1.13.
- **Platform**: windowing, input, clipboard, dialogs, cursors, filesystem paths -
  all through **SDL3**, linked statically.

## Module layout

One Gradle module per upstream artifact. The directory mirrors upstream's
`compose/` path and the Gradle path mirrors the directory (`:compose:ui:ui` is
`compose/ui/ui/`); `settings.gradle.kts` is a plain `include(...)` per module, and
container projects (`:compose`, `:compose:ui`, ...) hold no code.

| Directory | What | Notes |
|---|---|---|
| `compose/ui/ui` | `androidx.compose.ui.*` core (Modifier, LayoutNode, input, focus, semantics) + `com.compose.sdl.*`: the RenderBackend, GPU bridges, SDL <-> Compose bridges | |
| `compose/ui/ui-graphics` | graphics API (Canvas / Paint / Path / GraphicsLayer) + a few Skia-typed helpers | SDL-free |
| `compose/ui/ui-text` | text API (Paragraph, fonts) | Skia-free since 1.13 |
| `compose/ui/ui-skiko` | upstream's Skia implementation of ui-graphics + ui-text (new upstream module in 1.13): `SkiaBackedCanvas`, `SkiaGraphicsContext`, the text engine, `FontCache`, registered via `registerSkikoComposeImplementation()`. Port extras: `BundledFonts`, `fontFromBytes`, `SkiaImageCache` | two skiko branches, see Pitfalls |
| `compose/ui/ui-{util,geometry,unit,backhandler,tooling-preview}` | the small ui artifacts | |
| `compose/animation/{animation-core,animation,animation-graphics}` | animation | |
| `compose/foundation/{foundation,foundation-layout}` | foundation | |
| `compose/material3/material3`, `material3-ripple` | Material 3 (`material3-ripple` is new in 1.13) | |
| `compose/material3/adaptive/{adaptive,adaptive-layout,adaptive-navigation,adaptive-navigation3}` | material3-adaptive, vendored verbatim | upstream publishes apple targets only |
| `compose/material/material-ripple` | M2 ripple | |
| `compose/desktop/native/desktop-native-window` | the app shell: `nativeComposeApp { Window() }`, Tray, main loop | project API, not an upstream artifact |
| `sdl/sdl-core` | the naked `sdl3` cinterop, no Compose dependency | |
| `components/resources/components-resources` | upstream Compose Resources runtime (umbrella repo); platform layer is project code (data.kres reader, XML parser, SDL locale/theme) | no linux/mingw klibs upstream |
| `navigation3/navigation3-ui` | `NavDisplay` + scenes, vendored verbatim | no K/N desktop klibs upstream |
| `koin/{koin-core-viewmodel,koin-compose,koin-compose-viewmodel,koin-compose-navigation3}` | Koin's compose layers | `koin-core` itself is a plain Maven dep |
| `coil/{coil-core,coil,coil-compose-core,coil-compose,coil-svg,coil-network-core,coil-network-ktor3}` | Coil 3 | two skiko branches |
| `pulse/{pulse,pulse-viewmodel,pulse-compose,pulse-test}` | Pulse MVI (`bitsycore/pulse-mvi`) | published as `com.bitsycore.compose.desktop.native.pulse:*` |
| `utils/material-symbols` | Material Symbols icons (Outlined / Rounded / Sharp), common API with native + JVM actuals | in-repo only, **not published** |
| `demo`, `apidemo` | sample apps, each also with a `jvm()` target on stock Compose Desktop (the parity reference) | `demo` holds the probes |
| `buildSrc` | `registerComposeFontBundling { }` - Material Symbols bundling + `hb-subset` subsetting for the apps | |
| `gradle-plugin/compose-desktop-native-bridge` | consumer-side plugin (substitution, data.kres packaging, `compose.desktop.native { }` DSL, Windows DLL provisioning) | an **included build**, not a subproject |

Publish groups are per area: `com.bitsycore.compose.ui:ui`,
`com.bitsycore.compose.foundation:foundation`, `com.bitsycore.koin:*`,
`com.bitsycore.coil3:*`, ...; `:desktop-native-window` is `com.bitsycore.compose`,
and `com.bitsycore.compose.sdl` is the fallback group (`sdl-core`). See `groupFor()`
/ `kAreaGroups` in the root `build.gradle.kts`.

**Invariant: the leaf directory IS the published artifactId.** KMP names target
publications `<project.name>-<target>`, and the Windows job's root metadata
emits `available-at` entries for targets it can't build. A leaf that differs from
the artifactId ships a root module pointing at a nonexistent `<leaf>-macosarm64`,
and no `artifactId = ...` override reaches it. That's why two directories differ
from upstream: `desktop-native-window` (upstream: `window`) and
`components/resources/components-resources` (upstream: `library`).
`scripts/compose-coverage.py`'s `kTargets` maps the latter.

## Dependency graph

Leaf names for short (`:ui` = `:compose:ui:ui`). `api` unless marked *(impl)*.

- `:ui-util → collection`; `:ui-geometry → :ui-util`; `:ui-unit → :ui-geometry, :ui-util`
- `:ui-backhandler → :ui-util, navigationevent`
- `:ui-graphics → :ui-geometry, :ui-unit, :ui-util, skiko`
- `:ui-text → :ui-graphics, :ui-unit, :ui-util` (no skiko)
- `:ui-skiko → :ui-graphics, :ui-text, skiko; :ui-util` *(impl)*
- `:ui → :ui-skiko, :ui-graphics, :ui-text, :sdl-core, :ui-util, :ui-geometry, :ui-unit, :ui-backhandler`
- `:animation-core → :ui`; `:foundation-layout → :ui`
- `:animation → :animation-core, :foundation-layout`; `:animation-graphics → :animation, :ui`
- `:foundation → :animation, :foundation-layout, :animation-core, :ui`
- `:material-ripple → :foundation, :animation-core`
- `:material3-ripple → :foundation, collection; :animation` *(impl)*
- `:material3 → :ui, :foundation, :animation-core, :material-ripple; :material3-ripple, collection, graphics-shapes, kotlinx-datetime` *(impl)*
- `:desktop-native-window → :ui, :foundation, :animation-core`
- adaptive (beside material3, not on it): `:adaptive → :ui, window-core; :foundation` *(impl)*;
  `:adaptive-layout → :adaptive, :ui, :animation-core` + *(impl)* `:animation, :foundation, :foundation-layout, :ui-geometry, collection, window-core`;
  `:adaptive-navigation → :adaptive-layout` + *(impl)* `:foundation, :ui-util`;
  `:adaptive-navigation3 → :adaptive-navigation, :navigation3-ui` + *(impl)* `collection, navigationevent-compose`

When in doubt, the module's `build.gradle.kts` is the source of truth.

## Vendoring philosophy - read this before writing any `androidx.compose.*` code

**Prefer vendoring verbatim from upstream over writing code.**

Each vendoring module has a `compose-fork.txt` manifest; `scripts/compose-fork/sync.sh`
copies what it selects, byte for byte, from the pinned upstream checkout into the
module's **gitignored** `src/vendor/<area>/kotlin/`. Pins live in
`scripts/compose-fork/compose.properties` (`COMPOSE_CORE_REF`, `COMPOSE_REF`,
`KOIN_REF`, `COIL_REF`, `PULSE_REF`). Manifest syntax (`SET_REPO`, `SET_FOLDER`,
`src -> dest`, `!` exclusions, the generated tail) is in
[scripts/compose-fork/README.md](scripts/compose-fork/README.md).

Two kinds of code per module:

1. **Vendored** (`src/vendor/...`, about 2000 files in all) - never hand-edit; a
   sync overwrites it. Change the manifest or the pin instead.
2. **Project code** (`src/commonMain`, `nativeMain`, `nonAndroidMain`,
   `skikoRendererMain`, ...) - actuals, SDL glue, port extensions.

### The rules for adding upstream surface

1. **No authored `androidx.compose.*` code in `commonMain`.** Anything in that
   package there must be vendored. Project code in `commonMain` uses
   `com.compose.sdl.*`. One exception: an `internal` compat **shim** whose only job
   is to let an upstream file vendor byte for byte (e.g. `WindowPositionCompat.kt`,
   a `javaClass` stand-in). Same package and source set as the file it serves, no
   public API, and a comment naming that file.

2. **Vendor the actuals too.** Upstream's `skikoMain`, `nonAndroidMain`,
   `nativeMain` actuals go into the manifest if they compile against our source
   sets.

3. **Small edit needed → manual vendor.** Copy the file out of `src/vendor/` into
   the matching project source set, edit it, add a `!` exclusion for it in the
   manifest, and add a header saying what changed plus the provenance line:

   ```
   // VENDOR-BASE: <upstream-repo-relative-path> @ <pinned-tag>
   // VENDOR-BASE(COMPOSE_REF): <path> @ <tag>     ← umbrella-repo files
   ```

   A fresh **reimplementation** (same package and signatures, different body)
   gets `// VENDOR-REIMPL: <path> @ <tag>` instead: not drift-tracked, only a
   signature change upstream matters. From then on the file is ours: the next sync
   won't touch it, and upstream changes must be reconciled by hand
   (`check-vendor-drift.py` reports which ones changed; `audit-exclusions.py` fails
   on a `!` counterpart with neither marker). Do this when the edit is small and
   the file is unlikely to churn.

4. **Skiko-typed code goes in the module's skiko source sets**: `skikoRendererMain`
   in `:ui` (the render backend) and `:ui-graphics`; `skikoNonAndroidMain` /
   `skikoNativeMain` in `:ui-skiko` (upstream's `nonAndroidMain` lands in
   `src/vendor/nonAndroid/`). Every skiko source set exists twice over the same
   directories - official skiko for macOS/Linux, the fork for mingwX64.

   **Never vendor upstream's `commonStubsMain`** (new in 1.13): AndroidX throwing
   stubs for builds without the JetBrains platform layer. The port has that layer.

5. **Multi-OS project code goes through SDL3**, not per-target code: paths
   (`SDL_GetBasePath`, `SDL_GetPrefPath`), clipboard, cursors, fullscreen, HiDPI,
   file dialogs (`SDL_ShowOpenFileDialog` / `SDL_ShowSaveFileDialog`), message
   boxes. Hand-roll per OS only what SDL3 lacks.

If upstream's piece is tied to a platform layer that doesn't exist here (AWT,
UIView, JVM `Toolkit`), reimplement it in project code with the same package and
signature so call sites don't change.

## Source sets

`:ui`:

```
commonMain
└── nativeMain                          project native code + vendored .native.kt
      ├── skikoRendererMain             the Skia render backend (official skiko)
      │     ├── skikoRendererMacosMain  ← macosArm64Main (Metal bridge)
      │     └── skikoRendererLinuxMain  ← linuxX64Main, linuxArm64Main
      └── skikoRendererMingwSharedMain  SAME dirs as skikoRendererMain, compiled
            │                           against the fork (adds src/skikoRendererMain
            │                           + src/vendor/skikoRenderer as srcDirs)
            └── skikoRendererMingwMain  ← mingwX64Main (PlatformGpu.mingw.kt only)
```

The GL bridge (`SkiaGLBridge.kt`) is shared; `PlatformGpu` picks Metal on macOS
and OpenGL elsewhere, with a CPU-raster fallback if the GPU context fails.
`createRenderBackend(...)` and `rendererPreferredGpuMode()` are `expect`s in
`:ui`'s nativeMain with actuals in `skikoRendererMain`.

`:ui-skiko`: `skikoNonAndroidMain` → `skikoNativeMain` (macOS / Linux) and
`skikoMingwNonAndroidMain` → `skikoMingwNativeMain` (mingwX64), again the same
directories twice. Coil and components-resources follow the same two-branch
pattern.

The `sdl3` cinterop lives in `:sdl-core`
(`sdl/sdl-core/src/nativeInterop/cinterop/sdl3.def`). Its `.def` bakes in
`staticLibraries = libSDL3.a` and the per-OS `linkerOpts`, which travel through
the klib chain, so apps link SDL just by depending on `:ui`.

## Density flow (layout in physical pixels)

- The SDL window uses `SDL_WINDOW_HIGH_PIXEL_DENSITY`; `LocalDensity` is the
  device pixel ratio (`pixelWidth / windowWidth`, 2.0 on Retina).
- `rootNode.measure(...)` gets **physical-pixel** constraints, and
  `renderBackend.beginFrame(1f)` applies no renderer scale.
- SDL pointer coordinates (logical points) are multiplied by the DPR before
  dispatch, so events and layout share the physical-pixel space.

So `Modifier.width(20.dp)` is 40 px at density 2, and `onSizeChanged` reports
physical pixels. Feed pixel values through the lambda forms
(`Modifier.offset { IntOffset(x, y) }`) or convert with
`with(LocalDensity.current) { px.toDp() }`; `px.dp` double-scales on Retina.

## Runtime bundling - data.kres

Every app ships next to its executable a `data.kres` (a zip, STORED by default;
`-PcompressResources` DEFLATEs it), found via `SDL_GetBasePath()`. It holds:

- the app's Compose Resources (`composeResources/...`),
- the port's default fonts `font/NotoSans.ttf`, `font/NotoSans-Italic.ttf`,
  `font/NotoSansMono.ttf`, bundled by the bridge plugin (on by default; toggles in
  the plugin README). At startup `registerGenericFonts()` (`:ui`) hands them to
  `BundledFonts` (`:ui-skiko`), and the port edit in `PlatformFont.nonAndroid.kt`
  puts them ahead of upstream's system aliases for SansSerif / Monospace (so
  `FontFamily.Default` too). A variable face is registered once per weight
  100..900. Without them, upstream's system fonts apply (Segoe UI / Consolas,
  .AppleSystemUIFont / Menlo, Noto Sans / DejaVu).
- Material Symbols fonts for the styles an app uses, optionally subsetted
  (`buildSrc` helper; see TOOLING.md "Gradle properties").

The `font/` root is reserved for these; app fonts go through `Res.font.*`.
`ResourceIO.kt` (`:ui` nativeMain) opens the archive once, parses its central
directory, and serves entries through okio positioned reads, inflating DEFLATED
ones with zlib.

## Key files by area

### Window shell and main loop - `compose/desktop/native/desktop-native-window/src/nativeMain/kotlin/com/compose/sdl/`
- `ComposeWindow.kt` - public surface (`ApplicationScope`, `Window()`,
  `nativeComposeApp`, `nativeComposeWindow`) and the main loop.
- `WindowInstance.kt` - one SDL window: render backend, root host, its own
  recomposer and composition, events, frame pump, teardown, composition-local
  seeding.
- `WindowArchitectureOwner.kt` - per-window `Lifecycle` / `ViewModelStore` /
  `SavedStateRegistry` owner; `setLifecycleState()` follows SDL focus and
  visibility.
- `AppRuntime.kt` (live-window registry), `WindowAttributes.kt`, `Tray.kt`,
  `FrameTiming.kt` (virtual frame clocks, probe quiescence), `FrameProfiler.kt`.

### Renderer - `compose/ui/ui/src/`
- `nativeMain/.../com/compose/sdl/RenderBackend.kt` - the interface;
  `GpuMode.kt` - `Auto` / `Metal` / `OpenGL` / `CpuRaster`.
- `skikoRendererMain/.../renderer/skia/SkiaRenderBackend.kt` - the backend, shared
  by every target; `SkiaGLBridge.kt`, `SkiaMetalBridge` (macOS set).
- `nativeMain/.../com/compose/sdl/node/ComposeRootHost.kt` - root LayoutNode host,
  hit test, event dispatch, snapshot-observation sweep (omitting
  `clearInvalidObservations()` once leaked the whole graph).
- `nativeMain/.../com/compose/sdl/node/impl/ComposeOwner.kt` - the `Owner`;
  `createLayer` returns upstream's `GraphicsLayerOwnerLayer`
  (manual vendor: `nativeMain/.../androidx/compose/ui/node/GraphicsLayerOwnerLayer.kt`).
- `:ui-skiko` manual vendors: `SkiaBackedCanvas.nonAndroid.kt`,
  `PlatformFont.nonAndroid.kt`.

### Text
- `compose/ui/ui-skiko/src/vendor/nonAndroid/.../ui/text/` - upstream's engine
  verbatim (`SkikoParagraph`, `SkikoParagraphIntrinsics`, `SkiaFontLoader`, ...).
- `compose/ui/ui-skiko/src/nonAndroidMain/.../ui/text/platform/PlatformFont.nonAndroid.kt` -
  manual vendor of `FontCache` + `Font(identity, data, ...)` (bundled fonts first).
- `compose/ui/ui-skiko/src/.../com/compose/sdl/text/` - `BundledFonts.kt`
  (commonMain) + `BundledFonts.skia.kt`; `FontFromBytes.kt` (nativeMain expect) +
  `FontFromBytes.skia.kt` (nonAndroidMain actual).
- `compose/ui/ui/src/nativeMain/.../com/compose/sdl/text/GenericFonts.kt` -
  `registerGenericFonts()`.

### Icons and resources
- `compose/foundation/foundation/src/nativeMain/.../icons/IconFontIcon.kt` -
  codepoint icon composable over an icon `FontFamily`.
- `utils/material-symbols/src/commonMain/.../MaterialSymbolsIcon.kt` - the style
  objects; actuals `.native.kt` (via `fontFromBytes`) and `.jvm.kt` (Skiko direct).
- `compose/ui/ui-graphics/src/commonMain/kotlin/com/compose/sdl/res/` - `Res.kt`
  (`drawable` / `files` namespaces, `readBytes`) and `ResourceLoading.kt`
  (`ImageLoader`, `painterResource`).
- `compose/ui/ui/src/nativeMain/kotlin/com/compose/sdl/ResourceIO.kt` - data.kres reader.

### Apps
- `demo/src/nativeMain/kotlin/MainNative.kt` - entry point, CLI flags and the
  `--xxxtest` probe dispatch (probes in `probes/`, flags in `utils/CliArgs.kt`).
- `apidemo/src/nativeMain/kotlin/Main.kt` - entry; the UI is in commonMain, and
  SDL-backed features go through the expect/actual seams in
  `apidemo/src/{commonMain,nativeMain,jvmMain}/kotlin/compat/`.

## Tooling, briefly

Everything is in [TOOLING.md](TOOLING.md). Rules of thumb:

- Renderer or layout change → `scripts/verify-mac.sh` before committing.
- Whole-app visual regression → `scripts/parity/parity.py` (gated on macOS).
- One interaction bug → write or run a demo probe (`demo.kexe --<name>test`).
- Slow frame → `CDN_PROFILE=1` first, optimize second.

## Conventions

Kotlin standard formatting. Project code uses these prefixes:

- `m` for private / protected members (`mWidth`) - not `f`, which was retired.
- `v` for local variables (`vWindow`).
- `in` for function parameters (`inTitle`) - except `@Composable` parameters,
  whose names are call-site API (`title =`, `onCloseRequest =`).
- `k` for private file-level constants (`kMaxFrames`).
- Public API is plain `camelCase`; nothing prefixed should reach the klib dump.

Vendored code keeps upstream's naming untouched.

Section headers, when useful:

```kotlin
// ==================
// MARK: Name
// ==================

// ============
//  Smaller scope
```

Comment only where the name isn't self-explanatory. Prefer KDoc (`/** */`) for
docs that should show up in tooling.

## Common pitfalls

- **State changes don't repaint** - the main loop must call
  `Snapshot.sendApplyNotifications()` every frame; without it `mutableStateOf`
  writes never reach the recomposer.
- **Physical-pixel values double-scale on Retina** - see Density flow.
- **`Modifier.alpha` clips to bounds** - it is `graphicsLayer(alpha = x, clip = true)`
  upstream. For a translating drag ghost, put `alpha` and `translationX` on the
  same `graphicsLayer(...)` so `clip` stays false.
- **Overlay pointer handlers must not consume moves** - Dialog / popup content in
  this port shares one root with the main UI. A modal layer that consumes pointer
  *moves* cancels clicks in progress (foundation's tap detector drops a gesture on
  any consumed change before the release), so every button "does nothing" on a
  trackpad. Consume presses, releases and scroll only (`Dialog.native.kt`;
  `demo --menudialogtest`).
- **Skiko-side API is invisible from a shared `nativeMain`** - `:ui-skiko`, Coil and
  components-resources compile their skiko sets twice (official / fork), so no
  source set spanning all four targets sees them. `nativeMain` code calling
  `Font(identity, data)`, `registerSkikoComposeImplementation()`,
  `SkiaGraphicsContext`, ... compiles per target but fails
  `compileNativeMainKotlinMetadata` (red in the IDE). Put it on the module's two
  skiko branches, or go through an expect/actual seam (`fontFromBytes`,
  `ensureSkikoImplementation`, `ensureImageDecoder`, `createGraphicsContext`).
  Skia-free state (`BundledFonts`) belongs in `commonMain`.
- **Substituted Maven modules hide their transitives from common metadata** - when
  a bridge rule swaps an official coordinate for a project module, KGP drops that
  Maven module's transitives from the commonMain metadata classpath (symptom:
  `Unresolved reference 'Color'` in `compileCommonMainKotlinMetadata`, while
  per-target compiles pass). Declare every artifact common code touches directly
  (ui-graphics, ui-text, ui-unit, ...), each with its own bridge rule.
- **Only Windows compiles the full common metadata** - the Windows publish job owns
  the root KotlinMultiplatform publications (the only host declaring every target).
  Run `gradlew :<module>:compileCommonMainKotlinMetadata` on Windows before tagging.
- **Never hand-edit `src/vendor/`** - `check-vendor-clean.py` and every sync
  overwrite it. Make a manual vendor (rule 3).

## Known compatible - official Maven KMP artifacts used as-is

Before vendoring or reimplementing anything androidx, check Maven: much of the
architecture stack publishes Kotlin/Native desktop klibs and runs unmodified.
**Check both coordinate sets** - `androidx.*` (google) and `org.jetbrains.androidx.*`
(JetBrains mirrors) are different artifacts with the same classes; sometimes only
one has the K/N variant, and putting both on the path duplicates every class. This
port standardises on the **google** coordinates; vendored upstream code that
references the JetBrains mirrors is repointed in the module's build file.

Versions are in `gradle/libs.versions.toml`. Used as-is:

- `org.jetbrains.compose.runtime:runtime` / `runtime-saveable`,
  `androidx.compose.runtime:runtime-retain`.
- `androidx.lifecycle:*` (runtime-compose, viewmodel, viewmodel-compose,
  viewmodel-savedstate, viewmodel-navigation3), `androidx.savedstate:*`.
- `androidx.navigation3:navigation3-runtime` (only navigation3-ui is vendored),
  `androidx.navigationevent:navigationevent-compose`.
- `androidx.collection:collection`, `androidx.window:window-core` (the
  material3-adaptive dependency), `io.insert-koin:koin-core`.
- Infra: kotlinx-coroutines, atomicfu, okio, kotlinx-serialization.

Not available for desktop native, so vendored: components-resources,
navigation3-ui, Koin's viewmodel / compose modules, the Coil 3 stack, Pulse, and
material3-adaptive. Koin's `koin-compose-viewmodel-navigation` is not provided: it
needs Navigation 2's `navigation-compose`, which has no linux / mingw klibs under
either coordinate set.

Caveats that make the architecture stack work (already wired - don't "fix"):

- Google's `LocalViewModelStoreOwner` / `LocalSavedStateRegistryOwner` /
  `LocalLifecycleOwner` are plain composition locals (no JetBrains host-default
  mechanism). `WindowArchitectureOwner` provides all three per window, mirrors
  upstream desktop's `DefaultArchitectureComponentsOwner`, and calls
  `enableSavedStateHandles()` at construction. Lifecycle follows the window:
  focused → RESUMED, unfocused → STARTED, minimised → CREATED.
- The window's first composition runs at CREATED and resumes after, because
  `enableSavedStateHandles()` callers in composition need lifecycle ≤ CREATED.
  `rememberViewModelStoreOwner()` with its default `savedStateRegistryOwner` throws
  at a RESUMED call site (same on Android): scope shared ViewModels to the window
  owner instead.
- nav3 entry decorators: saveable before viewmodel -
  `listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator())`.
- `Dispatchers.Main.immediate` must run inline on the main thread
  (`Sdl3MainDispatcher`); lifecycle's main-thread checks round-trip through it, and
  a queue-only Main deadlocks composition.
- `NavDisplay` on native is upstream's macOS actual, vendored verbatim: **no
  enter / exit / pop transitions** (all `None`). Tracked in PLAN.md.
- Regression probes: `demo --nav3test`, `--backtest`, `--multiwintest`.

## License

MIT - see [LICENSE.md](LICENSE.md).
