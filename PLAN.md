# PLAN

Open work only. Finished work lives in git history (`git log`), not here; when an
item is done, delete it rather than ticking it. Reference code by path and symbol,
not line number - line numbers rot on the next upstream bump.

**Where things stand (v1.13.0-1):** Compose Multiplatform 1.13.0 on all four native
targets (macosArm64, linuxX64/linuxArm64, mingwX64), upstream's skiko text engine
(`:compose:ui:ui-skiko`), skiko 0.156.1 (Windows fork 0.156.1-mingw.1), SDL3 3.4.22.
The 29 in-app demo probes pass on macOS (2026-12-02).

**What 1.0 means:** open question. Releases are numbered `<compose version>-<n>`
(`v1.13.0-1`), so "1.0.0" no longer maps to a version number. Decide whether 1.0 is a
label for a release that clears the P1 list below, or drop the notion.

## 1. Verification still owed

- [ ] **P1** Run the demo probes on **Linux** (`demo.kexe --<name>test`, one flag per
      run; list in `demo/src/nativeMain/kotlin/MainNative.kt`). Done on macOS and
      Windows for 1.13.0, never on Linux.
- [ ] **P2** Parity baselines exist for `macosArm64` only (re-seeded 2026-12-02 on
      1.13, gate passes). Seed `linuxX64` / `mingwX64` keys in
      `scripts/parity/baselines.json` from a run on those hosts.
- [ ] **P2** `--windowstatetest` "un-minimize keeps Maximized" flaked 1 run in 5 on
      Windows (the OS reported the minimize late). Passes on macOS. Harden the probe's
      wait, or the window code if it reproduces.
- [ ] **P2** `adaptive-navigation3` has no runtime proof (no demo screen or probe uses
      it); `--adaptivetest` covers `adaptive-layout` only.
- [ ] **P2** `BlendMode.Multiply` rendered wrong on Metal (opaque cyan x yellow read
      back blue) before 1.13. Re-check with `--blendtest` on the new ui-skiko canvas.
- [ ] **P2** Profile the shipped Windows-GL binary under heavy interaction
      (`CDN_PROFILE=1`, `FrameProfiler.kt`). The only open perf unknown.

## 2. Native-actual gaps

- [ ] **P1** DatePicker / TimePicker localization -
      `material3/.../internal/PlatformDateFormat.native.kt` formats real CLDR patterns,
      but weekday / month names are English-only, first day of week is fixed Sunday,
      `is24HourFormat()` is always true, `parse()` is ISO-8601 only, and
      `CalendarLocale.native.kt` returns `"en"`. Needs a CLDR subset or a K/N i18n
      library (upstream's darwin actual uses `NSDateFormatter`, not portable).
- [ ] **P1** Grapheme-aware text breaks - `foundation/.../text/StringHelpers.native.kt`
      (`findPrecedingBreak` / `findFollowingBreak`) walks code points, so the caret and
      deletion can split emoji and combining marks. Upstream's skiko break logic is the
      candidate to vendor.
- [ ] **P2** `ui-text/.../platform/NativeStringDelegate.native.kt` - `toUpperCase` /
      `toLowerCase` ignore the locale (Turkish dotted i). Upstream's darwin actual is
      NSString-based, not vendorable.
- [ ] **P2** `NavDisplay` has no enter / exit / pop transitions on native: the
      vendored `NavDisplay.native.kt` is upstream's macOS actual, which uses `None`
      for all three. Needs a manual vendor with the common default transitions.
- [ ] **P2** Lazy-list prefetch is a no-op (`ui/.../platform/PrefetchLocals.native.kt`):
      no ahead-of-time composition, so items compose on scroll-in.
- [ ] **P2** `TextFieldSelectionState.native.kt` aliases `hasClip` to `hasText`, so an
      image-only clipboard doesn't enable Paste.
- [ ] **P2** `com/compose/sdl/node/impl/ComposeOwner.kt` stubs: `autofill` /
      `autofillManager` null, `hapticFeedBack` no-op, deprecated `clipboardManager`
      no-op (`LocalClipboard` works), `textToolbar` stub. No multi-monitor enumeration
      (`SDL_GetDisplays` unused). Most match upstream desktop - verify, then fill or
      move to "Accepted".
- [ ] **P2** apidemo session header: the leading icon next to "Untitled session" is a
      missing glyph (tofu on JVM, blank on native). Most likely icon subsetting
      (`enableIconSubsetting`) misses a non-literal `MaterialSymbols.<Name>` reference
      that `findMaterialSymbolsUsage` can't see. Unverified on 1.13.
- [ ] **P2** Shadows: `ui-graphics/.../NativeShadowCanvas.kt` draws shadows instead of
      upstream's RenderNode lighting (`SkiaGraphicsContext.setLightingInfo`). Works
      (draw ~0.08 ms); switching is vendoring cleanliness at hit-test / lighting
      regression risk. Needs verify-mac + parity if attempted.
- [ ] **P2** `ui-skiko/.../SkiaImageCache.kt` - evicted entries can stay referenced by
      live draw state, so eviction may free nothing; the periodic `GC.collect()` nudge
      is the backstop. Re-check now that text no longer goes through the port's
      typeface cache.

## 3. Build / CI cleanup

- [ ] **P1** CI on push / PR. `publish.yml` is the only workflow and runs on tags;
      add a PR workflow (Windows `compileCommonMainKotlinMetadata`, `apiCheck`, one
      link per host).
- [ ] **P1** Make partial releases fail visibly: with `fail-fast: false` one failing
      host still publishes the others. Add a final job that `needs:` every host. v1.13.0-1
      shipped without its Windows demo zips this way (ReFS link failure, fixed in
      `publish.yml` by building the Windows job on `C:`).
- [ ] **P2** Generate `publish.yml`'s `MODULES` list and `group_of` from Gradle (a task
      printing `group:artifact` for `kPublishedLibs`) instead of hand-copying them;
      a module missing there can't be cleaned after a half-upload (GitHub Packages 409).
- [ ] **P2** Convention plugin in `buildSrc`: the 4-target block, the
      `rootProject.extra["vHostSupportsMingw"]` lookup (44 build files; also blocks
      Isolated Projects), `-Xexpect-actual-classes` (41) and the fork coordinate
      `com.bitsycore.skiko:skiko:${...}` (7) into one `cdn.native-library` plugin with
      a `skikoFork()` helper.
- [ ] **P2** Versions that bypass the catalog: `lifecycle-viewmodel-compose:2.11.0` in
      `compose/ui/ui/build.gradle.kts`; `navigation3-ui:1.1.2` in
      `demo/build.gradle.kts` (stale against navigation3 1.2.0); runtime string
      coordinates in `compose/ui/ui/build.gradle.kts`.
- [ ] **P2** CI installs JDK 21 (`publish.yml`) while `gradle/gradle-daemon-jvm.properties`
      asks for 25, so every run downloads a second JDK. Install 25 directly.
- [ ] **P3** `build.gradle.kts` `consumeVersion` defaults to `"0.1.0"`; derive it from
      the catalog (`<compose>-<n>`).
- [ ] **P3** The `org.jetbrains.compose` plugin is applied to 6 library modules that use
      none of its DSL (ui, ui-graphics, ui-text, animation-core, foundation,
      desktop-native-window). Remove and rebuild.
- [ ] **P3** Unused `import ...KotlinNativeTarget` in the ui, foundation and
      animation-core build files.
- [ ] **P3** `gradle.properties` `org.jetbrains.compose.experimental.macos.enabled` is
      probably obsolete; remove and confirm.
- [ ] **P3** `settings.gradle.kts`: `mavenLocal()` is first and unfiltered (restrict to
      `com.bitsycore.skiko` or drop); scope the `cmp/dev` repo with `content {}`. The
      repo slug fallback is `bitsycore/ComposeDesktopNative` in `build.gradle.kts`
      (POM url / publishing) but the repo is `bitsycore/compose-desktop-native`.
- [ ] **P3** Mixed tab / space indentation across build files.
- [ ] **P3** Skiko fork (out of tree, `bitsycore/skiko`): record the Windows build's
      `args.gn` in the fork repo, and move its `publish-mingw.yml` off deprecated actions.

## 4. Accepted gaps and decisions (don't relitigate)

- **Drag out of the window** is a no-op (`Sdl3DragAndDropOwner.requestDragAndDropTransfer`):
  SDL3 has no portable start-drag. Drop into the window works.
- **Accessibility**: no screen-reader pipeline; `PlatformScreenReader` is a non-throwing
  no-op.
- **Text input** starts once per window, not per focused field
  (`SDL_StartTextInput` / `SDL_StopTextInput`).
- `loadImageBitmap` / `loadSvgPainter` take JVM `InputStream`s - not applicable on K/N.
- **Perf won't-fix**: the per-frame full-surface clear and per-frame Metal drawable
  reacquire match upstream's `MetalRedrawer`. Upstream's `GlobalSnapshotManager`
  scheduling stays deferred unless a Windows-GL gap shows up.
- **Pixel identity across OSes** (one FreeType-backed `SkFontMgr` for bundled fonts on
  every target) would go beyond upstream, which uses each host's font manager. Only if
  deliberately wanted.
- **Lifecycle coordinates**: the port standardises on google `androidx.lifecycle:*`;
  upstream Koin / Coil / Pulse reference the `org.jetbrains.androidx.lifecycle:*`
  mirrors and are repointed in their build files. A consumer that pulls the jetbrains
  mirrors itself gets duplicate `unique_name` klib warnings - harmless today.
- **Build, intentional**: the bridge plugin's substitution table is larger than the root
  build's (see `ComposeDesktopNativeBridgePlugin.kt`); the injected `@file:Suppress(...)`
  on vendored files, `-Xexpect-actual-classes`, `kotlin.incremental.native=false`,
  `composeDesktopNative.substitution=false` in-repo, and the JVM-parity forced versions.
- **Gradle 10**: the deprecations `--warning-mode all` reports all come from third-party
  plugins (KGP 2.4, Compose Hot Reload); recheck with KGP 2.5.
