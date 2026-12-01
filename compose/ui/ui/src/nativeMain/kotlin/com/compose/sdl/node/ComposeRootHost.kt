package com.compose.sdl.node

import androidx.compose.runtime.Applier
import com.compose.sdl.node.impl.ComposeOwner
import androidx.compose.ui.node.LayoutNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

// ==================
// MARK: ComposeRootHost
// ==================

/**
 Public facade the :desktop-native-window layer drives the upstream layout engine through.
 `LayoutNode` / `Owner` / `ComposeOwner` / `NodeApplier` are all internal to
 :core, so this hides them behind a public surface: [applier] (upcast to
 Applier<*> for the Composition), [attach], [setConstraints],
 [measureAndLayout], plus the input entry points ([onPointerRaw] / [onWheel])
 that feed the vendored PointerInputEventProcessor - the same upstream pipeline
 clickable / hoverable / detectDragGestures / awaitPointerEventScope all use.
 The internal [rootNode] is read by the renderer backend (also in :core) to paint.
*/
class ComposeRootHost(inDensity: Float = 1f) {

	internal val rootNode: LayoutNode = LayoutNode().apply {
		// The root measures its children against the incoming constraints and
		// places them at the origin - upstream's RootMeasurePolicy. Without this
		// the root keeps LayoutNode's ErrorMeasurePolicy ("Undefined measure").
		measurePolicy = androidx.compose.ui.layout.RootMeasurePolicy
	}
	private val mOwner = ComposeOwner(rootNode, Density(inDensity), LayoutDirection.Ltr)
	private val mApplier = NodeApplier(rootNode)

	// Upcast to the public supertype so the internal NodeApplier / LayoutNode
	// don't leak across the module boundary; Composition accepts Applier<*>.
	val applier: Applier<*> get() = mApplier

	fun attach() {
		// Install the focus root + drag-and-drop root on the root LayoutNode
		// (upstream AndroidComposeView does the same via
		// `focusOwner.modifier.then(dragAndDropManager.modifier)`). Without the
		// focus root the focus tree has no origin and requestFocus never
		// sticks; without the DnD root the root DragAndDropNode never receives
		// events from Sdl3DragAndDropOwner's dispatch calls.
		rootNode.modifier = mOwner.focusOwner.modifier.then(mOwner.dragAndDropManager.modifier)
		mOwner.attach()
		// Turn on snapshot observation so writes to `mutableStateOf` (ScrollState.value,
		// LazyList firstVisibleItemIndex, etc.) fire the appropriate invalidation
		// callbacks - requestRelayout / requestRemeasure - routing through the vendored
		// MeasureAndLayoutDelegate. Without this, `ScrollState.value = N` mutates the
		// state but the placement lambda inside ScrollNode.measure never re-runs, so
		// the child layer's move(IntOffset(0, -scroll)) never happens → scroll offset
		// is invisible even though the state is updating.
		mOwner.snapshotObserver.startObserving()
	}

	fun setConstraints(inWidth: Int, inHeight: Int) {
		mOwner.setRootConstraints(Constraints.fixed(inWidth, inHeight))
	}

	// Pump the owner's node-animation frame clock (scroll fling / animateScrollToItem / node
	// Animatables). Called once per frame by ComposeWindow with a monotonic nanos timestamp.
	fun sendAnimationFrame(inNanos: Long) {
		mOwner.animationFrameClock.sendFrame(inNanos)
	}

	// True while a node-level animation (scroll fling, node Animatable) awaits the next
	// animation frame - the node half of the window's quiescence signal (render-to-quiescence
	// screenshot capture asks the window whether ANY work is still pending).
	fun hasAnimationAwaiters(): Boolean = mOwner.animationFrameClock.hasAwaiters

	fun measureAndLayout() {
		// Flush deferred end-of-apply work (focus invalidation etc.) before measuring, so
		// requestFocus() from composition OR from a pointer event this frame takes effect -
		// e.g. focus-on-click, which schedules a focus invalidation during event dispatch.
		mOwner.onEndApplyChanges()
		mOwner.measureAndLayout()
		// Drop snapshot observations whose scope is no longer valid (detached nodes,
		// destroyed layers, disposed draw scopes). Upstream RootNodeOwner does this after
		// the measure pass; without it, every disposed subtree's measure/layout/DRAW
		// observation scopes linger in the OwnerSnapshotObserver forever - each pins its
		// observed object graph (a leak the P2.2 soak caught on ripple/indication draws).
		mOwner.snapshotObserver.clearInvalidObservations()
	}

	// Draw the composed tree into [canvas] - re-records dirty layers, then walks
	// the root so clean layers replay their cached content. Backends call this
	// instead of rootNode.draw so retained-layer bookkeeping runs each frame.
	fun drawRoot(canvas: androidx.compose.ui.graphics.Canvas) {
		mOwner.renderRoot(canvas)
	}

	// The window wires this to set needsFrame - a layer whose content changed
	// (OwnedLayer.invalidate) schedules a frame even with nothing else pending.
	fun setInvalidationCallback(callback: () -> Unit) {
		mOwner.onInvalidate = callback
	}

	// The owner's FocusOwner IS a FocusManager - the window provides it as LocalFocusManager.
	val focusManager: androidx.compose.ui.focus.FocusManager get() = mOwner.focusOwner

	// ==================
	// MARK: Owner-backed values for the composition-locals seed
	// ==================
	// Upstream vendored `CompositionLocals.kt` defaults throw when read without a
	// Provider; ComposeWindow wraps setContent in a CompositionLocalProvider whose
	// values come from the ComposeOwner attached below. These accessors expose the
	// right fields without leaking the `internal Owner` interface across modules.
	val density: androidx.compose.ui.unit.Density get() = mOwner.density
	val layoutDirection: androidx.compose.ui.unit.LayoutDirection get() = mOwner.layoutDirection
	val viewConfiguration: androidx.compose.ui.platform.ViewConfiguration get() = mOwner.viewConfiguration
	val graphicsContext: androidx.compose.ui.graphics.GraphicsContext get() = mOwner.graphicsContext
	val inputModeManager: androidx.compose.ui.input.InputModeManager get() = mOwner.inputModeManager
	val hapticFeedback: androidx.compose.ui.hapticfeedback.HapticFeedback get() = mOwner.hapticFeedBack
	val textToolbar: androidx.compose.ui.platform.TextToolbar get() = mOwner.textToolbar
	val windowInfo: androidx.compose.ui.platform.WindowInfo get() = mOwner.windowInfo

	// Push SDL window focus into windowInfo.isWindowFocused (focus-reactive UI).
	fun setWindowFocused(inFocused: Boolean) = mOwner.setWindowFocused(inFocused)
	val softwareKeyboardController: androidx.compose.ui.platform.SoftwareKeyboardController
		get() = mOwner.softwareKeyboardController

	// Upstream's common locals for this host's Owner, as upstream's own scene provides around
	// its content: LocalOwner plus the locals derived from it. Since Compose 1.13 every
	// platform local defaults to `LocalOwner.currentValue.<x>`, so nothing reads correctly
	// without it. :ui-internal (LocalOwner / ProvideCommonCompositionLocals), hence the wrapper.
	@androidx.compose.runtime.Composable
	fun ProvideOwnerLocals(content: @androidx.compose.runtime.Composable () -> Unit) {
		androidx.compose.ui.platform.ProvideCommonCompositionLocals(mOwner, content)
	}

	// PointerIconService and its composition local are :ui-internal, so ComposeWindow
	// can't provide the local directly. This wrapper seeds it from the owner so
	// Modifier.pointerHoverIcon reaches pointerIconService (which applies the SDL cursor).
	@androidx.compose.runtime.Composable
	fun ProvidePointerIconService(content: @androidx.compose.runtime.Composable () -> Unit) {
		androidx.compose.runtime.CompositionLocalProvider(
			androidx.compose.ui.platform.LocalPointerIconService provides mOwner.pointerIconService,
			content = content,
		)
	}

	// ==================
	// MARK: Key input - route to the focused node via the FocusOwner
	// ==================

	/** Routes a key event to the focused node's KeyInput chain (upstream onPreKeyEvent /
	   onKeyEvent) - drives text-field editing keys (backspace / arrows / enter) and
	   clickable Enter/Space activation. Returns true if some node consumed it. */
	fun dispatchKeyEvent(inEvent: androidx.compose.ui.input.key.KeyEvent): Boolean =
		runCatching { mOwner.focusOwner.dispatchKeyEvent(inEvent) }.getOrDefault(false)

	// ==================
	// MARK: Input - feed the vendored PointerInputEventProcessor
	// ==================

	// Feed a raw pointer event to the vendored PointerInputEventProcessor (upstream
	// PointerInputModifierNode dispatch - hover / gestures / clickable). inType: 0=Move
	// 1=Press 2=Release; inButton: 0=primary 1=secondary 2=tertiary. The internal
	// `expect PointerInputEvent` has no commonMain constructor, so the actual build+dispatch
	// lives in nativeMain (feedPointerToProcessor).
	fun onPointerRaw(inX: Float, inY: Float, inType: Int, inButton: Int, inUptime: Long) {
		feedPointerToProcessor(mOwner, inType, inButton, inUptime, inX, inY)
	}

	// Mouse wheel - feed a scroll PointerInputEvent to the processor so the vendored
	// Modifier.scrollable (MouseWheelScrollingLogic) handles it, exactly like upstream.
	fun onWheel(inX: Float, inY: Float, inDeltaX: Float, inDeltaY: Float, inUptime: Long) {
		feedScrollToProcessor(mOwner, inX, inY, inDeltaX, inDeltaY, inUptime)
	}

	// ==================
	// MARK: Drag-and-drop - feed SDL_EVENT_DROP_* into the tree
	// ==================
	//
	// The :desktop-native-window loop maps SDL_EVENT_DROP_BEGIN / POSITION / FILE / TEXT /
	// COMPLETE to these methods; Sdl3DragAndDropOwner accumulates the drop
	// session and dispatches through the root DragAndDropNode on COMPLETE.

	fun onDropBegin() = mOwner.dragAndDropManager.dropBegin()
	fun onDropPosition(inX: Float, inY: Float) = mOwner.dragAndDropManager.dropPosition(inX, inY)
	fun onDropFile(inPath: String) = mOwner.dragAndDropManager.dropFile(inPath)
	fun onDropText(inText: String) = mOwner.dragAndDropManager.dropText(inText)
	fun onDropComplete() = mOwner.dragAndDropManager.dropComplete()
}

// NOTE: feedPointerToProcessor / feedScrollToProcessor are plain nativeMain
// functions in PointerEventBridge.native.kt. This facade moved from commonMain to
// nativeMain (it now constructs the native retained-layer OwnedLayer via
// ComposeOwner), so the former expect/actual split collapsed to a single native
// definition - see RENDERER.md §5.
