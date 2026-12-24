package com.k8bas.skyblockutility.ui.widget;

import com.k8bas.skyblockutility.ui.option.Binding;
import com.k8bas.skyblockutility.ui.render.Animated;
import com.k8bas.skyblockutility.ui.render.ColorMath;
import com.k8bas.skyblockutility.ui.render.Shapes;
import com.k8bas.skyblockutility.ui.render.Theme;
import com.k8bas.skyblockutility.ui.render.UiClock;
import com.k8bas.skyblockutility.ui.render.UiSound;
import com.k8bas.skyblockutility.ui.render.UiTime;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.LongSupplier;

/** An on/off switch whose knob slides in 150 ms (REQ-UI-06, REQ-UI-17). A click flips the binding at once (live apply). */
public final class ToggleSwitch extends Widget {
	public static final int WIDTH = 22;
	public static final int HEIGHT = 12;

	private final Binding<Boolean> binding;
	private final Runnable clickSound;
	private final Animated knob;

	/** On a clock alone, with motion always on (tests). */
	public ToggleSwitch(Binding<Boolean> binding, Runnable clickSound, LongSupplier clock) {
		this(binding, clickSound, UiTime.of(clock, () -> true));
	}

	public ToggleSwitch(Binding<Boolean> binding, Runnable clickSound, UiTime time) {
		this.binding = binding;
		this.clickSound = clickSound;
		this.knob = new Animated(binding.get() ? 1F : 0F, Animated.DEFAULT_DURATION_MS, time);
	}

	/** A switch with the click sound, on the UI clock source (REQ-UI-39). */
	public static ToggleSwitch of(Binding<Boolean> binding) {
		return new ToggleSwitch(binding, UiSound::click, UiClock.SOURCE);
	}

	public boolean value() {
		return binding.get();
	}

	/** For tests: where the knob is drawn now, 0 at the off end to 1 at the on end. */
	public float knob() {
		return knob.value();
	}

	public void toggle() {
		boolean value = !binding.get();
		binding.set(value);
		knob.animateTo(value ? 1F : 0F);
		clickSound.run();
	}

	/** Sets the value; nothing (no sound) when it already is. */
	private void set(boolean value) {
		if (binding.get() != value) {
			toggle();
		}
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public boolean activate() {
		if (!enabled) {
			return false;
		}
		toggle();
		return true;
	}

	/** Left is off, right is on. */
	@Override
	public boolean navKey(NavKey key, boolean fine) {
		if (!enabled || key != NavKey.LEFT && key != NavKey.RIGHT) {
			return false;
		}
		set(key == NavKey.RIGHT);
		return true;
	}

	@Override
	public int focusRadius() {
		return height / 2 + 2;
	}

	@Override
	public PointerShape cursorAt(double mouseX, double mouseY) {
		return PointerShape.HAND;
	}

	@Override
	public boolean press(double mouseX, double mouseY, int button) {
		if (!enabled || button != InputConstants.MOUSE_BUTTON_LEFT || !contains(mouseX, mouseY)) {
			return false;
		}
		held = true;
		toggle();
		return true;
	}

	@Override
	public void release(double mouseX, double mouseY) {
		held = false;
	}

	@Override
	public void draw(GuiGraphicsExtractor graphics, Font font, int mouseX, int mouseY) {
		// A change from elsewhere (a keybind, a reset) slides the knob too.
		knob.animateTo(binding.get() ? 1F : 0F);
		Theme theme = Theme.current();
		float t = knob.value();
		// REQ-UI-53: pressed, the track as drawn now mixed toward black (asked each frame, so a look a disable cut short ends).
		float press = pressLook(mouseX, mouseY);
		int track = pressed(trackColour(t, theme.accent(), enabled), enabled ? press : 0F);
		int knobColor = knobColour(t, enabled);
		Shapes.roundedRect(graphics, x, y, width, height, height / 2, faded(track));
		int knobSize = height - 4;
		Shapes.roundedRect(graphics, knobX(x, width, height, t, Shapes.guiScale()), y + 2, knobSize, knobSize, knobSize / 2, faded(knobColor));
	}

	/** Its track at {@code t} (0 off, 1 on) for an enabled switch, or the disabled track. */
	public static int trackColour(float t, int accent, boolean enabled) {
		return enabled ? ColorMath.lerp(Theme.TOGGLE_OFF, accent, t) : Theme.CARD_HOVER;
	}

	/** Its knob at {@code t} for an enabled switch, or the disabled knob. */
	static int knobColour(float t, boolean enabled) {
		return enabled ? ColorMath.lerp(Theme.TEXT_SECONDARY, Theme.TEXT_PRIMARY, t) : Theme.TEXT_DISABLED;
	}

	/**
	 * The knob's left edge in GUI px at {@code t} (0 off, 1 on) for a switch at x, w×h: on the physical-pixel grid at GUI
	 * scale {@code scale} (REQ-UI-34), so it slides in screen-pixel steps.
	 */
	static float knobX(int x, int width, int height, float t, int scale) {
		int knobSize = height - 4;
		return Shapes.snap(x + 2 + (width - 4 - knobSize) * t, scale);
	}
}
