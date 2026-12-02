package com.compose.sdl.graphics

import androidx.compose.ui.graphics.GraphicsContext

// ==================
// MARK: GraphicsContext factory seam (B2 / P1.3)
// ==================

/** ComposeOwner.graphicsContext comes from this seam because upstream's
   SkiaGraphicsContext (which owns a skiko RenderNodeContext) lives on :ui-skiko's two
   skiko branches (official / fork), which a shared nativeMain can't see. */
expect fun createGraphicsContext(): GraphicsContext
