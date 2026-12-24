package com.k8bas.skyblockutility.ui.screen;

import com.k8bas.skyblockutility.ui.render.UiTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AC-HUD-15 [A] (REQ-HUD-08, T3.53), on a test clock: the hint panel shows from the first frame, fades from 4 s and is gone at
 * 4.3 s, or from the first drag, nudge or scale; it fades back in over 300 ms while the pointer rests on the card. The card
 * fades to 30 % over 150 ms while an element is dragged over it. Reset All asks for a second click within 3 s. With
 * Animations OFF every fade is instant. EC-HUD-11 [decided R63]: where the card sits.
 */
class HudToolbarTest {
	private final long[] now = {20_000};
	private final boolean[] motion = {true};
	private final HudToolbar toolbar = new HudToolbar(UiTime.of(() -> now[0], () -> motion[0]));

	@Test
	void theHintShowsFor4sThenFadesOver300Ms() {
		now[0] += 500;
		assertEquals(1F, toolbar.hintAlpha(false), "the first frame: shown");
		now[0] += 3_999;
		assertEquals(1F, toolbar.hintAlpha(false), "3.999 s");
		now[0] += 1;
		assertEquals(1F, toolbar.hintAlpha(false), "4 s: the fade starts");
		now[0] += 150;
		assertEquals(1F - 0.875F, toolbar.hintAlpha(false), 1e-4, "4.15 s: ease-out cubic halfway, 1 - 0.5³");
		now[0] += 150;
		assertEquals(0F, toolbar.hintAlpha(false), "4.3 s: gone");
		now[0] += 10_000;
		assertEquals(0F, toolbar.hintAlpha(false), "and stays gone");
	}

	@Test
	void theFirstDragNudgeOrScaleStartsTheFade() {
		toolbar.hintAlpha(false);
		now[0] += 1_000;
		toolbar.acted();
		assertEquals(1F, toolbar.hintAlpha(false), "at the drag: still shown");
		now[0] += 150;
		float half = toolbar.hintAlpha(false);
		assertTrue(half > 0F && half < 1F, "150 ms later: fading, " + half);
		now[0] += 150;
		assertEquals(0F, toolbar.hintAlpha(false), "300 ms later: gone");
		now[0] += 10_000;
		toolbar.acted();
		assertEquals(0F, toolbar.hintAlpha(false), "a later one changes nothing");
	}

	@Test
	void restingOnTheCardBringsItBackOver300Ms() {
		toolbar.hintAlpha(false);
		now[0] += 5_000;
		assertEquals(0F, toolbar.hintAlpha(false), "gone");
		assertEquals(0F, toolbar.hintAlpha(true), "the pointer reaches the card");
		now[0] += 150;
		float rising = toolbar.hintAlpha(true);
		assertEquals(0.875F, rising, 1e-4, "150 ms on the card");
		now[0] += 150;
		assertEquals(1F, toolbar.hintAlpha(true), "300 ms on the card: shown");
		now[0] += 5_000;
		assertEquals(1F, toolbar.hintAlpha(true), "and stays while it rests there");
		assertEquals(1F, toolbar.hintAlpha(false), "the pointer leaves");
		now[0] += 300;
		assertEquals(0F, toolbar.hintAlpha(false), "300 ms later: gone again");
	}

	@Test
	void theCardFadesTo30PercentDuringADragOverIt() {
		assertEquals(1F, toolbar.cardAlpha(false), "no drag");
		assertEquals(1F, toolbar.cardAlpha(true), "a drag reaches the card");
		now[0] += 75;
		assertEquals(1F - 0.7F * 0.875F, toolbar.cardAlpha(true), 1e-4, "75 ms");
		now[0] += 75;
		assertEquals(HudToolbar.CARD_DIMMED, toolbar.cardAlpha(true), 1e-6, "150 ms: 30 %");
		assertEquals(0.3F, HudToolbar.CARD_DIMMED, 1e-6);
		assertEquals(HudToolbar.CARD_DIMMED, toolbar.cardAlpha(false), 1e-6, "the drag ends");
		now[0] += 150;
		assertEquals(1F, toolbar.cardAlpha(false), "150 ms later: back");
	}

	@Test
	void withAnimationsOffEveryFadeIsInstant() {
		motion[0] = false;
		assertEquals(1F, toolbar.hintAlpha(false), "the first frame");
		toolbar.acted();
		assertEquals(0F, toolbar.hintAlpha(false), "the first drag: gone at once");
		assertEquals(1F, toolbar.hintAlpha(true), "on the card: back at once");
		assertEquals(0F, toolbar.hintAlpha(false), "off it: gone at once");
		assertEquals(HudToolbar.CARD_DIMMED, toolbar.cardAlpha(true), 1e-6, "a drag over the card: 30 % at once");
		assertEquals(1F, toolbar.cardAlpha(false), "and back at once");
	}

	/** EC-HUD-11 (R63): the top place while it is free, also coming back from the lower place. */
	@Test
	void theCardTakesTheTopWhileItIsFree() {
		assertFalse(HudToolbar.lowerPlace(false, false, false, true), "nothing under either place");
		assertFalse(HudToolbar.lowerPlace(false, true, false, true), "something under the lower place only");
		assertFalse(HudToolbar.lowerPlace(false, false, true, true), "back to the top once it is free");
	}

	/** EC-HUD-11 (R63): an element under the top place and none under the lower one moves the card down. */
	@Test
	void anElementUnderTheTopMovesTheCardDown() {
		assertTrue(HudToolbar.lowerPlace(true, false, false, true), "from the top");
		assertTrue(HudToolbar.lowerPlace(true, false, true, true), "and it stays there");
	}

	/** EC-HUD-11 (R63): with both places taken the card stays where it is, and a window too short keeps it at the top. */
	@Test
	void withBothTakenTheCardStaysAndAShortWindowKeepsTheTop() {
		assertFalse(HudToolbar.lowerPlace(true, true, false, true), "both taken, at the top: stays at the top");
		assertTrue(HudToolbar.lowerPlace(true, true, true, true), "both taken, below: stays below");
		assertFalse(HudToolbar.lowerPlace(true, false, false, false), "too short: the top");
		assertFalse(HudToolbar.lowerPlace(true, false, true, false), "too short now: back to the top");
	}

	/** EC-HUD-11 (R63): the lower place's top edge, with its bottom 52 GUI px above the window's bottom edge. */
	@Test
	void theLowerPlaceEnds52PxAboveTheBottom() {
		assertEquals(52, HudToolbar.LOWER_CLEAR);
		assertEquals(240 - 52 - 46, HudToolbar.lowerTop(240, 46));
		assertEquals(384 - 52 - 46, HudToolbar.lowerTop(384, 46));
	}

	/**
	 * EC-HUD-11 (R63, review fix): the lower place counts only while the card and its hint panel above it clear the top place,
	 * so the hint never covers the element the card moved away from. 854 x 480 at GUI scale 3 is 160 GUI px high: a 44 px card
	 * at y 64 with its 34 px hint above would reach the top place's bottom at y 50.
	 */
	@Test
	void theLowerPlaceNeedsRoomForTheHintAboveIt() {
		assertTrue(HudToolbar.lowerFits(444, 34, 50), "1920 x 1080 at GUI scale 2");
		assertFalse(HudToolbar.lowerFits(64, 34, 50), "854 x 480 at GUI scale 3");
		assertTrue(HudToolbar.lowerFits(84, 34, 50), "the hint just touching the top place's bottom edge");
		assertFalse(HudToolbar.lowerFits(83, 34, 50), "one pixel into it");
	}

	@Test
	void resetAllAsksForASecondClickWithin3s() {
		assertFalse(toolbar.confirming(), "idle");
		assertFalse(toolbar.resetAllClicked(), "the first click does not reset");
		assertTrue(toolbar.confirming(), "it asks to confirm");
		now[0] += 2_999;
		assertTrue(toolbar.confirming(), "2.999 s: still asking");
		assertTrue(toolbar.resetAllClicked(), "a second click within 3 s resets");
		assertFalse(toolbar.confirming(), "and it is back");
		assertFalse(toolbar.resetAllClicked(), "the next click asks again");
		now[0] += 3_000;
		assertFalse(toolbar.confirming(), "3 s later: back");
		assertFalse(toolbar.resetAllClicked(), "so one click does not reset");
		assertTrue(toolbar.confirming(), "it asks again");
	}
}
