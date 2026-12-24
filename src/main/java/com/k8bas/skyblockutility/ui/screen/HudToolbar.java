package com.k8bas.skyblockutility.ui.screen;

import com.k8bas.skyblockutility.ui.render.Animated;
import com.k8bas.skyblockutility.ui.render.Easing;
import com.k8bas.skyblockutility.ui.render.UiTime;

/**
 * The HUD editor toolbar's timing (REQ-HUD-08), apart from its drawing so tests can step it on a clock: the hint panel shown
 * for 4 s from the first frame, or until the first drag, nudge or scale, then fading out over 300 ms and back in while the
 * pointer rests on the card; the card fading to 30 % while an element is dragged over it; Reset All's second click. Every
 * fade is instant with Animations OFF (REQ-UI-39). Also where the card sits (EC-HUD-11, R63).
 */
final class HudToolbar {
	static final long HINT_SHOWN_MS = 4_000;
	static final long HINT_FADE_MS = 300;
	static final long CARD_FADE_MS = 150;
	/** The card's opacity while an element is dragged over it. */
	static final float CARD_DIMMED = 0.3F;
	/** How long Reset All waits for its second click. */
	static final long CONFIRM_MS = 3_000;
	/**
	 * The card's lower place (EC-HUD-11, R63): its bottom this far above the window's bottom edge, clear of the hotbar, the XP
	 * bar and one row each of hearts and armour (up to 49 GUI px from the edge; a second row of hearts reaches 59).
	 */
	static final int LOWER_CLEAR = 52;

	private final UiTime time;
	private final Animated onCard;
	private final Animated card;
	/** When the hint starts to fade: 4 s after the first frame, or the first drag, nudge or scale; MAX_VALUE before the first frame. */
	private long hideAt = Long.MAX_VALUE;
	private boolean shown;
	/** Until when Reset All asks for its second click; MIN_VALUE when it does not. */
	private long confirmUntil = Long.MIN_VALUE;

	HudToolbar(UiTime time) {
		this.time = time;
		this.onCard = new Animated(0F, HINT_FADE_MS, time);
		this.card = new Animated(1F, CARD_FADE_MS, time);
	}

	/** The hint panel's opacity this frame, with the pointer on the card or not. */
	float hintAlpha(boolean pointerOnCard) {
		long now = time.millis();
		if (!shown) {
			shown = true;
			hideAt = Math.min(hideAt, now + HINT_SHOWN_MS);
		}
		onCard.animateTo(pointerOnCard ? 1F : 0F);
		float own;
		if (now < hideAt) {
			own = 1F;
		} else if (!time.motion()) {
			own = 0F;
		} else {
			own = 1F - Easing.outCubic((now - hideAt) / (float) HINT_FADE_MS);
		}
		return Math.max(own, onCard.value());
	}

	/** A drag, nudge or scale: the hint starts to fade now, unless it already has. */
	void acted() {
		hideAt = Math.min(hideAt, time.millis());
	}

	/** The card's opacity this frame, with an element dragged over it or not. */
	float cardAlpha(boolean dragOverCard) {
		card.animateTo(dragOverCard ? CARD_DIMMED : 1F);
		return card.value();
	}

	/**
	 * EC-HUD-11 (R63): whether the card sits in its lower place. The top place while no element lies under it; the lower place
	 * while one does and none lies under that; with both taken, where it is now, so it does not jump back and forth. A window
	 * too short for the lower place keeps it at the top. The editor asks only while no element is dragged or scaled.
	 */
	static boolean lowerPlace(boolean topTaken, boolean lowerTaken, boolean lowerNow, boolean lowerFits) {
		if (!lowerFits || !topTaken) {
			return false;
		}
		return !lowerTaken || lowerNow;
	}

	/**
	 * EC-HUD-11 (R63): whether the lower place at {@code lowerTop}, with {@code hintSpace} GUI px above it for the hint panel and
	 * its gap, clears the top place, which ends at {@code topBottom}; so the hint never covers the element the card moved from.
	 */
	static boolean lowerFits(int lowerTop, int hintSpace, int topBottom) {
		return lowerTop - hintSpace >= topBottom;
	}

	/** EC-HUD-11 (R63): the lower place's top edge for a card {@code cardHeight} GUI px high. */
	static int lowerTop(int screenHeight, int cardHeight) {
		return screenHeight - LOWER_CLEAR - cardHeight;
	}

	/** Whether Reset All is asking for its second click now. */
	boolean confirming() {
		if (confirmUntil != Long.MIN_VALUE && time.millis() >= confirmUntil) {
			confirmUntil = Long.MIN_VALUE;
		}
		return confirmUntil != Long.MIN_VALUE;
	}

	/** A click on Reset All: true when it is the second one within 3 s and every element is to be reset; else it starts asking. */
	boolean resetAllClicked() {
		if (confirming()) {
			confirmUntil = Long.MIN_VALUE;
			return true;
		}
		confirmUntil = time.millis() + CONFIRM_MS;
		return false;
	}
}
