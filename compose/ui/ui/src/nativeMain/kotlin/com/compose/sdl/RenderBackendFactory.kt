package com.compose.sdl

// ==================
// MARK: Renderer entry points (expect)
// ==================

/* The renderer seam :desktop-native-window builds against. The skikoRendererMain source set
   (attached to every native target) supplies the actual.

   Declared as an expect in nativeMain - not just a plain fun in
   skikoRendererMain - so shared nativeMain METADATA (what :desktop-native-window's
   KotlinMultiplatform publication compiles against) can see the symbol.
   Without the expect the actual would sit below nativeMain and be invisible to
   nativeMain-level consumers on the WINDOWS publish job - the only host that
   declares every target, and so the one that produces the root modules. */

/** Create the render backend for the selected [GpuMode]; null when the
   backend can't initialise (caller falls back / reports). */
expect fun createRenderBackend(inSdl: Sdl3Backend, inGpu: GpuMode): RenderBackend?

/** The renderer module's per-OS default GpuMode (used for GpuMode.Auto). */
expect fun rendererPreferredGpuMode(): GpuMode

/** Installs the renderer's encoded-image decoder (painterResource PNG / JPEG / WebP / SVG) if none
   is set yet. A render backend installs it when it is created; compositions that run before any
   window exists - a Tray icon from painterResource, a tray-only app - need it earlier. */
expect fun ensureImageDecoder()

/** Registers the Skia implementation of ui-graphics / ui-text (:ui-skiko,
   `registerSkikoComposeImplementation`), as upstream's application {} does: nothing draws or
   lays out text until it is. Idempotent. An expect because :ui-skiko's registration lives in
   its skiko-bound source sets, which this shared nativeMain can't see. */
expect fun ensureSkikoImplementation()
