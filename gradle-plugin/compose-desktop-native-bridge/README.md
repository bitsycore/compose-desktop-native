# Compose Desktop Native Bridge

`com.bitsycore.compose-desktop-native.bridge` lets an app declare the **official Compose
Multiplatform coordinates once in `commonMain`** and run on every platform CMP
supports **plus** the port's Kotlin/Native desktop targets (mingwX64,
linuxX64, linuxArm64, macosArm64 - no JVM).

Gradle dependency-substitution rules cannot ship inside a Maven artifact, so
this plugin carries them instead: on every configuration belonging to a native
desktop target it replaces the official coordinates (`org.jetbrains.compose.*`,
and the vendored ecosystem libraries below) with the port's published klibs
(`com.bitsycore.compose.*`, `com.bitsycore.koin`, ...; full list under
[What gets substituted](#what-gets-substituted)). All other targets
(android / jvm / iOS / wasm) keep resolving the official artifacts untouched. `org.jetbrains.compose.runtime` is never substituted - the official
runtime klibs serve every target.

## Usage

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        // Port artifacts + bridge plugin, no authentication needed.
        maven("https://maven.bitsycore.com/releases")
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        // Pins the version only; the module below applies it.
        id("com.bitsycore.compose-desktop-native.bridge") version "<release-version>"
    }
}

dependencyResolutionManagement {
    repositories {
        // The port's own artifacts AND the bitsycore skiko fork
        // (com.bitsycore.skiko:skiko / :skiko-mingwx64) both live here - public,
        // no credentials. Windows (mingwX64) renders through the fork; macOS and
        // Linux use the official org.jetbrains.skiko from Maven Central.
        maven("https://maven.bitsycore.com/releases")
        google()
        mavenCentral()
    }
}
```

> The port is also published to GitHub Packages
> (`https://maven.pkg.github.com/bitsycore/compose-desktop-native`) as an
> authenticated fallback - same coordinates, needs a PAT with `read:packages`.

```kotlin
// module build.gradle.kts - official coords, everywhere.
// Applying the plugin HERE exposes the `composeDesktopNative` extension, which
// reports the exact Compose versions the port tracks, so you never hand-match
// them against compose.properties.
plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
    id("com.bitsycore.compose-desktop-native.bridge")
}

kotlin {
    macosArm64(); linuxX64(); mingwX64()   // + jvm()/android()/ios if you like
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:${composeDesktopNative.composeRuntime}")
            implementation("org.jetbrains.compose.ui:ui:${composeDesktopNative.compose}")
            implementation("org.jetbrains.compose.foundation:foundation:${composeDesktopNative.compose}")
            implementation("org.jetbrains.compose.material3:material3:${composeDesktopNative.composeMaterial3}")
        }
        // The native app shell (nativeComposeApp / Window / Tray) is the port's
        // own API - no official coordinate to substitute, depend on it directly.
        nativeMain.dependencies {
            implementation("com.bitsycore.compose:desktop-native-window:${composeDesktopNative.version}")
        }
    }
}
```

`composeDesktopNative` exposes five read-only values: `compose` (ui /
foundation / animation / material), `composeMaterial3` and
`composeMaterial3Adaptive` (each versioned separately upstream),
`composeRuntime`, and `version` (the port klib version being substituted). You can still write literal versions if you prefer; the extension
just removes the drift.

### Ecosystem libraries

Substitution is not limited to Compose. Several popular libraries stop short of
Kotlin/Native desktop upstream; the port vendors them and the bridge swaps them
in on native desktop targets, so you declare the **official** coordinates and
they resolve everywhere:

```kotlin
commonMain.dependencies {
    // Koin - koin-core already ships desktop-native klibs and is used as-is;
    // koin-compose, koin-compose-viewmodel, koin-compose-navigation3 (and
    // koin-core-viewmodel underneath) are the vendored, substituted ones.
    implementation("io.insert-koin:koin-core:4.2.2")
    implementation("io.insert-koin:koin-compose:4.2.2")
    implementation("io.insert-koin:koin-compose-viewmodel:4.2.2")
    implementation("io.insert-koin:koin-compose-navigation3:4.2.2")

    // Coil 3 - no mingwX64 upstream anywhere, and no desktop native at all for
    // its compose layer.
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.6.3")
    implementation("io.coil-kt.coil3:coil-svg:3.6.3")

    // Pulse MVI
    implementation("com.bitsycore.lib:pulse:0.4.1")
    implementation("com.bitsycore.lib:pulse-compose:0.4.1")
}
```

Two caveats:

- Koin's `koin-compose-viewmodel-navigation` is **not** substituted. It sits on
  Navigation 2's `navigation-compose`, which publishes no mingwX64 or linux
  klibs under either the `androidx.*` or `org.jetbrains.androidx.*`
  coordinates. Use `koin-compose-navigation3` instead.
- Lifecycle comes from the **google** `androidx.lifecycle:*` coordinates here.
  If your own build also pulls the `org.jetbrains.androidx.lifecycle:*` mirrors,
  you will get the same classes twice - pick one.

### What gets substituted

On native desktop configurations only, each official coordinate below resolves to
the port's klib at `composeDesktopNative.version`:

| Official | Modules |
|---|---|
| `org.jetbrains.compose.ui` | ui, ui-graphics, ui-text, ui-skiko, ui-unit, ui-geometry, ui-util, ui-backhandler, ui-tooling-preview |
| `org.jetbrains.compose.foundation` | foundation, foundation-layout |
| `org.jetbrains.compose.animation` | animation, animation-core, animation-graphics |
| `org.jetbrains.compose.material3` / `.material` | material3, material3-ripple / material-ripple |
| `org.jetbrains.compose.material3.adaptive` | adaptive, adaptive-layout, adaptive-navigation, adaptive-navigation3 |
| `org.jetbrains.compose.components` | components-resources |
| `org.jetbrains.androidx.navigation3` | navigation3-ui |
| `io.insert-koin` | koin-core-viewmodel, koin-compose, koin-compose-viewmodel, koin-compose-navigation3 |
| `io.coil-kt.coil3` | coil-core, coil, coil-compose-core, coil-compose, coil-svg, coil-network-core, coil-network-ktor3 |
| `com.bitsycore.lib` | pulse, pulse-viewmodel, pulse-compose, pulse-test |

Never substituted: the Compose runtime, `koin-core`, the androidx architecture
libraries (lifecycle, savedstate, navigation3-runtime, navigationevent,
window-core - they ship desktop-native klibs), and the port's own
`desktop-native-window` / `sdl-core`. The source of truth is `bridgeTable` in
`ComposeDesktopNativeBridgePlugin.kt`.

### Settings-wide or per-module

The plugin applies at either level, but only one of them per build (applying in
both is ignored the second time):

```kotlin
// settings.gradle.kts - every module of the build
plugins { id("com.bitsycore.compose-desktop-native.bridge") version "<v>" }
```

```kotlin
// build.gradle.kts - this module only (compose-plugin style)
plugins { id("com.bitsycore.compose-desktop-native.bridge") }
```

Note the difference between the two settings blocks: a
`pluginManagement { plugins { id(...) version ... } }` entry only PINS the
version (so module-level applications can omit it); the top-level
`plugins { }` block in settings is what actually applies it build-wide.
Rule of thumb: single app module → apply in the module; multi-module builds →
apply once in settings.

When applied from settings, the type-safe `composeDesktopNative` accessor is not
generated in the module scripts. The same values are still available through
project extra properties:

```kotlin
val compose = project.extra["composeDesktopNative.compose"] as String
val material3 = project.extra["composeDesktopNative.composeMaterial3"] as String
val runtime = project.extra["composeDesktopNative.composeRuntime"] as String
// also composeDesktopNative.composeMaterial3Adaptive and composeDesktopNative.version
```

## compose.desktop.native - the application block for native

The native counterpart of `compose.desktop { application { mainClass } }`:

```kotlin
compose.desktop {
    application { mainClass = "app.MainJvmKt" }   // upstream jvm
    native { entryPoint = "app.main" }            // compose-desktop-native
}
```

Declares an executable with that entry point on every Kotlin/Native desktop
target - no `targets.withType<KotlinNativeTarget> { binaries.executable { … } }`
boilerplate. If you declare your own `binaries.executable { }` (e.g. for extra
linker flags), it keeps everything it configures; `entryPoint` only fills in
where the executable didn't set one, so the two compose.

### App icon

Declare the app icon inside `native { }` as PNG files:

```kotlin
compose.desktop {
    native {
        entryPoint = "app.main"
        icon {
            light.from("icons/app-32.png", "icons/app-128.png")
            dark.from("icons/app-dark-32.png", "icons/app-dark-128.png") // optional
            // exeIcon.from("icons/app-16.png", …, "icons/app-256.png")  // optional
            // resourceDir.set("icon")        // data.kres subfolder (default)
            // embedWindowsIcon.set(true)     // embed the .exe icon (default)
        }
    }
}
```

The plugin (no Python / native tooling needed - pure-Kotlin codec):

- decodes each PNG to a raw RGBA blob and bundles it into `data.kres` under
  `<resourceDir>/<pngBaseName>.rgba`. Your app selects it at runtime, matched
  to the OS light/dark theme:

  ```kotlin
  nativeComposeWindow(
      title = "My App",
      icon = AppWindowIcon(
          light = listOf("icon/app-128.rgba", "icon/app-32.rgba"),
          dark  = listOf("icon/app-dark-128.rgba", "icon/app-dark-32.rgba"),
      ),
  ) { App() }
  ```

  List one path per size you supply - the largest becomes the base and the rest
  become alternate resolutions SDL picks from (title bar / taskbar / Alt-Tab).
  The runtime icon uses core SDL only, so it works on every target.

- on **Windows**, assembles a multi-size `.ico` from `exeIcon` (or `light` when
  `exeIcon` is unset), compiles it with `windres`, and links it into the `.exe`
  so Explorer and the pinned taskbar show it. Nothing to install: `windres` is
  taken from `PATH` if present, otherwise from the mingw toolchain Kotlin/Native
  already downloads for the mingwX64 target (`~/.konan/dependencies/msys2-mingw-w64-*`).
  Set `embedWindowsIcon.set(false)` to skip the embed.
  The resource object is linked into every mingw executable - the one the plugin
  creates via `native { entryPoint }` and hand-declared
  `binaries.executable { }` ones alike.

The runtime window icon and the `.exe` icon can differ: point `light` at a
background-less mark (looks right in the taskbar) and `exeIcon` at the full
branded icon with a background (stays legible in Explorer) - the same split
apidemo uses.

### Default fonts

The port's default fonts are bundled into `data.kres` automatically:
`font/NotoSans.ttf` backs `FontFamily.Default`, `font/NotoSans-Italic.ttf` its
real `FontStyle.Italic`, and `font/NotoSansMono.ttf` backs `FontFamily.Monospace`
(Google ships no Mono italic, so that one is slanted synthetically). Text looks
the same on every OS, and matches the JVM build when it uses Noto too. All are
on by default:

```kotlin
compose.desktop {
    native {
        fonts {
            bundleNotoSans.set(false)        // optional: FontFamily.Default → system sans-serif
            bundleNotoSansItalic.set(false)  // optional: Italic → synthetic slant of NotoSans
                                             // (also skipped when bundleNotoSans is false)
            bundleNotoSansMono.set(false)    // optional: FontFamily.Monospace → system monospace
        }
    }
}
```

`-PbundleDefaultFont=false` skips all of them for one build. The fonts are pinned to
a google/fonts commit, SHA-256 verified, and downloaded once into
`~/.gradle/caches/compose-desktop-native/fonts/` (if the download fails, the
error names the exact path to drop the file at). Without them the runtime falls back to the OS fonts.
Your own fonts go through Compose Resources (`Res.font.*`) as usual.

## composeResources - zero setup

If the module also applies the official `org.jetbrains.compose` plugin, the
bridge completes the resources story on the native desktop targets: it
registers a `package<Variant>ComposeResources<Target>` task per native
executable that bundles the target's aggregated resources (this module's plus
its dependencies', from Kotlin's `<target>AggregateResources`; the Compose
plugin's prepared resources when that task doesn't exist) into
`data.kres` next to the binary (a STORED zip the port's runtime reads via
SDL_GetBasePath). Files under `src/commonMain/composeResources/` + the
generated `Res.*` accessors then work exactly like on every other platform -
drawables, strings (`values/*.xml`), fonts, raw files:

```kotlin
commonMain.dependencies {
    implementation("org.jetbrains.compose.components:components-resources:<cmp-version>")
}
```

`compose.resources { packageOfResClass = … }` is honoured; source-set
overrides follow the default hierarchy (a `mingwX64Main` resource beats a
`commonMain` one).

`data.kres` entries are STORED by default (the runtime reads an entry with one
fseek+fread). Pass `-PcompressResources=true` (or set it in `gradle.properties`)
to DEFLATE them for a smaller distributable - the runtime inflates on read.

## Windows runtime files

On mingwX64, Skia comes from the bitsycore skiko fork as a DLL, and Skia's text
shaping needs its ICU data file. Kotlin/Native has no runtime library loader, so
both must sit next to the `.exe`. The plugin provisions them for every mingwX64
executable, after `link*ExecutableMingwX64` and before `run*ExecutableMingwX64`:

- `provisionSkikoDll{Debug,Release}MingwX64` copies `skiko-windows-x64.dll` from
  `com.bitsycore.skiko:skiko-mingwx64:<v>:windows-x64@dll`.
- `provisionSkikoIcu{Debug,Release}MingwX64` extracts `icudtl.dat` from the
  official `org.jetbrains.skiko:skiko-awt-runtime-windows-x64` jar (Maven Central).
  Without it, the first paragraph layout aborts.

`<v>` defaults to the fork the port was built against; override it with
`-PskikoMingwVersion=<v>`. A Windows distributable is therefore `<app>.exe`,
`data.kres`, `skiko-windows-x64.dll` and `icudtl.dat`.

## Notes

- The substituted klib version defaults to the plugin's own version (both ship
  from the same tag). Override with `composeDesktopNative.version=<x>` in
  `gradle.properties` when mixing releases.
- `composeDesktopNative.substitution=false` disables the substitution half while
  keeping the packaging / icon / `compose.desktop.native` DSL - for builds that
  already provide the port modules another way (the port repo itself uses this:
  its root build substitutes the official coords to project modules).
- Use `composeDesktopNative.compose` / `.composeMaterial3` / `.composeRuntime`
  (above) for the official coords rather than hardcoding a version. Substitution
  replaces the requested version on native, but your jvm/android targets resolve
  the official artifacts at the version you write, so matching what the port
  tracks keeps every target on the same API. The values come straight from the
  release the plugin shipped with; no need to read `compose.properties` by hand.
- Needs a Gradle daemon on JVM 17+. The settings apply uses
  `gradle.lifecycle.beforeProject` (Gradle 8.8+); the plugin is built and tested
  with Gradle 9.x and Kotlin 2.4.
- App windowing/main-loop (`com.bitsycore.compose:desktop-native-window`) is the
  port's own API - depend on it directly; no substitution involved.
