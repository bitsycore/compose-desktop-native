# Update plan: Compose Multiplatform 1.13.0 and build cleanup

Handoff notes, last updated 2026-12-01. Current release: **v1.12.2-6**
(published on all three platforms). The 1.13.0 work is on branch
**`chore/compose-1.13.0`**. When it lands, 1.13.0 goes straight to `main` and
this file is deleted; a `1.12.x` branch is cut only if a hotfix is ever needed.

## Status at handoff

| Item | State |
|---|---|
| Compose Multiplatform 1.13.0 | **Started** on `chore/compose-1.13.0`: refs + catalog bumped (WIP commit, does not build). Blocked on the `ui-skiko` restructure - see "The ui-skiko split" below. |
| skiko fork for 1.13 (`0.156.1-mingw.1`) | **Done**: published to maven.bitsycore.com and tagged `v0.156.1-mingw.1`. |
| compose-fork tooling | Fixed on the branch (`ab194034`): every script now skips `.claude/` (session worktrees were being synced). Worth landing on `main` on its own. |
| Build cleanup | Reviewed only; nothing changed. |

### skiko fork (`bitsycore/skiko`)

- Branch **`route1a-mingw-x64-0.156.1`** = upstream `v0.156.1` + 6 commits:
  1. the 4 original Route 1a commits, cherry-picked from `v0.150.2-mingw.1`
     (only conflict: imports in `NativeTasksConfiguration.kt`, which upstream
     moved to `org/jetbrains/skiko/build/configuration/`);
  2. `52d9e0ac` - links `winmm.lib` into the DLL (Skia m151+ partition_alloc
     needs `timeGetTime`; upstream added it to its own JVM link) and keys the
     Skia cache on `skiko/gradle.properties` instead of a hardcoded `m150`;
  3. `a2806950` - pins the publish runner to `windows-2022`.
- Run 1 ([46688526914](https://github.com/bitsycore/skiko/actions/runs/46688526914))
  failed: `windows-latest` became `windows-2025-vs2026`, whose MSVC 14.52 STL
  rejects the runner's clang-cl (`STL1000: expected Clang 22 or newer`).
  Fixed by commit 3.
- Run 2 ([46689970466](https://github.com/bitsycore/skiko/actions/runs/46689970466))
  **succeeded** - the rebased code compiles and links on Windows, and
  `com.bitsycore.skiko:skiko:0.156.1-mingw.1` is published.
- The local clone used is on the old Mac only (`~/Sources/Perso/skiko`). On a
  new machine: `git clone https://github.com/bitsycore/skiko.git`, then
  `git remote add upstream https://github.com/JetBrains/skiko.git`.

The DLL is only proven to build and link; it is first exercised at runtime by
the Windows demo build against it (Part 1, step 8).

## Part 1 - Compose Multiplatform 1.13.0 bump (this repo)

### Versions CMP 1.13.0 pins

From the CMP 1.13.0 changelog ("Libraries" table) and the published
`ui-1.13.0` / `ui-graphics-1.13.0` module files.

| Catalog key / file | Now | Target | Note |
|---|---|---|---|
| `COMPOSE_CORE_REF`, `COMPOSE_REF` (`scripts/compose-fork/compose.properties`) | v1.12.2 | **v1.13.0** | then `scripts/compose-fork/sync.sh` |
| `compose`, `composeRuntime` | 1.12.2 | **1.13.0** | also the JVM parity forcing |
| `composeMaterial3` | 1.12.0-alpha03 | **1.13.0** | first stable material3 (Jetpack Material3 1.5.0) |
| `composeMaterial3Adaptive` | 1.3.0 | **1.4.0-alpha01** | **decision**: CMP pairs an alpha; staying on 1.3.0 breaks the "pin to what CMP ships" policy, moving ships an alpha |
| `composeRuntimeRetain` | 1.12.1 | **1.13.0** | |
| `skiko` | 0.150.2 | **0.156.1** | |
| `skikoMingw` | 0.150.2-mingw.1 | **0.156.1-mingw.1** | needs the fork release above |
| `androidxCollection` | 1.5.0 | **1.6.0** | |
| `navigation3Runtime` | 1.1.7 | **1.2.0** (latest patch 1.2.2) | CMP maps JB navigation3 1.2.0 to Jetpack 1.2.0 |
| demo `navigation3-ui:1.1.2` (`demo/build.gradle.kts:82`) | 1.1.2 | 1.2.0 | JVM parity leg |
| lifecycle / savedstate / navigationevent / window-core | 2.11.0 / 1.5.0 / 1.1.2 / 1.5.1 | unchanged | |
| Gradle wrapper | 9.9.2 | **9.9.3** | patch |

Everything not integrated by CMP is already on its latest stable: Kotlin
2.4.21 (2.5.0 still RC; CMP 1.13 needs Kotlin/Native >= 2.4.0), SDL 3.4.20,
Koin 4.2.2, Coil 3.6.3, Pulse 0.4.1, Ktor 3.6.2, all kotlinx libraries.

### The ui-skiko split (the main work)

Upstream commit `d1209ee2415` "Prepare ui-graphics/ui-text for future
upstreaming: extract skiko implementation into separate module" (#3126)
restructured exactly the modules where this port's own Skia code lives:

| Upstream module | v1.12.2 | v1.13.0 |
|---|---|---|
| `ui-text` | `skikoMain` 28 files | `nonAndroidMain` 23, new `commonStubsMain` 16 |
| `ui-graphics` | `skikoMain` 19 files | `skikoMain` 6, `nonAndroidMain` 20, new `commonStubsMain` 18 |
| `ui-skiko` | - | **new**: `nonAndroidMain` 32, `nativeMain` 4, `nonJvmMain` 1, `nonAndroidExcludingWebMain` 1 (+ desktop/web) |

- `ui-skiko` is a **published artifact** (`org.jetbrains.compose.ui:ui-skiko:1.13.0`).
  Dependencies: `ui-skiko` -> api `ui-graphics`, `ui-text`; `ui` -> `ui-skiko`.
  `ui-graphics` / `ui-text` no longer depend on skiko: their `commonStubsMain`
  holds stubs, and `ui-skiko` supplies the Skia implementations
  (an implementation registry - see upstream `ImplementationRegistryTest`).
- Sync currently fails at the first casualty:
  `ui-text/src/skikoMain/.../Paragraph.skiko.kt` no longer exists (pinned in
  `compose/ui/ui-text/compose-fork.txt:111`). `sync.py` aborts on the first
  missing file, so expect more in `ui-graphics` / `ui-text` after that one.

**Proposed approach (needs your call):**

1. Add a **`:compose:ui:ui-skiko`** module (directory `compose/ui/ui-skiko`,
   so the artifactId is `ui-skiko`), with its own `compose-fork.txt` pulling
   upstream `ui-skiko`'s `nonAndroidMain` / `nativeMain` / `nonJvmMain` /
   `nonAndroidExcludingWebMain`. Wire it like the others: settings include,
   `kPublishedLibs` + group `com.bitsycore.compose.ui`, the bridge plugin's
   substitution table, the root build's bridge if an in-repo commonMain
   declares it, `publish.yml` `MODULES`, an API dump.
2. Re-point the `ui-graphics` / `ui-text` manifests at the new upstream source
   sets (`nonAndroidMain`, `commonStubsMain` where the port needs the stubs),
   dropping the old `skikoMain` pins.
3. Move this port's own Skia code where upstream moved it: the
   `skikoRendererMain` / `skikoRendererMingwMain` trees of `ui-graphics`
   (`SkiaBackedCanvas.skiko.kt`, `SkiaImageAsset.skiko.kt`, `SkiaImageCache`,
   …) and `ui-text` (`SkiaParagraphEngine.kt`, `SkiaFonts`, …) into
   `ui-skiko`, keeping the two parallel skiko branches (official for
   macOS/Linux, the bitsycore fork for mingwX64). Check each manual vendor's
   `VENDOR-BASE` against its new upstream location.
4. `:compose:ui:ui` depends on `:compose:ui:ui-skiko` (api), mirroring upstream.
5. Alternative if (1)-(4) is too much at once: keep the Skia code where it is
   and vendor `ui-skiko`'s files into `ui-graphics` / `ui-text` - smaller now,
   but it breaks "one module per upstream artifact" and bridge consumers that
   declare `ui-skiko` would get nothing. Not recommended.

### Manual vendors to reconcile (drift check, 2026-12-01)

`check-vendor-drift.py` flagged 20 manual vendors at base v1.12.1 vs pin
v1.13.0. Upstream **changed** these - reconcile by hand:
`compose/ui/ui/src/commonMain/.../platform/Synchronization.kt`,
`compose/ui/ui-text/src/commonMain/.../text/platform/Synchronization.kt`,
`compose/ui/ui/src/nativeMain/.../node/GraphicsLayerOwnerLayer.kt`, plus the
ones the run reported as "clone diff unavailable" (re-run the script after the
sync succeeds; several are in `ui-graphics` / `ui-text` and may simply have
moved to `ui-skiko`). Upstream **unchanged** - only re-stamp the
`VENDOR-BASE` ref: `DomXmlParser.kt`, foundation `Scrollbar.skiko.kt` and
`v2/Scrollbar.skiko.kt`.

### Upstream changes to watch during the re-sync

- **Skottie** left core skiko (now `org.jetbrains.skiko:skiko-skottie`). Nothing
  in this repo uses Skottie, and the vendored code has no reference to it.
- Upstream renamed `AlignedToScreen` -> `AlignedToScreenAvailableBounds` and
  `CenteredOnScreen` -> `CenteredInScreenBounds` (desktop window API). Check
  whether the vendored `WindowPosition.desktop.kt` / `WindowState.desktop.kt`
  changed, and keep `WindowPositionCompat.kt` and
  `WindowInstance.applyPositionToSdl` consistent with them.
- `ComposeUiFlags.useLegacyRenderNodeLayers` was removed.
- Experimental `DragAndDropTransferAction` changed binary-incompatibly.
- New upstream files appear in each manifest's `# >>> DIAGNOSTIC GAPS` block
  after sync - review them.

### Steps

1. ~~Branch `chore/compose-1.13.0`~~ (done).
2. ~~Edit `compose.properties` (both refs) and the catalog rows above~~ (done,
   commit `2e4b822a`; Gradle 9.9.3 not done yet).
3. Do "The ui-skiko split" above, then `scripts/compose-fork/sync.sh`, then
   `python3 scripts/compose-fork/check-vendor-drift.py` - reconcile every
   `VENDOR-BASE` file whose upstream base changed between v1.12.2 and v1.13.0,
   re-stamp the rest. `python3 scripts/compose-fork/audit-exclusions.py`.
4. Build and fix on macOS: `./gradlew :demo:linkDebugExecutableMacosArm64 :apidemo:linkDebugExecutableMacosArm64`
   (run `python3 scripts/build-sdl/build-all.py` first on a new machine).
5. `./gradlew compileCommonMainKotlinMetadata` (all modules) - the Windows
   publish job compiles common metadata and is the usual surprise.
6. `./gradlew apiDump`, review the API diffs, then restore `mingwX64` in each
   dump's `// Targets:` header if dumping from macOS.
7. Probes (macOS): `demo.kexe --windowstatetest --winattrtest --adaptivetest
   --hiddentest --traytest --multiwintest --nav3test --backtest` (one flag per
   run), plus the parity harness `scripts/parity/parity.py` (renderer/layout
   changes are likely with a 6-minor skiko jump).
8. Windows: build `gradlew.bat :demo:linkDebugExecutableMingwX64` against the
   new fork once published.
9. Docs: README "Versions" table and badge, CLAUDE.md "Known Compatible" and
   skiko fork version, TOOLING.md version map.
10. Release as **v1.13.0-1**. Release notes should mention the material3
    stable, the adaptive decision, and the skiko jump.

## Part 2 - Build cleanup for the next major

From a read-only review of the build (2026-12-01). Do after Part 1 - both
touch the same build files.

### Worth doing

1. **Publish retry cleanup misses 19 artifacts (bug).**
   `.github/workflows/publish.yml:155` `MODULES` and `group_of` (lines
   165-178) have no adaptive (4), Koin (4), Coil (7) or Pulse (4) modules, so
   a half-uploaded version of those can never be cleaned and stays poisoned
   (409). Generate the list from Gradle (a task printing group:artifact for
   `kPublishedLibs`) instead of hand-copying it. *(S)*
2. **CI on push / PR, and visible partial releases.** `publish.yml` is the
   only workflow and runs on tags; with `fail-fast: false` one failing host
   still publishes the others (v1.12.2-2 shipped Windows only). Add a PR
   workflow (Windows `compileCommonMainKotlinMetadata`, `apiCheck`, one
   link per host) and a final job that `needs:` all hosts and fails loudly.
   *(M)*
3. **Convention plugin in `buildSrc`.** The 4-target block, the
   `rootProject.extra["vHostSupportsMingw"]` lookup (41 files, also blocks
   Isolated Projects), `-Xexpect-actual-classes` (39 files) and the fork
   coordinate `com.bitsycore.skiko:skiko:${…}` (6 places, e.g.
   `compose/ui/ui/build.gradle.kts:109`, `coil/coil-core`) into one
   `cdn.native-library` plugin with a `skikoFork()` helper. *(M)*
4. **Versions bypassing the catalog.** lifecycle `2.11.0` hardcoded at
   `compose/ui/ui/build.gradle.kts:57-58`; `atomicfu:0.23.1` (old, not in the
   catalog) at `ui:63`; demo `navigation3-ui:1.1.2` at
   `demo/build.gradle.kts:82`; runtime / runtime-retain string coordinates at
   `ui:51-53`, `demo:53`, `apidemo:57`. *(S)*
5. **CI actions on deprecated Node 20.** `publish.yml:71,74,80,116,300`: move
   to `checkout@v5`, `setup-java@v5`, `cache@v5`, `setup-gradle@v5`, check
   `action-gh-release`. Install JDK 25 directly (line 77 installs 21 while
   `gradle/gradle-daemon-jvm.properties` wants 25, so every run downloads a
   second JDK). Same for the skiko fork's `publish-mingw.yml`. *(S)*
6. **Stale docs.** `CLAUDE.md:42,545` and `TOOLING.md:174,199` say skiko fork
   `0.150.1-mingw.2`; `CLAUDE.md:793,795` runtime 1.11.1; `CLAUDE.md:803`
   navigation3-runtime 1.1.4; `compose/foundation/foundation/build.gradle.kts:3-29`
   header describes a merged animation/foundation-layout module that is split
   again. Fold into Part 1 step 9. *(S)*

### Nice to have

- `build.gradle.kts:125` `consumeVersion` defaults to `"0.1.0"`; default it
  from the catalog (`<compose>-<n>` scheme).
- `org.jetbrains.compose` plugin applied to 6 library modules that use none of
  its DSL (ui, ui-graphics, ui-text, animation-core, foundation,
  desktop-native-window). Remove and verify with a build.
- Unused `import …KotlinNativeTarget` in `ui`, `foundation`, `animation-core`
  build files.
- `gradle.properties:18` `org.jetbrains.compose.experimental.macos.enabled` -
  probably obsolete; remove and confirm.
- `settings.gradle.kts`: `mavenLocal()` first and unfiltered (restrict to
  `com.bitsycore.skiko` or drop); scope the unused `cmp/dev` repo with
  `content {}`; repo slug spelled `bitsycore/compose-desktop-native` in
  settings but `bitsycore/ComposeDesktopNative` in `build.gradle.kts:173` and
  the bridge `build.gradle.kts:56`.
- Mixed tab / space indentation across build files (32 / 14).

### Gradle 10 readiness

The three deprecations `--warning-mode all` reports all come from third-party
plugins (KGP 2.4's `KotlinNativeBundleArtifactsTypes`, Compose Hot Reload's
`HotReloadUsageType`, and a `Configuration.setVisible` caller). They go away
with KGP 2.5 and the next Compose Gradle plugin - nothing to change in this
repo.

### Leave alone (intentional)

- The bridge plugin's substitution table is deliberately larger than the root
  build's (documented in `ComposeDesktopNativeBridgePlugin.kt:24-33`).
- The injected `@file:Suppress(...)` on vendored files, `-Xexpect-actual-classes`,
  `kotlin.incremental.native=false`, `composeDesktopNative.substitution=false`,
  and the JVM-parity forced versions.

## Loose ends

- `pr-10-review.md` (repo root, untracked): the posted PR #10 review; delete.
- `.claude/worktrees/` holds about 1.3 GB of old session worktrees (ignored by
  git); safe to clean.
