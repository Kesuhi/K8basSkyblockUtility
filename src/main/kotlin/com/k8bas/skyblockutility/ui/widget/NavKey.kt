package com.k8bas.skyblockutility.ui.widget

import com.mojang.blaze3d.platform.InputConstants

/**
 * What a key means for keyboard navigation in a screen that has it (REQ-UI-18, T2.9b): Tab and Shift+Tab move the
 * focus, Space and Enter activate, the arrows and Home/End/Page Up/Page Down operate the focused control, Delete
 * resets a key binding. Everything else, Esc included, is [NONE], so it goes where it always went.
 */
enum class NavKey {
	NEXT,
	PREVIOUS,
	ACTIVATE,
	LEFT,
	RIGHT,
	UP,
	DOWN,
	HOME,
	END,
	PAGE_UP,
	PAGE_DOWN,
	DELETE,
	NONE,
	;

	companion object {
		/** `InputConstants` key codes; with Ctrl or Alt, Tab and Enter are left to others (Alt+Tab, Ctrl+Enter). */
		@JvmStatic
		fun of(key: Int, shift: Boolean, ctrl: Boolean, alt: Boolean): NavKey = when (key) {
			InputConstants.KEY_TAB -> if (ctrl || alt) NONE else if (shift) PREVIOUS else NEXT
			InputConstants.KEY_SPACE, InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> if (ctrl || alt) NONE else ACTIVATE
			InputConstants.KEY_LEFT -> LEFT
			InputConstants.KEY_RIGHT -> RIGHT
			InputConstants.KEY_UP -> UP
			InputConstants.KEY_DOWN -> DOWN
			InputConstants.KEY_HOME -> HOME
			InputConstants.KEY_END -> END
			InputConstants.KEY_PAGEUP -> PAGE_UP
			InputConstants.KEY_PAGEDOWN -> PAGE_DOWN
			InputConstants.KEY_DELETE -> DELETE
			else -> NONE
		}
	}
}
