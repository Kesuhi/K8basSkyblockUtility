package com.k8bas.skyblockutility.ui.widget

import com.k8bas.skyblockutility.ui.render.Clip
import com.k8bas.skyblockutility.ui.render.ScaleAbout
import com.k8bas.skyblockutility.ui.render.Shapes
import com.k8bas.skyblockutility.ui.render.Theme
import com.k8bas.skyblockutility.ui.render.TooltipLayout
import com.k8bas.skyblockutility.ui.render.UiClock
import com.k8bas.skyblockutility.ui.render.UiFade
import com.k8bas.skyblockutility.ui.render.UiText
import com.k8bas.skyblockutility.ui.render.UiTime
import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorType
import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign

/**
 * A screen of our widgets (T2.3a, T2.3b): lays them out every frame, draws them, and routes input to
 * the one under the mouse, topmost first (REQ-UI-03). The widget that took a press gets that button's
 * drag and release.
 * - While a text field has the keyboard, every key and its release go to it and none to the game or
 *   other mods (E, the mod's keys, the debug keys; REQ-UI-22); Esc leaves the field.
 * - While a keybind widget is armed, the next key or mouse button is its binding (REQ-UI-14).
 * - One overlay (a dropdown's list, a modal) can be open; it is drawn over everything and gets all
 *   input. A click outside closes a plain overlay unchanged and is not passed on; a modal stays.
 *   Esc closes it without applying anything.
 * - The hovered widget's tooltip is drawn last, over everything, inside the window (REQ-UI-19), beside its control after the
 *   pointer has rested there, fading in (REQ-UI-44, [TooltipTimer]).
 * - Each frame it asks the game for the pointer shape of the widget under the mouse, or of the one being dragged
 *   (REQ-UI-43), through the call the game's own widgets use.
 * - A screen that opts in ([keyboardNavigation], REQ-UI-18) is also run from the keyboard: Tab and Shift+Tab move a
 *   focus marked by an accent ring, Space/Enter activate, the arrows operate the focused control. Tab is the one
 *   key a typing field or a plain overlay lets go of (to the next control); a modal keeps Tab inside. The Esc
 *   order above is unchanged.
 *
 * The game checks a few keys (the narrator hotkey) before the screen sees them and turns the input
 * method off each tick unless a vanilla text box is focused, so while one of our text fields has the
 * keyboard an invisible vanilla box is the screen's focused element; it never draws or gets input.
 *
 * Each frame and input event runs on the screen's UI clock source, [time] (REQ-UI-39): the game's, or a motion
 * gametest's test clock with motion on. A frame reads its time once, so its layout and its drawing see the same moment
 * of every animation and glide.
 */
abstract class WidgetScreen protected constructor(title: Component) : Screen(title), OverlayHost {
	private val widgets = ArrayList<Widget>()

	/** The UI clock source this screen's frames and input run on (REQ-UI-39); a motion gametest sets its own. */
	protected var time: UiTime = UiClock.GAME
	private val keysTaken = HashSet<Int>()
	private var pressed: Widget? = null
	private var pressedButton = -1

	/** A mouse button whose press went to a capture or overlay; its release is not passed on. */
	private var swallowedRelease = -1
	private var keyboardFocus: Widget? = null
	private var textInputGuard: EditBox? = null
	private var keyGuard: EditBox? = null
	private var overlay: Overlay? = null
	/** The open overlay's open transition (REQ-UI-38): drawing only; input meets its final layout. */
	private var transition: OverlayTransition? = null
	/** An overlay that closed and fades out (REQ-UI-55): drawn only, never given input; its `closed()` runs once it is gone. */
	private var closing: Overlay? = null
	private var closingTransition: OverlayTransition? = null

	/** Scrolling left over from fractional wheel or trackpad events, below one notch. */
	private var scrollRest = 0.0

	/** Asked for by [drawContent] this frame, with what it is placed beside. */
	private var requestedTooltip = ""
	private val requestedAnchor = IntArray(4)

	/** When the tooltip shows and how far it has faded in (REQ-UI-44). */
	private val tooltipTimer = TooltipTimer()
	private val tooltipAnchor = IntArray(4)

	/**
	 * The mouse buttons pressed on this screen and not released yet, one bit each: no tooltip shows while one is held, whether a
	 * widget took the press or not (REQ-UI-44). The game keeps its own pressed flags only while no screen is open.
	 */
	private var buttonsHeld = 0

	/** The mouse in the last frame, so the tooltip timer knows whether it moved. */
	private var lastMouseX = Int.MIN_VALUE
	private var lastMouseY = Int.MIN_VALUE

	/** A gametest's tooltip box, drawn as it is instead of the hovered one (AC-UI-29, AC-UI-49); null for none. */
	private var placedTooltip: TooltipLayout.Box? = null
	private var lastTooltipAlpha = 0F

	/** The content's scale and its centre as drawn last (T2.9); the mouse maps back through them until the next frame. */
	private var frameScale = 1F
	private var frameCx = 0F
	private var frameCy = 0F

	/** The keyboard focus apart from typing (REQ-UI-18, T2.9b), for screens with [keyboardNavigation]. */
	private val nav = KeyboardNav<Widget>()

	/** The order Tab goes through, refilled on a key or a click (never per frame). */
	private val order = ArrayList<Widget>()
	private val ring = IntArray(4)

	/** A control a key reached, to be scrolled into view before the next layout. */
	private var revealPending: Widget? = null

	/** Counts focus requests, so a press that asked for one (even for the widget that already had it) keeps it. */
	private var focusRequests = 0
	private var lastTooltip: TooltipLayout.Box? = null

	/** The pointer shape asked for in the last frame. */
	private var requestedPointer = PointerShape.DEFAULT

	protected fun <W : Widget> add(widget: W): W {
		widgets.add(widget)
		return widget
	}

	protected fun widgets(): MutableList<Widget> = widgets

	/** The widget that has the keyboard, or null. */
	fun keyboardFocus(): Widget? = keyboardFocus

	/** Whether a mouse button is held on a widget (a slider being dragged). */
	protected fun pressHeld(): Boolean = pressed != null

	/** The open overlay, or null. */
	fun overlay(): Overlay? = overlay

	/**
	 * Whether Tab, Shift+Tab, Space/Enter and the arrows navigate this screen's controls (REQ-UI-18, T2.9b). Off by default:
	 * other screens keep their keys as they were.
	 */
	protected open fun keyboardNavigation(): Boolean = false

	/** The controls Tab goes through, in order; by default the focusable widgets as listed. */
	protected open fun collectFocusOrder(out: MutableList<Widget>) {
		for (widget in widgets) {
			if (widget.focusable()) {
				out.add(widget)
			}
		}
	}

	/** A key reached [widget]: scroll it into view in the next layout. */
	protected open fun revealFocus(widget: Widget) {
	}

	/** The control with the keyboard focus (the ring), typing or not; null for none. */
	fun navFocus(): Widget? = nav.focus

	protected fun clearNavFocus() {
		nav.focus = null
	}

	/** After controls came and went: a focus that is gone moves to the next control still there. */
	protected fun repairNavFocus() {
		nav.repair { widgets.contains(it) || overlay?.widgets()?.contains(it) == true }
	}

	override fun open(opened: Overlay) {
		if (overlay !== opened) {
			closeOverlay(true)
		}
		// Another overlay opening drops one still fading out (REQ-UI-55, EC-UI-31).
		dropClosing()
		focus(null)
		nav.overlayOpened()
		if (overlay !== opened) {
			// It opens on the screen's clock source, also when opened from outside an event.
			transition = timed { OverlayTransition(UiClock.SOURCE) }
			// A tooltip hides, and the delay starts again over the overlay (EC-UI-26).
			tooltipTimer.restart()
		}
		overlay = opened
		updateFocusGuard()
	}

	override fun close(closed: Overlay) {
		if (overlay === closed) {
			closeOverlay(false)
		}
	}

	/** Gives the keyboard to a widget that wants it, or to none. */
	fun focus(widget: Widget?) {
		focusRequests++
		val target = widget?.takeIf { it.wantsKeyboard() }
		if (target === keyboardFocus) {
			return
		}
		keyboardFocus?.setFocused(false)
		keyboardFocus = target
		target?.setFocused(true)
		// A field given the keyboard (a click, Ctrl+F) is also where Tab goes on from.
		if (target != null) {
			nav.focus = target
		}
		updateFocusGuard()
	}

	/**
	 * The vanilla element the game sees as focused: the text-input guard while a field types (it keeps
	 * the input method on), the key guard while a keybind is armed or an overlay is open (it keeps the
	 * narrator hotkey from firing, without the input method), and nothing otherwise.
	 */
	private fun updateFocusGuard() {
		val focused = keyboardFocus
		when {
			focused != null && focused.usesTextInput() -> setFocused(textInputGuard())
			focused != null && focused.capturesKeys() || overlay != null -> setFocused(keyGuard())
			else -> setFocused(null)
		}
	}

	private fun textInputGuard(): EditBox = textInputGuard ?: EditBox(font, 0, 0, 0, 0, Component.empty()).also { textInputGuard = it }

	private fun keyGuard(): EditBox = keyGuard ?: KeyGuard(font).also { keyGuard = it }

	/** Looks like a focused text box to the game's narrator check, but never turns the input method on. */
	private class KeyGuard(font: Font) : EditBox(font, 0, 0, 0, 0, Component.empty()) {
		override fun setFocused(focused: Boolean) {
		}

		override fun canConsumeInput(): Boolean = true
	}

	/**
	 * A resize or GUI-scale change rebuilds the screen, and the game clears its focused element then;
	 * the guard for a focused field, armed keybind or open overlay is put back (EC-UI-01).
	 */
	override fun init() {
		// A new size or GUI scale drops an overlay still fading out (REQ-UI-55).
		dropClosing()
		timed {
			super.init()
			updateFocusGuard()
		}
	}

	/** Runs [block] with [source] as the UI clock source in effect, then puts the one before back. */
	private inline fun <T> timed(source: UiTime = time, block: () -> T): T {
		val previous = UiClock.enter(source)
		try {
			return block()
		} finally {
			UiClock.leave(previous)
		}
	}

	/** Closes the open overlay; [cancel] first when it closes without applying. */
	private fun closeOverlay(cancel: Boolean) {
		val open = overlay ?: return
		if (cancel) {
			open.cancel()
		}
		// REQ-UI-55: what closed it has taken effect; from here it is only drawn, fading from where it was, and takes no input.
		dropClosing()
		val opacity = transition?.opacity() ?: 1F
		overlay = null
		transition = null
		closing = open
		closingTransition = timed { OverlayTransition.closing(UiClock.SOURCE, opacity) }
		if (closingTransition?.done() != false) {
			dropClosing()
		}
		dropPress()
		tooltipTimer.restart()
		nav.overlayClosed()
		updateFocusGuard()
	}

	override fun removed() {
		if (overlay != null) {
			closeOverlay(true)
		}
		dropClosing()
		focus(null)
		nav.clear()
		keysTaken.clear()
		super.removed()
	}

	/** The game behind the screen, dimmed; with no world, the title panorama. Subtitles stay. */
	protected fun extractDimmedGame(graphics: GuiGraphicsExtractor, partialTick: Float) {
		if (minecraft.level == null) {
			extractPanorama(graphics, partialTick)
		}
		graphics.fill(0, 0, width, height, Theme.BACKDROP)
		minecraft.gui.hud.extractDeferredSubtitles()
	}

	/**
	 * A screen shown while Esc is still held (the one before closed on its press, e.g. the HUD editor returning
	 * here) takes that Esc's repeats until its release, so one long press does not close this one too.
	 */
	override fun added() {
		super.added()
		if (InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) {
			keysTaken.add(InputConstants.KEY_ESCAPE)
		}
	}

	/** Sets every widget's bounds for this frame. */
	protected abstract fun layout()

	/** Draws what lies behind the widgets (panel, labels). */
	protected open fun drawContent(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
	}

	/** The opacity a page widget is drawn at, 1 unless a screen fades it (the HUD editor's toolbar under a drag, REQ-HUD-08). */
	protected open fun widgetOpacity(widget: Widget): Float = 1F

	/** Draws over the widgets, under any overlay and the tooltip (a fade veil); in the same scale as the content. */
	protected open fun drawOverWidgets(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
	}

	/**
	 * The scale this frame's content and widgets are drawn at, about the screen centre (an opening panel, T2.9);
	 * asked after [layout]. Overlays and tooltips are never scaled, and while an overlay is open the content is not either.
	 */
	protected open fun contentScale(): Float = 1F

	/** Where a mouse x or y lies in the layout: through the inverse of the scale drawn last, so input meets what was drawn. */
	private fun localX(x: Double): Double = ScaleAbout.toLocal(x, frameCx.toDouble(), frameScale)

	private fun localY(y: Double): Double = ScaleAbout.toLocal(y, frameCy.toDouble(), frameScale)

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		val now = time.millis()
		val source = time
		timed(UiTime.of({ now }, source::motion)) {
			extractFrame(graphics, mouseX, mouseY, partialTick)
			requestPointer(graphics, mouseX, mouseY)
		}
	}

	/**
	 * Asks the game for this frame's pointer shape (REQ-UI-43): a held drag's, or the topmost widget's under the mouse, as
	 * input meets it (only the overlay's while one is open). The game starts each frame's request at the default and applies
	 * it after the frame, so the arrow is back in the first frame without this screen (EC-UI-27).
	 */
	private fun requestPointer(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
		val shape = PointerPick.pick(activeWidgets(), pressed, localX(mouseX.toDouble()), localY(mouseY.toDouble()))
		requestedPointer = shape
		graphics.requestCursor(cursorType(shape))
	}

	/** For tests: the pointer shape asked for in the last frame. */
	fun requestedPointer(): PointerShape = requestedPointer

	private fun extractFrame(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick)
		revealPending?.let {
			revealPending = null
			revealFocus(it)
		}
		layout()
		requestedTooltip = ""
		// The transform input maps through until the next frame; no scale under an open overlay.
		frameScale = if (overlay != null) 1F else contentScale()
		frameCx = width / 2F
		frameCy = height / 2F
		val lookX = localX(mouseX.toDouble())
		val lookY = localY(mouseY.toDouble())
		// Under an open overlay nothing shows hover.
		val underX = if (overlay != null) -1 else floor(lookX).toInt()
		val underY = if (overlay != null) -1 else floor(lookY).toInt()
		val scaled = frameScale != 1F
		if (scaled) {
			graphics.pose().pushMatrix()
			graphics.pose().scaleAround(frameScale, frameCx, frameCy)
		}
		try {
			drawContent(graphics, underX, underY)
			for (widget in widgets) {
				val fade = UiFade.enter(widgetOpacity(widget))
				try {
					drawClipped(graphics, widget, underX, underY)
				} finally {
					UiFade.leave(fade)
				}
			}
			drawFocusRing(graphics, false)
			drawOverWidgets(graphics, underX, underY)
		} finally {
			if (scaled) {
				graphics.pose().popMatrix()
			}
		}
		// An overlay that closed fades out over the page (REQ-UI-55): drawn as it was, with no hover, no focus and no input.
		val ghost = closing
		val fading = closingTransition
		if (ghost != null && fading != null) {
			ghost.layout(width, height)
			if (fading.done() || !ghost.stillAnchored()) {
				dropClosing()
			} else {
				drawOverlayLayer(graphics, ghost, fading, NOWHERE_PIXEL, NOWHERE_PIXEL, false)
			}
		}
		val open = overlay
		if (open != null) {
			open.layout(width, height)
			if (!open.stillAnchored()) {
				// Its anchor is gone: no fade out where it no longer belongs.
				closeOverlay(true)
				dropClosing()
				lastTooltip = null
				lastTooltipAlpha = 0F
				return
			}
			drawOverlayLayer(graphics, open, transition, mouseX, mouseY, true)
		}
		drawTooltip(graphics, mouseX, mouseY, lookX, lookY)
	}

	/**
	 * Draws an overlay over the page: its backdrop if modal and its shadow, frame and widgets, fading and scaling as [shown]
	 * says (REQ-UI-38, REQ-UI-55), and, if [live], its focus ring.
	 */
	private fun drawOverlayLayer(graphics: GuiGraphicsExtractor, layer: Overlay, shown: OverlayTransition?, mouseX: Int, mouseY: Int, live: Boolean) {
		graphics.nextStratum()
		if (layer.modal()) {
			// The backdrop eases in and out with the overlay (REQ-UI-38, REQ-UI-55).
			val alpha = shown?.backdropAlpha(Theme.BACKDROP ushr 24) ?: (Theme.BACKDROP ushr 24)
			graphics.fill(0, 0, width, height, (alpha shl 24) or (Theme.BACKDROP and 0xFFFFFF))
			graphics.nextStratum()
		}
		val fade = UiFade.enter(shown?.opacity() ?: 1F)
		var scaled = false
		try {
			scaled = scaleIn(graphics, layer, shown)
			// Its soft shadow first, under it, fading and scaling with it (REQ-UI-41).
			layer.bounds()?.let { box ->
				val region = layer.shadowClip()
				if (region == null) {
					Shapes.shadow(graphics, box[0], box[1], box[2] - box[0], box[3] - box[1], layer.radius())
				} else {
					Clip.push(graphics, region.x, region.y, region.width, region.height).use { clip ->
						if (clip.visible()) {
							Shapes.shadow(graphics, box[0], box[1], box[2] - box[0], box[3] - box[1], layer.radius())
						}
					}
				}
			}
			layer.drawFrame(graphics, font, mouseX, mouseY)
			for (widget in layer.widgets()) {
				drawClipped(graphics, widget, mouseX, mouseY)
			}
			if (live) {
				drawFocusRing(graphics, true)
			}
		} finally {
			if (scaled) {
				graphics.pose().popMatrix()
			}
			UiFade.leave(fade)
		}
	}

	/** Ends a closing overlay's fade: it is no longer drawn, and its `closed()` frees what it held (the wheel's texture). */
	protected fun dropClosing() {
		val ghost = closing ?: return
		closing = null
		closingTransition = null
		ghost.closed()
	}

	/** For tests: the overlay still fading out after it closed, or null (REQ-UI-55). */
	fun closingOverlay(): Overlay? = closing

	/** For tests: the closing overlay's opacity on this screen's clock (as it is drawn), or -1 for none. */
	fun closingOpacityForTests(): Float = timed { if (closing == null) -1F else closingTransition?.opacity() ?: -1F }

	/**
	 * While [open] scales in, maps its box onto the scaled one about its anchor, whose edges lie on the physical-pixel grid
	 * (REQ-UI-34); returns whether a pose was pushed. Input is not mapped: it meets the final layout.
	 */
	private fun scaleIn(graphics: GuiGraphicsExtractor, open: Overlay, shown: OverlayTransition?): Boolean {
		if (shown == null || shown.scale() >= 1F) {
			return false
		}
		val box = open.bounds() ?: return false
		val anchor = open.anchor() ?: return false
		val map = shown.pose(box[0], box[1], box[2], box[3], anchor[0], anchor[1], Shapes.guiScale()) ?: return false
		graphics.pose().pushMatrix()
		graphics.pose().translate(map[0], map[1])
		graphics.pose().scale(map[2], map[3])
		graphics.pose().translate(-box[0].toFloat(), -box[1].toFloat())
		return true
	}

	/** For tests: the open overlay's transition, or null. */
	fun overlayTransition(): OverlayTransition? = transition

	/**
	 * The keyboard focus ring in the accent colour (REQ-UI-17), in the layer that has the focus ([inOverlay]); none after a
	 * click, and none for a field that is typing (it draws its own outline). Clipped like its widget.
	 */
	private fun drawFocusRing(graphics: GuiGraphicsExtractor, inOverlay: Boolean) {
		if (!keyboardNavigation() || nav.focusInOverlay != inOverlay) {
			return
		}
		val target = nav.ringTarget(keyboardFocus, overlay != null) ?: return
		if (!target.showing()) {
			return
		}
		target.focusRing(ring)
		val accent = Theme.current().accent()
		val region = target.clip()
		val shift = drawShiftY(target)
		if (region == null) {
			shifted(graphics, shift) { Shapes.focusRing(graphics, ring[0], ring[1], ring[2], ring[3], target.focusRadius(), accent) }
			return
		}
		Clip.push(graphics, region.x, region.y, region.width, region.height).use { clip ->
			if (clip.visible()) {
				shifted(graphics, shift) { Shapes.focusRing(graphics, ring[0], ring[1], ring[2], ring[3], target.focusRadius(), accent) }
			}
		}
	}

	/**
	 * How far [widget] is drawn below its laid-out place this frame, less than 1 GUI px: the fraction of a slide drawn on the
	 * physical-pixel grid (REQ-UI-34). Input still meets the whole-px layout.
	 */
	protected open fun drawShiftY(widget: Widget): Float = 0F

	/** Runs [block] moved down by [shift] GUI px; inside a clip, so the clip stays where it is. */
	private inline fun shifted(graphics: GuiGraphicsExtractor, shift: Float, block: () -> Unit) {
		if (shift == 0F) {
			block()
			return
		}
		graphics.pose().pushMatrix()
		try {
			graphics.pose().translate(0F, shift)
			block()
		} finally {
			graphics.pose().popMatrix()
		}
	}

	/** Draws a widget inside its clip region, if it has one; the mouse outside the region is no hover. */
	private fun drawClipped(graphics: GuiGraphicsExtractor, widget: Widget, mouseX: Int, mouseY: Int) {
		val region = widget.clip()
		val shift = drawShiftY(widget)
		if (region == null) {
			shifted(graphics, shift) { widget.draw(graphics, font, mouseX, mouseY) }
			return
		}
		if (!widget.showing()) {
			return
		}
		val inside = region.contains(mouseX.toDouble(), mouseY.toDouble())
		Clip.push(graphics, region.x, region.y, region.width, region.height).use { clip ->
			if (clip.visible()) {
				shifted(graphics, shift) { widget.draw(graphics, font, if (inside) mouseX else -1, if (inside) mouseY else -1) }
			}
		}
	}

	/**
	 * Shows a tooltip this frame, for something drawn in [drawContent] rather than a widget (e.g. a label cut with "..."), placed
	 * beside it: [x], [y], [width] by [height]. A widget's own tooltip under the mouse comes first.
	 */
	protected fun showTooltip(text: String?, x: Int, y: Int, width: Int, height: Int) {
		requestedTooltip = text ?: ""
		requestedAnchor[0] = x
		requestedAnchor[1] = y
		requestedAnchor[2] = width
		requestedAnchor[3] = height
	}

	/** The tooltip drawn in the last frame, or null. */
	protected fun lastTooltip(): TooltipLayout.Box? = lastTooltip

	/** The last drawn tooltip's opacity, 0 to 1, for tests. */
	protected fun lastTooltipAlpha(): Float = lastTooltipAlpha

	/**
	 * For gametests: draws a tooltip with [text] in a box at [x], [y], [width] by [height] in every frame, whatever is hovered, so
	 * it can be put over a slider (AC-UI-29, AC-UI-49); a null [text] goes back to the hovered tooltip. The text wraps to the
	 * box's width; lines past its height are drawn below it.
	 */
	fun placeTooltipForTests(text: String?, x: Int, y: Int, width: Int, height: Int) {
		placedTooltip = text?.let {
			TooltipLayout.Box(java.util.List.copyOf(TooltipLayout.wrap(it, maxOf(1, width - 2 * TooltipLayout.PADDING), font::width)), x, y, width, height)
		}
	}

	/**
	 * The tooltip of the topmost widget under the mouse that has one, over everything else (REQ-UI-19): a control without one
	 * shows its card's. With an overlay open only its widgets count. None while a press is held, so a drag is not covered.
	 * It shows once the pointer has rested on its control, beside that control (the widget the text is from, or a list's row,
	 * as much of it as its region shows), and fades in (REQ-UI-44).
	 */
	private fun drawTooltip(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, lookX: Double, lookY: Double) {
		lastTooltip = null
		lastTooltipAlpha = 0F
		val moved = mouseX != lastMouseX || mouseY != lastMouseY
		lastMouseX = mouseX
		lastMouseY = mouseY
		placedTooltip?.let {
			drawTooltipBox(graphics, it, 1F)
			return
		}
		var text = ""
		var owner: Any? = null
		// None while a mouse button is held, whether a widget took the press or not.
		if (pressed == null && buttonsHeld == 0) {
			val active = activeWidgets()
			for (i in active.size - 1 downTo 0) {
				val widget = active[i]
				// The widget under the mouse in the layout (the content may be scaled).
				if (widget.contains(lookX, lookY) && widget.inClip(lookX, lookY)) {
					val own = widget.tooltipAt(lookX, lookY)
					if (!own.isNullOrEmpty()) {
						text = own
						owner = widget
						widget.tooltipAnchor(lookX, lookY, tooltipAnchor)
						cutToRegion(widget.clip())
						break
					}
				}
			}
			if (text.isEmpty() && overlay == null && requestedTooltip.isNotEmpty()) {
				text = requestedTooltip
				owner = this
				requestedAnchor.copyInto(tooltipAnchor)
			}
		}
		val time = UiClock.SOURCE
		if (!tooltipTimer.update(time.millis(), owner, text, tooltipAnchor[0], tooltipAnchor[1], tooltipAnchor[2], tooltipAnchor[3], moved, time.motion())) {
			return
		}
		val box = TooltipLayout.anchored(text, tooltipAnchor[0], tooltipAnchor[1], tooltipAnchor[2], tooltipAnchor[3], width, height, font::width)
		drawTooltipBox(graphics, box, tooltipTimer.alpha())
	}

	/** The tooltip's anchor cut to [region], so it goes beside what shows of its control. */
	private fun cutToRegion(region: com.k8bas.skyblockutility.ui.render.ClipRect?) {
		if (region == null) {
			return
		}
		val left = maxOf(tooltipAnchor[0], region.x)
		val top = maxOf(tooltipAnchor[1], region.y)
		val right = minOf(tooltipAnchor[0] + tooltipAnchor[2], region.right())
		val bottom = minOf(tooltipAnchor[1] + tooltipAnchor[3], region.bottom())
		tooltipAnchor[0] = left
		tooltipAnchor[1] = top
		tooltipAnchor[2] = maxOf(0, right - left)
		tooltipAnchor[3] = maxOf(0, bottom - top)
	}

	private fun drawTooltipBox(graphics: GuiGraphicsExtractor, box: TooltipLayout.Box, alpha: Float) {
		lastTooltip = box
		lastTooltipAlpha = alpha
		graphics.nextStratum()
		val fade = UiFade.enter(alpha)
		try {
			Shapes.shadow(graphics, box.x(), box.y(), box.width(), box.height(), Shapes.RADIUS_CONTROL)
			Shapes.roundedRect(graphics, box.x(), box.y(), box.width(), box.height(), Shapes.RADIUS_CONTROL, Theme.SIDEBAR)
			Shapes.roundedHairline(graphics, box.x(), box.y(), box.width(), box.height(), Shapes.RADIUS_CONTROL, Theme.SEPARATOR)
			var lineY = box.y() + TooltipLayout.PADDING
			for (line in box.lines()) {
				UiText.draw(graphics, font, line, box.x() + TooltipLayout.PADDING, lineY, Theme.TEXT_PRIMARY)
				lineY += TooltipLayout.LINE_HEIGHT
			}
		} finally {
			UiFade.leave(fade)
		}
	}

	private fun activeWidgets(): List<Widget> = overlay?.widgets() ?: widgets

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean = timed {
		buttonsHeld = buttonsHeld or buttonBit(event.button())
		handleClick(event, doubleClick)
	}

	private fun handleClick(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		// An armed keybind takes the button as its input (R27: left cancels, right resets, others bind).
		val focused = keyboardFocus
		if (focused != null && focused.capturesKeys()) {
			focused.captureMouse(event.button(), KeyMappingTarget.mouseKeyName(event.button()))
			focus(null)
			swallowedRelease = event.button()
			return true
		}
		val active = activeWidgets()
		val x = localX(event.x())
		val y = localY(event.y())
		for (i in active.size - 1 downTo 0) {
			val widget = active[i]
			if (!widget.inClip(x, y)) {
				continue
			}
			val requestsBefore = focusRequests
			val overlayBefore = overlay
			if (widget.press(x, y, event.button())) {
				if (pressed !== widget) {
					dropPress()
				}
				pressed = widget
				pressedButton = event.button()
				if (keyboardNavigation()) {
					// The ring hides; Tab goes on from the clicked control, or from the field the press gave the keyboard to
					// (the search box's clear button), or the control gets the focus back when the overlay it opened closes.
					val handedOver = if (focusRequests != requestsBefore) keyboardFocus else null
					nav.pointer(handedOver ?: widget.takeIf { it.focusable() }, overlay !== overlayBefore)
					if (overlay === overlayBefore) {
						nav.focusInOverlay = overlay?.widgets()?.contains(widget) == true
						fillOrder()
						nav.remember(order)
					}
				}
				// A press that set the focus itself (a clear button handing it back to its field) keeps that.
				if (focusRequests == requestsBefore) {
					focus(widget)
				}
				return true
			}
		}
		val open = overlay
		if (open != null) {
			// No scale while an overlay is open, so these are the raw coordinates.
			if (!open.modal() && !open.contains(event.x(), event.y())) {
				closeOverlay(true)
				nav.ringVisible = false
			}
			swallowedRelease = event.button()
			return true
		}
		// A left click that nothing takes (empty space, a card's text, a scroll area) leaves the field;
		// other buttons keep it.
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			focus(null)
			nav.pointer(null, false)
		}
		return super.mouseClicked(event, doubleClick)
	}

	override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean = timed { handleDrag(event, dragX, dragY) }

	private fun handleDrag(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
		val held = pressed
		if (held != null && event.button() == pressedButton) {
			held.drag(localX(event.x()), localY(event.y()))
			return true
		}
		return super.mouseDragged(event, dragX, dragY)
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean = timed {
		// After any release the tooltip's delay starts again (REQ-UI-44).
		buttonsHeld = buttonsHeld and buttonBit(event.button()).inv()
		tooltipTimer.restart()
		handleRelease(event)
	}

	/**
	 * Ends a press whose release will not come to its widget: another button's press took over, or its overlay closed. The
	 * widget is released away from everything, so it lets go (a held look ends, REQ-UI-53) without acting as on a click.
	 */
	private fun dropPress() {
		val held = pressed ?: return
		pressed = null
		pressedButton = -1
		held.release(NOWHERE, NOWHERE)
	}

	private fun handleRelease(event: MouseButtonEvent): Boolean {
		val held = pressed
		if (held != null && event.button() == pressedButton) {
			pressed = null
			pressedButton = -1
			held.release(localX(event.x()), localY(event.y()))
			return true
		}
		if (event.button() == swallowedRelease) {
			swallowedRelease = -1
			return true
		}
		return super.mouseReleased(event)
	}

	/**
	 * One step per wheel event, whatever the scroll sensitivity; small trackpad movements add up to a
	 * step. Shift gives the fine step (on macOS Shift turns the wheel horizontal, which counts too).
	 * With an overlay open the wheel only reaches the overlay.
	 */
	override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean =
		timed { handleScroll(mouseX, mouseY, scrollX, scrollY) }

	private fun handleScroll(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
		// The wheel hides a tooltip, and the delay starts again for what is then under the pointer (EC-UI-26).
		tooltipTimer.restart()
		// During a slider drag the wheel is ignored, wherever the pointer is (REQ-UI-37).
		if (pressed?.blocksWheel() == true) {
			scrollRest = 0.0
			return true
		}
		val fine = Minecraft.getInstance().hasShiftDown()
		val amount = if (scrollY != 0.0) scrollY else if (fine) scrollX else 0.0
		val notches: Int
		if (abs(amount) >= 1) {
			notches = sign(amount).toInt()
			scrollRest = 0.0
		} else {
			scrollRest += amount
			notches = scrollRest.toInt()
			scrollRest -= notches
		}
		if (notches != 0) {
			val active = activeWidgets()
			val x = localX(mouseX)
			val y = localY(mouseY)
			for (i in active.size - 1 downTo 0) {
				if (active[i].inClip(x, y) && active[i].scroll(x, y, notches, fine)) {
					return true
				}
			}
		}
		return overlay != null || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
	}

	override fun keyPressed(event: KeyEvent): Boolean = timed { handleKey(event) }

	private fun handleKey(event: KeyEvent): Boolean {
		val navigating = keyboardNavigation()
		val navKey = if (navigating) navKeyOf(event) else NavKey.NONE
		// A held Space or Enter that just activated a control must not pick in the list it opened, bind the capture it armed
		// or press the button it led to.
		if (navigating && nav.isActivationRepeat(keyId(event))) {
			return true
		}
		// A held Esc that left a field or closed something must not go on to close what lies behind.
		if (event.key() == InputConstants.KEY_ESCAPE && keysTaken.contains(keyId(event))) {
			return true
		}
		val focused = keyboardFocus
		if (focused != null && focused.capturesKeys()) {
			keysTaken.add(keyId(event))
			focused.captureKey(InputConstants.getKey(event).name, event.key() == InputConstants.KEY_ESCAPE)
			focus(null)
			return true
		}
		if (focused != null) {
			keysTaken.add(keyId(event))
			// Tab leaves a field for the next control; every other key stays the field's (REQ-UI-22).
			if (navKey == NavKey.NEXT || navKey == NavKey.PREVIOUS) {
				navigate(navKey == NavKey.NEXT)
				return true
			}
			if (event.key() == InputConstants.KEY_ESCAPE) {
				focus(null)
			} else {
				// The shortcut letters by the layout, as in 26.3's own fields (R63).
				focused.key(ShortcutKeys.of(event), shortcutCtrl(event), shift(event))
			}
			// Taken, so the game does not run the key's mapping or debug keys.
			return true
		}
		val open = overlay
		if (open != null) {
			keysTaken.add(keyId(event))
			if (navKey == NavKey.NEXT || navKey == NavKey.PREVIOUS) {
				if (!open.modal()) {
					// Tab leaves a dropdown's list unchanged and goes on from its box.
					closeOverlay(true)
				}
				navigate(navKey == NavKey.NEXT)
				return true
			}
			val inside = nav.focus
			if (navKey != NavKey.NONE && open.modal() && inside != null && open.widgets().contains(inside) && navigateKey(inside, navKey, event)) {
				return true
			}
			if (event.key() == InputConstants.KEY_ESCAPE) {
				closeOverlay(true)
			} else {
				open.key(ShortcutKeys.of(event), shortcutCtrl(event), shift(event))
			}
			// The screen never closes behind an overlay.
			return true
		}
		if (navKey == NavKey.NEXT || navKey == NavKey.PREVIOUS) {
			// Taken even with nothing to focus, so the game's own Tab handling never runs here.
			if (!pressHeld()) {
				navigate(navKey == NavKey.NEXT)
			}
			return true
		}
		// A repeat of a key taken above (a held Esc; an Enter that picked in a list or was bound) is taken too: it
		// cannot close the screen, and does not activate the control that has the focus again.
		if (keysTaken.contains(keyId(event))) {
			return true
		}
		val current = nav.focus
		if (navKey != NavKey.NONE && current != null && !pressHeld() && navigateKey(current, navKey, event)) {
			return true
		}
		return super.keyPressed(event)
	}

	/**
	 * Tab or Shift+Tab: the next (previous) control takes the focus and is scrolled into view; a field is given the
	 * keyboard with its text selected, as Ctrl+F does.
	 */
	private fun navigate(forward: Boolean) {
		fillOrder()
		val next = nav.navigate(order, forward) ?: return
		nav.focusInOverlay = overlay != null
		if (next.wantsKeyboard()) {
			focus(next)
			(next as? TextField)?.model()?.selectAll()
		} else {
			focus(null)
		}
		revealPending = next
	}

	/** The order Tab goes through now: an open modal's controls, or the screen's; only placed, enabled ones (a plain list has none). */
	private fun fillOrder() {
		order.clear()
		val open = overlay
		if (open != null) {
			if (open.modal()) {
				for (widget in open.widgets()) {
					if (widget.focusable() && widget.isEnabled && placed(widget)) {
						order.add(widget)
					}
				}
			}
			return
		}
		collectFocusOrder(order)
		order.removeIf { !it.focusable() || !it.isEnabled || !placed(it) }
	}

	/** Laid out this frame (a control scrolled out of view still is; Tab brings it into view). */
	private fun placed(widget: Widget): Boolean = widget.width() > 0 && widget.height() > 0

	/**
	 * Space/Enter or an arrow for the focused control: Space/Enter activates it (Enter gives a field the keyboard again),
	 * other keys go to its [Widget.navKey]. True if it used the key.
	 */
	private fun navigateKey(widget: Widget, key: NavKey, event: KeyEvent): Boolean {
		if (key == NavKey.ACTIVATE) {
			nav.ringVisible = true
			revealPending = widget
			// Recorded first: an activation that leaves the screen (the HUD editor) has this cleared with the screen.
			nav.activated(keyId(event), event.key() == InputConstants.KEY_SPACE)
			keysTaken.add(keyId(event))
			var done = widget.activate()
			if (!done && widget.wantsKeyboard() && event.key() != InputConstants.KEY_SPACE) {
				focus(widget)
				done = true
			}
			if (!done) {
				nav.released(keyId(event))
				keysTaken.remove(keyId(event))
				return false
			}
			// An armed keybind wants the next key.
			if (widget.wantsKeyboard()) {
				focus(widget)
			}
			return true
		}
		if (!widget.navKey(key, shift(event))) {
			return false
		}
		nav.ringVisible = true
		revealPending = widget
		return true
	}

	/** Releases of keys taken above are taken too; others reach the game, so no key stays held. */
	override fun keyReleased(event: KeyEvent): Boolean = timed { handleKeyRelease(event) }

	private fun handleKeyRelease(event: KeyEvent): Boolean {
		nav.released(keyId(event))
		if (keysTaken.remove(keyId(event))) {
			return true
		}
		return super.keyReleased(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean = timed { handleChar(event) }

	private fun handleChar(event: CharacterEvent): Boolean {
		// The space that follows a Space activation types nowhere.
		if (keyboardNavigation() && nav.takeSpaceChar(event.codepoint())) {
			return true
		}
		val focused = keyboardFocus
		if (focused != null) {
			focused.typed(event.codepoint())
			return true
		}
		return overlay != null || super.charTyped(event)
	}

	companion object {

		/** A point away from every widget, for a release that must not act as a click ([dropPress]). */
		private const val NOWHERE = -1.0e9

		/** A pointer away from every widget, for drawing a closing overlay with no hover. */
		private const val NOWHERE_PIXEL = -100_000

		/** A mouse button's bit in [buttonsHeld]; none for a button number past 31. */
		private fun buttonBit(button: Int): Int = if (button in 0..31) 1 shl button else 0

		/** The game's cursor for a shape; the default is the one the game starts each frame with. */
		private fun cursorType(shape: PointerShape): CursorType = when (shape) {
			PointerShape.DEFAULT -> CursorType.DEFAULT
			PointerShape.HAND -> CursorTypes.POINTING_HAND
			PointerShape.TEXT -> CursorTypes.IBEAM
			PointerShape.RESIZE_HORIZONTAL -> CursorTypes.RESIZE_EW
			PointerShape.RESIZE_VERTICAL -> CursorTypes.RESIZE_NS
			PointerShape.MOVE -> CursorTypes.RESIZE_ALL
			PointerShape.CROSSHAIR -> CursorTypes.CROSSHAIR
		}

		/** What a key means for navigation; Ctrl and Alt read from the keyboard too, as gametest input carries no modifiers. */
		private fun navKeyOf(event: KeyEvent): NavKey {
			val client = Minecraft.getInstance()
			return NavKey.of(event.key(), shift(event), event.hasControlDownWithQuirk() || client.hasControlDown(), event.hasAltDown() || client.hasAltDown())
		}

		/** A key's identity for press/release pairing; keys without a scancode are told apart by key code. */
		private fun keyId(event: KeyEvent): Int = if (event.key() != InputConstants.UNKNOWN.value) event.key() else -1000 - event.keycode()

		/**
		 * Ctrl (Cmd on macOS) for shortcuts and word moves, but not with Alt: Windows reports AltGr, which
		 * types characters such as "ą" or "@", as Ctrl+Alt. Also read from the keyboard, as gametest input
		 * carries no modifiers.
		 */
		@JvmStatic
		protected fun shortcutCtrl(event: KeyEvent): Boolean {
			val client = Minecraft.getInstance()
			val ctrl = event.hasControlDownWithQuirk() || client.hasControlDown()
			val alt = event.hasAltDown() || client.hasAltDown()
			return ctrl && !alt
		}

		@JvmStatic
		protected fun shift(event: KeyEvent): Boolean = event.hasShiftDown() || Minecraft.getInstance().hasShiftDown()
	}
}
