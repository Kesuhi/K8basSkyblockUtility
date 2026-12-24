package com.k8bas.skyblockutility.ui.widget

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
import org.lwjgl.sdl.SDLKeycode

/**
 * The key a widget reads for a press (REQ-P263-10, R63). 26.3's own text fields match Ctrl+A/C/X/V by the key code, the letter
 * the keyboard layout puts on the key (`InputWithModifiers.isSelectAll()` compares `shortcutKey()`), while
 * `KeyEvent.key()` is the physical key. So the shortcut letters here are read by the key code too, and every other key
 * stays physical: on AZERTY Ctrl+A is the key labelled A, in the mod's fields as in the chat box.
 */
object ShortcutKeys {
	/** The physical keys of the shortcut letters. One that carries another letter on this layout is no shortcut key. */
	private val LETTER_KEYS = intArrayOf(InputConstants.KEY_A, InputConstants.KEY_C, InputConstants.KEY_X, InputConstants.KEY_V, InputConstants.KEY_F)

	/**
	 * [key] is the physical key (`KeyEvent.key()`), [keycode] the layout's key code (`KeyEvent.keycode()`). A shortcut
	 * letter by its key code; a shortcut letter's physical key that carries another letter as [InputConstants.UNKNOWN]; any
	 * other key as itself.
	 */
	@JvmStatic
	fun of(key: Int, keycode: Int): Int = when (keycode) {
		SDLKeycode.SDLK_A -> InputConstants.KEY_A
		SDLKeycode.SDLK_C -> InputConstants.KEY_C
		SDLKeycode.SDLK_X -> InputConstants.KEY_X
		SDLKeycode.SDLK_V -> InputConstants.KEY_V
		SDLKeycode.SDLK_F -> InputConstants.KEY_F
		else -> if (key in LETTER_KEYS) InputConstants.UNKNOWN.value else key
	}

	/** The same for an event. */
	@JvmStatic
	fun of(event: KeyEvent): Int = of(event.key(), event.keycode())
}
