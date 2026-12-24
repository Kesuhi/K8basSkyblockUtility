package com.k8bas.skyblockutility.ui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** REQ-UI-18 (T2.9b): which keys navigate the settings screen, and which never do. */
class NavKeyTest {
	@Test
	void tabIsNextAndShiftTabIsPrevious() {
		assertEquals(NavKey.NEXT, NavKey.of(InputConstants.KEY_TAB, false, false, false));
		assertEquals(NavKey.PREVIOUS, NavKey.of(InputConstants.KEY_TAB, true, false, false));
	}

	@Test
	void ctrlOrAltTabIsNotNavigation() {
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_TAB, false, true, false));
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_TAB, false, false, true));
	}

	@Test
	void spaceEnterAndKeypadEnterActivate() {
		assertEquals(NavKey.ACTIVATE, NavKey.of(InputConstants.KEY_SPACE, false, false, false));
		assertEquals(NavKey.ACTIVATE, NavKey.of(InputConstants.KEY_RETURN, false, false, false));
		assertEquals(NavKey.ACTIVATE, NavKey.of(InputConstants.KEY_NUMPADENTER, false, false, false));
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_RETURN, false, true, false), "Ctrl+Enter");
	}

	@Test
	void arrowsHomeEndPagesDelete() {
		assertEquals(NavKey.RIGHT, NavKey.of(InputConstants.KEY_RIGHT, false, false, false));
		assertEquals(NavKey.LEFT, NavKey.of(InputConstants.KEY_LEFT, false, false, false));
		assertEquals(NavKey.DOWN, NavKey.of(InputConstants.KEY_DOWN, false, false, false));
		assertEquals(NavKey.UP, NavKey.of(InputConstants.KEY_UP, false, false, false));
		assertEquals(NavKey.HOME, NavKey.of(InputConstants.KEY_HOME, false, false, false));
		assertEquals(NavKey.END, NavKey.of(InputConstants.KEY_END, false, false, false));
		assertEquals(NavKey.PAGE_UP, NavKey.of(InputConstants.KEY_PAGEUP, false, false, false));
		assertEquals(NavKey.PAGE_DOWN, NavKey.of(InputConstants.KEY_PAGEDOWN, false, false, false));
		assertEquals(NavKey.DELETE, NavKey.of(InputConstants.KEY_DELETE, false, false, false));
	}

	/** Esc, E and F3 are never navigation, so the Esc order and AC-UI-05 stay as they are. */
	@Test
	void lettersEscapeAndFunctionKeysAreNone() {
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_E, false, false, false));
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_ESCAPE, false, false, false));
		assertEquals(NavKey.NONE, NavKey.of(InputConstants.KEY_F3, false, false, false));
	}
}
