package com.k8bas.skyblockutility.ui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLKeycode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * AC-P263-11 [A] (REQ-P263-10, R63): the mod's letter shortcuts follow the keyboard layout as 26.3's own text fields do, which
 * match Ctrl+A/C/X/V by the key code ({@code InputWithModifiers.isSelectAll()} compares {@code shortcutKey()}, javap), while
 * every other editing key stays the physical key. The layouts are given as (physical key, key code) pairs, as SDL reports them.
 */
class ShortcutKeysTest {
	private String text = "";
	private final TextEditModel.Clipboard clipboard = new TextEditModel.Clipboard() {
		@Override
		public String get() {
			return text;
		}

		@Override
		public void set(String value) {
			text = value;
		}
	};

	@Test
	void onAzertyCtrlAIsTheKeyLabelledA() {
		// AZERTY puts "a" on the physical Q key and "q" on the physical A key.
		assertEquals(InputConstants.KEY_A, ShortcutKeys.of(InputConstants.KEY_Q, SDLKeycode.SDLK_A), "physical Q with \"a\"");
		assertEquals(InputConstants.UNKNOWN.getValue(), ShortcutKeys.of(InputConstants.KEY_A, SDLKeycode.SDLK_Q), "physical A with \"q\"");
	}

	@Test
	void onDvorakCtrlCIsTheKeyLabelledC() {
		// Dvorak puts "c" on the physical I key and "j" on the physical C key.
		assertEquals(InputConstants.KEY_C, ShortcutKeys.of(InputConstants.KEY_I, SDLKeycode.SDLK_C), "physical I with \"c\"");
		assertEquals(InputConstants.UNKNOWN.getValue(), ShortcutKeys.of(InputConstants.KEY_C, SDLKeycode.SDLK_J), "physical C with \"j\"");
	}

	@Test
	void onQwertyEveryShortcutLetterIsUnchanged() {
		int[][] letters = {{InputConstants.KEY_A, SDLKeycode.SDLK_A}, {InputConstants.KEY_C, SDLKeycode.SDLK_C}, {InputConstants.KEY_X, SDLKeycode.SDLK_X},
				{InputConstants.KEY_V, SDLKeycode.SDLK_V}, {InputConstants.KEY_F, SDLKeycode.SDLK_F}};
		for (int[] letter : letters) {
			assertEquals(letter[0], ShortcutKeys.of(letter[0], letter[1]), "QWERTY key " + letter[0]);
		}
	}

	@Test
	void everyOtherKeyStaysPhysical() {
		int[][] keys = {{InputConstants.KEY_LEFT, SDLKeycode.SDLK_LEFT}, {InputConstants.KEY_RIGHT, SDLKeycode.SDLK_RIGHT},
				{InputConstants.KEY_BACKSPACE, SDLKeycode.SDLK_BACKSPACE}, {InputConstants.KEY_DELETE, SDLKeycode.SDLK_DELETE},
				{InputConstants.KEY_HOME, SDLKeycode.SDLK_HOME}, {InputConstants.KEY_END, SDLKeycode.SDLK_END},
				// AZERTY puts "m" on the physical semicolon key: still the semicolon key, not M.
				{InputConstants.KEY_SEMICOLON, SDLKeycode.SDLK_M}};
		for (int[] key : keys) {
			assertEquals(key[0], ShortcutKeys.of(key[0], key[1]), "key " + key[0]);
		}
	}

	/** Through the text model, as the mod's text fields get it: Ctrl+A on AZERTY selects all, Ctrl on the physical A does not. */
	@Test
	void theTextModelSelectsAllOnTheLayoutsA() {
		List<String> failed = new ArrayList<>();
		TextEditModel model = new TextEditModel(64, clipboard);
		model.setText("hello");
		// The physical A key carries "q" on AZERTY: no shortcut, so the model does not take it and nothing is selected.
		if (model.key(ShortcutKeys.of(InputConstants.KEY_A, SDLKeycode.SDLK_Q), true, false) || model.hasSelection()) {
			failed.add("Ctrl and the physical A (\"q\") was taken, selecting \"" + model.selected() + "\"");
		}
		model.setText("hello");
		model.key(ShortcutKeys.of(InputConstants.KEY_Q, SDLKeycode.SDLK_A), true, false);
		if (!"hello".equals(model.selected())) {
			failed.add("Ctrl and the physical Q (\"a\") selected \"" + model.selected() + "\"");
		}
		assertEquals(List.of(), failed);
	}
}
