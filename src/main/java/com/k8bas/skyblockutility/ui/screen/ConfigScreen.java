package com.k8bas.skyblockutility.ui.screen;

import com.k8bas.skyblockutility.K8basSkyblockUtilityClient;
import com.k8bas.skyblockutility.config.ConfigManager;
import com.k8bas.skyblockutility.module.Module;
import com.k8bas.skyblockutility.module.ModuleManager;
import com.k8bas.skyblockutility.settings.OptionCatalog;
import com.k8bas.skyblockutility.ui.notice.Notice;
import com.k8bas.skyblockutility.ui.notice.Notices;
import com.k8bas.skyblockutility.ui.option.ActionOption;
import com.k8bas.skyblockutility.ui.option.Card;
import com.k8bas.skyblockutility.ui.option.Category;
import com.k8bas.skyblockutility.ui.option.Checklist;
import com.k8bas.skyblockutility.ui.option.Choice;
import com.k8bas.skyblockutility.ui.option.DatabaseOption;
import com.k8bas.skyblockutility.ui.option.ColorOption;
import com.k8bas.skyblockutility.ui.option.InfoOption;
import com.k8bas.skyblockutility.ui.option.IntSlider;
import com.k8bas.skyblockutility.ui.option.Keybind;
import com.k8bas.skyblockutility.ui.option.Option;
import com.k8bas.skyblockutility.ui.option.RuleGroup;
import com.k8bas.skyblockutility.ui.option.SearchIndex;
import com.k8bas.skyblockutility.ui.option.TextOption;
import com.k8bas.skyblockutility.ui.option.Toggle;
import com.k8bas.skyblockutility.ui.render.Clip;
import com.k8bas.skyblockutility.ui.render.ColorMath;
import com.k8bas.skyblockutility.ui.render.Corners;
import com.k8bas.skyblockutility.ui.render.Ellipsis;
import com.k8bas.skyblockutility.ui.render.IconShapes;
import com.k8bas.skyblockutility.ui.render.Shapes;
import com.k8bas.skyblockutility.ui.render.Theme;
import com.k8bas.skyblockutility.ui.render.UiClock;
import com.k8bas.skyblockutility.ui.render.TooltipLayout;
import com.k8bas.skyblockutility.ui.render.UiSound;
import com.k8bas.skyblockutility.ui.render.UiText;
import com.k8bas.skyblockutility.ui.render.UiTime;
import com.k8bas.skyblockutility.ui.widget.Button;
import com.k8bas.skyblockutility.ui.widget.EdgeFade;
import com.k8bas.skyblockutility.ui.widget.ScrollbarPainter;
import com.k8bas.skyblockutility.ui.widget.ColorSwatch;
import com.k8bas.skyblockutility.ui.widget.Dropdown;
import com.k8bas.skyblockutility.ui.widget.GameClipboard;
import com.k8bas.skyblockutility.ui.widget.KeyMappingTarget;
import com.k8bas.skyblockutility.ui.widget.KeybindButton;
import com.k8bas.skyblockutility.ui.widget.Overlay;
import com.k8bas.skyblockutility.ui.widget.SavesOnClose;
import com.k8bas.skyblockutility.ui.widget.ShortcutKeys;
import com.k8bas.skyblockutility.ui.widget.ScrollArea;
import com.k8bas.skyblockutility.ui.widget.Slider;
import com.k8bas.skyblockutility.ui.widget.SliderModel;
import com.k8bas.skyblockutility.ui.widget.TextEditModel;
import com.k8bas.skyblockutility.ui.widget.TextField;
import com.k8bas.skyblockutility.ui.widget.ToggleSwitch;
import com.k8bas.skyblockutility.ui.widget.FocusCycle;
import com.k8bas.skyblockutility.ui.widget.NavKey;
import com.k8bas.skyblockutility.ui.widget.VirtualList;
import com.k8bas.skyblockutility.ui.widget.Widget;
import com.k8bas.skyblockutility.ui.widget.WidgetScreen;
import com.k8bas.skyblockutility.util.RuntimeVersions;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The settings screen (T2.4a, REQ-UI-01): one centred panel over the dimmed game, with a header (name,
 * version, search box, accent line), a sidebar of categories with counts, and the selected category's
 * cards under section headers. The sidebar and the content scroll separately (EC-UI-12). Everything is
 * laid out each frame by {@link ConfigLayout}; the selected category, each category's scroll and the
 * widgets' state survive a resize or GUI-scale change (EC-UI-01). Changes apply at once; the file is
 * written on discrete commits and once when the screen closes, by any route (REQ-UI-15). Opened by
 * `/ksu`, the "Open settings" key and Mod Menu; closing returns to the screen it was opened from.
 */
public final class ConfigScreen extends WidgetScreen implements SavesOnClose {
	public static final String NAME = "K8bas Skyblock Utility";
	/** Where an empty rule list's rules would start (REQ-UI-54). */
	static final String EMPTY_RULES = "No rules yet. Use \"Add from database\" above.";
	/** The no-hit view's button (REQ-UI-54). */
	static final String CLEAR_SEARCH = "Clear search";
	/** The no-hit view's search glass, in GUI px. */
	static final int NO_HIT_ICON = 24;
	/** The no-hit view from the content's top, in GUI px: the glass, the line under it, the button under that. */
	static final int NO_HIT_ICON_Y = 24;
	static final int NO_HIT_TEXT_Y = NO_HIT_ICON_Y + NO_HIT_ICON + 10;
	static final int NO_HIT_BUTTON_Y = NO_HIT_TEXT_Y + 18;
	private static final int CLEAR_WIDTH = 90;

	private final Screen parent;
	private final List<Card> cards;
	private final List<Category> categories;
	/** Built anew for each query, so rules added, renamed or deleted are found as they are (REQ-UI-09). */
	private SearchIndex index;
	/** Rules opened by a click, by id; kept while the screen is open. */
	private final Set<String> openRules = new HashSet<>();
	/** Rules the search opened and a click closed again, until the query changes. */
	private final Set<String> closedInSearch = new HashSet<>();
	/** The page's widgets as last put into the screen's list. */
	private List<Widget> pageWidgets = List.of();
	/** A rule was renamed, added or deleted: the badges and hits are recounted at the next layout. */
	private boolean viewStale;
	/** A rule's Remove acts once per double click: the next rule's Remove slides under the cursor (R31). */
	private final RepeatGuard actionGuard = new RepeatGuard(500, UiClock.MILLIS);
	private final Map<Category, ConfigPage> pages = new EnumMap<>(Category.class);
	private final Map<Category, Integer> scrolls = new EnumMap<>(Category.class);
	private final String version;
	private final ScrollArea scrollArea = new ScrollArea();
	/** Writes on discrete commits and once on close; modules rebuild once on close (REQ-UI-15). */
	private final SaveSession session = new SaveSession(() -> ModuleManager.modules().forEach(Module::onSettingsClosed), ConfigManager::save);
	private final VirtualList tabs;
	private final TextField search;
	private final ClearButton clear;
	/** Under "No settings found": empties the query and keeps the search box focused (REQ-UI-54). */
	private final Button clearSearch;
	/** What the current query shows: the categories, badges and options (REQ-UI-08). */
	private SearchView view;
	private Category selected;
	private ConfigPage page;
	private ConfigLayout.Frame frame;
	/** A category's remembered scroll, applied once its page height is known. */
	private int pendingScroll = -1;
	/** The open scale and the category slide-and-fade (REQ-UI-18, T2.9). */
	private final ConfigMotion motion;
	/** Where the selected tab's highlight is, sliding on a switch (REQ-UI-45). */
	private final TabIndicator tabIndicator;
	/** How far each rule card and checklist is open, easing as it opens and closes (REQ-UI-52, REQ-UI-61). */
	private final RuleMotion ruleMotion;
	/** Which checklists are open, on the rule cards' motion (REQ-UI-61). */
	private final ChecklistStates checklists;
	private int plainBackground;
	/** The scroll the page was laid out at this frame: the real scroll less the slide, so text and cards move together. */
	private int pageScroll;
	/** A page control a key reached, scrolled into view in the next layout (T2.9b). */
	private Widget revealRow;

	public ConfigScreen(Screen parent) {
		this(parent, OptionCatalog.live());
	}

	/** Opened with {@code search} in the search box, as `/ksu <text>` does (REQ-UI-10). */
	public ConfigScreen(Screen parent, String search) {
		this(parent);
		if (!search.isBlank()) {
			this.search.model().setText(search.strip());
			applyQuery(this.search.model().text());
			// The category the search picked is the first page: it comes with the open, without a slide.
			motion.finish();
		}
	}

	ConfigScreen(Screen parent, List<Card> cards) {
		this(parent, cards, UiClock.GAME);
	}

	/**
	 * On a UI clock source of its own (REQ-UI-39), so a gametest can step through its animations (T2.9): the open and
	 * category motion, and every animated value of the screen, which draws and takes input on it.
	 */
	ConfigScreen(Screen parent, List<Card> cards, UiTime time) {
		super(Component.literal(NAME));
		setTime(time);
		this.motion = new ConfigMotion(time::millis, time::motion);
		this.tabIndicator = new TabIndicator(time);
		this.ruleMotion = new RuleMotion(time);
		this.checklists = new ChecklistStates(ruleMotion);
		this.parent = parent;
		this.cards = cards;
		this.categories = ConfigLayout.categories(cards);
		this.index = SearchIndex.of(cards);
		this.view = SearchView.of(index, categories, "", categories.get(0));
		this.version = RuntimeVersions.mod(K8basSkyblockUtilityClient.MOD_ID);
		add(scrollArea);
		tabs = add(new VirtualList(ConfigLayout.TAB + ConfigLayout.TAB_GAP, () -> view.categories().size(), this::drawTab, row -> {
			UiSound.click();
			// A keystroke may have shortened the list since the last frame.
			if (row < view.categories().size()) {
				select(view.categories().get(row));
			}
		}));
		search = add(TextField.of(new TextEditModel(SearchIndex.MAX_QUERY_LENGTH, GameClipboard.INSTANCE), "Search settings", this::applyQuery));
		// REQ-UI-32: the kit's search glass at the box's left end.
		search.leftIcon(IconShapes.Icon.SEARCH);
		search.reserveRight(ClearButton.SIZE);
		// One keyboard stop for the sidebar: Up/Down/Home/End pick the category at once, the query stays (T2.9b).
		tabs.setKeys(this::tabKey);
		tabs.setFocusRow(() -> view.categories().indexOf(selected));
		tabs.setUnderlay(this::drawTabIndicator);
		tabs.setEdgeFade(Theme.SIDEBAR);
		clear = add(new ClearButton(() -> !search.model().text().isEmpty(), () -> {
			UiSound.click();
			search.model().setText("");
			applyQuery("");
			focus(search);
		}));
		clearSearch = add(new Button(CLEAR_SEARCH, Button.Style.NORMAL, () -> {
			search.model().setText("");
			applyQuery("");
			focus(search);
		}, UiSound::click));
		show(view.selected(), false);
	}

	/** Shows a category, keeping the scroll each one had; the query stays (REQ-UI-08). */
	public void select(Category category) {
		show(category, false);
	}

	/** Filters by what is typed in the search box; the shown category moves to the first with a hit when it has none. */
	private void applyQuery(String typed) {
		index = SearchIndex.of(cards);
		view = SearchView.of(index, categories, typed, selected);
		closedInSearch.clear();
		checklists.queryChanged();
		viewStale = false;
		if (view.selected() != selected) {
			// Switched by the search itself: the box keeps the keyboard.
			show(view.selected(), true);
		}
		scrollTo(0);
	}

	/**
	 * Recounts the badges and hits for the same query after a rule changed (renamed, added, deleted),
	 * keeping the scroll and the rules closed by hand; with no hit left in the shown category it moves on.
	 */
	private void refreshView() {
		viewStale = false;
		index = SearchIndex.of(cards);
		view = SearchView.of(index, categories, search.model().text(), selected);
		if (view.selected() != selected) {
			show(view.selected(), true);
		}
	}

	/** The query typed, as the search sees it (trimmed, lower case). */
	String query() {
		return view.result().query();
	}

	SearchView view() {
		return view;
	}

	private void show(Category category, boolean keepFocus) {
		if (category == selected || !categories.contains(category)) {
			return;
		}
		// A list still fading out belongs to the page that goes (REQ-UI-55).
		dropClosing();
		if (!keepFocus) {
			focus(null);
		}
		Category previous = selected;
		// The selected tab's highlight slides to the new one from the old one's place in the tabs shown now (a search may have
		// moved it); the first, or after the old one left the tabs, it is there at once (REQ-UI-45).
		int tab = view.categories().indexOf(category);
		int from = previous == null ? -1 : view.categories().indexOf(previous);
		if (from < 0) {
			tabIndicator.jumpTo(tab);
		} else {
			if (tabIndicator.target() != from) {
				tabIndicator.jumpTo(from);
			}
			tabIndicator.slideTo(tab);
		}
		// A control of the page being left loses the keyboard focus; the sidebar and the search box keep it.
		Widget focused = navFocus();
		if (focused != null && focused != tabs && focused != search) {
			clearNavFocus();
		}
		if (page != null) {
			// A category shown and left before a frame was drawn keeps the scroll it came with.
			scrolls.put(selected, pendingScroll >= 0 ? pendingScroll : scrollArea.target());
			widgets().removeAll(pageWidgets);
		}
		selected = category;
		page = pages.computeIfAbsent(category, shown -> new ConfigPage(shown, cards, this::control, this::toggleRule, this::query, UiSound::click));
		// Over the scroll area, under the sidebar and the search box.
		pageWidgets = List.copyOf(page.widgets());
		widgets().addAll(1, pageWidgets);
		pendingScroll = scrolls.getOrDefault(category, 0);
		// Every switch (a tab, select, a search) slides and fades the new page in; the first page comes with the open.
		if (previous != null) {
			motion.switchCategory(categories.indexOf(previous), categories.indexOf(category));
		}
	}

	/**
	 * Scrolls the shown category to {@code y} (page pixels), held to its height at the next layout. Use
	 * this rather than the scroll area right after {@link #select}: until the new page is laid out, the
	 * scroll area still has the old page's height.
	 */
	public void scrollTo(int y) {
		pendingScroll = Math.max(0, y);
	}

	/**
	 * Opens or closes a rule card, easing it there (REQ-UI-52); while searching, a matching rule starts open (REQ-UI-09), at
	 * once.
	 */
	void toggleRule(RuleGroup rule) {
		UiSound.click();
		Set<String> set = view.filtering() ? closedInSearch : openRules;
		if (!set.remove(rule.id())) {
			set.add(rule.id());
		}
		ruleMotion.toggled(rule.id(), filter.expanded(rule));
	}

	/** Opens or closes a checklist under its card, easing it there as a rule card (REQ-UI-61, REQ-UI-52). */
	void toggleChecklist(Checklist list) {
		checklists.toggle(list, view.filtering(), query());
	}

	private final ConfigLayout.Filter filter = new ConfigLayout.Filter() {
		@Override
		public boolean shows(Option option) {
			return !view.nothingFound() && view.shows(option);
		}

		@Override
		public boolean shows(RuleGroup rule) {
			return !view.nothingFound() && view.shows(rule);
		}

		@Override
		public boolean expanded(RuleGroup rule) {
			return view.filtering() ? !closedInSearch.contains(rule.id()) : openRules.contains(rule.id());
		}

		@Override
		public float reveal(RuleGroup rule) {
			return ruleMotion.reveal(rule.id(), expanded(rule));
		}

		@Override
		public boolean expanded(Checklist list) {
			return checklists.expanded(list, view.filtering(), query());
		}

		@Override
		public float reveal(Checklist list) {
			return checklists.reveal(list, view.filtering(), query());
		}

		@Override
		public boolean searching() {
			return view.filtering();
		}
	};

	public Category selected() {
		return selected;
	}

	List<Category> categories() {
		return categories;
	}

	ConfigLayout.Frame frame() {
		return frame;
	}

	ConfigPage page() {
		return page;
	}

	ScrollArea scrollArea() {
		return scrollArea;
	}

	VirtualList tabs() {
		return tabs;
	}

	TextField search() {
		return search;
	}

	/** The tooltip drawn in the last frame, or null, for tests. */
	TooltipLayout.Box tooltipShown() {
		return lastTooltip();
	}

	/** Every widget on screen now, for tests. */
	List<Widget> allWidgets() {
		return List.copyOf(widgets());
	}

	@Override
	protected void layout() {
		if (viewStale) {
			refreshView();
		}
		// After the view: a switch it made starts on this frame, the first that draws the new page.
		motion.frame();
		frame = ConfigLayout.frame(width, height);
		ConfigLayout.Rect sidebar = frame.sidebar();
		tabs.setBounds(sidebar.x() + 6, sidebar.y() + 8, Math.max(0, sidebar.w() - 12), Math.max(0, sidebar.h() - 12));
		ConfigLayout.Rect box = frame.search();
		search.setBounds(box.x(), box.y(), box.w(), box.h());
		clear.setBounds(box.right() - ClearButton.SIZE - 2, box.y() + (box.h() - ClearButton.SIZE) / 2, ClearButton.SIZE, ClearButton.SIZE);
		// REQ-UI-54: the no-hit view's button, under its line; away (no size) while anything is found.
		ConfigLayout.Rect area = frame.content();
		if (view.nothingFound() && area.h() >= NO_HIT_BUTTON_Y + 18 + ConfigLayout.PAD) {
			clearSearch.setBounds(area.x() + (area.w() - CLEAR_WIDTH) / 2, area.y() + NO_HIT_BUTTON_Y, CLEAR_WIDTH, 18);
		} else {
			clearSearch.setBounds(0, 0, 0, 0);
		}
		ConfigLayout.Rect content = frame.content();
		scrollArea.setBounds(content.x(), content.y(), content.w(), content.h());
		// The content's bottom right corner is the panel's: its scrollbar ends clear of the rounding.
		scrollArea.setTrackInset(Shapes.RADIUS_PANEL / 2);
		// Before the scroll is read: a new GUI scale puts it on its target for the whole frame (EC-UI-18).
		scrollArea.setScale(Shapes.guiScale());
		// The slide moves the page, not the scroll: its widgets are laid out where they are drawn, so clicks meet them (AC-UI-03).
		int slide = motion.slideOffset();
		int scroll = scrollArea.scroll();
		ConfigLayout.Page laidOut = page.layout(frame, scroll - slide, font::width, filter);
		scrollArea.setContentHeight(laidOut.height());
		if (pendingScroll >= 0) {
			scrollArea.setScroll(pendingScroll);
			pendingScroll = -1;
		}
		// A control a key reached comes into view, with its section title for a card's first option (T2.9b).
		if (revealRow != null) {
			ConfigLayout.Row row = page.rowOf(revealRow);
			revealRow = null;
			if (row != null) {
				int[] span = ConfigLayout.revealSpan(laidOut, row);
				scrollArea.ensureVisible(span[0], span[1]);
				// A list the key opened needs its box in view this frame, or it closes unanchored: no glide under an overlay.
				if (overlay() != null) {
					scrollArea.setScroll(scrollArea.target());
				}
			}
		}
		if (scrollArea.scroll() != scroll) {
			page.layout(frame, scrollArea.scroll() - slide, font::width, filter);
		}
		pageScroll = scrollArea.scroll() - slide;
		syncPageWidgets();
	}

	/**
	 * Puts the page's widgets, which change as rules open, close, come and go, into the screen's list
	 * (over the scroll area, under the sidebar and the search box). A field that left the page gives up
	 * the keyboard.
	 */
	private void syncPageWidgets() {
		if (pageWidgets.equals(page.widgets())) {
			return;
		}
		widgets().removeAll(pageWidgets);
		pageWidgets = List.copyOf(page.widgets());
		widgets().addAll(1, pageWidgets);
		if (keyboardFocus() != null && !widgets().contains(keyboardFocus())) {
			focus(null);
		}
		// A focused control that went (a removed rule, a field filtered away): the next one still there takes the focus.
		repairNavFocus();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (plainBackground != 0) {
			graphics.fill(0, 0, width, height, plainBackground);
			return;
		}
		// The game stays visible around the panel, only dimmed.
		extractDimmedGame(graphics, partialTick);
	}

	/** The cards this screen shows (for gametests: the Updates card's values and buttons as drawn). */
	public List<Card> cardsForTests() {
		return cards;
	}

	/** For gametests: one colour behind the panel instead of the dimmed game, so its shadow can be read; 0 for the game. */
	void plainBackgroundForTests(int argb) {
		plainBackground = argb;
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		ConfigLayout.Rect panel = frame.panel();
		ConfigLayout.Rect header = frame.header();
		ConfigLayout.Rect sidebar = frame.sidebar();
		// Its soft shadow first, under it: the only thing drawn outside it (REQ-UI-41, REQ-UI-02).
		Shapes.shadow(graphics, panel.x(), panel.y(), panel.w(), panel.h(), Shapes.RADIUS_PANEL);
		// One corner scale (REQ-UI-40): the panel rounded; its header follows the top corners, the sidebar the bottom left one.
		Shapes.roundedRect(graphics, panel.x(), panel.y(), panel.w(), panel.h(), Shapes.RADIUS_PANEL, Theme.PANEL);
		Shapes.roundedRect(graphics, header.x(), header.y(), header.w(), header.h(), Shapes.RADIUS_PANEL, Corners.TOP_LEFT | Corners.TOP_RIGHT,
				Theme.HEADER);
		graphics.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), theme.accent());
		Shapes.roundedRect(graphics, sidebar.x(), sidebar.y(), sidebar.w(), sidebar.h(), Shapes.RADIUS_PANEL, Corners.BOTTOM_LEFT, Theme.SIDEBAR);
		drawHeaderText(graphics, header);
		drawPageText(graphics, theme, mouseX, mouseY);
	}

	private void drawHeaderText(GuiGraphicsExtractor graphics, ConfigLayout.Rect header) {
		int textY = header.y() + (header.h() - font.lineHeight) / 2 + 1;
		int x = header.x() + ConfigLayout.PAD;
		int room = frame.search().x() - 8 - x;
		String name = Ellipsis.fit(NAME, room, font::width);
		UiText.draw(graphics, font, name, x, textY, Theme.TEXT_PRIMARY);
		int versionX = x + font.width(name) + 6;
		String shownVersion = Ellipsis.fit("v" + version, frame.search().x() - 8 - versionX, font::width);
		if (name.equals(NAME) && !shownVersion.isEmpty()) {
			UiText.draw(graphics, font, shownVersion, versionX, textY, Theme.TEXT_SECONDARY);
		}
	}

	/**
	 * The category heading and the section headers, scrolled with the cards and clipped to the content.
	 * A heading whose description was cut shows it whole on hover.
	 */
	private void drawPageText(GuiGraphicsExtractor graphics, Theme theme, int mouseX, int mouseY) {
		ConfigLayout.Rect content = frame.content();
		try (Clip clip = Clip.push(graphics, content.x(), content.y(), content.w(), content.h())) {
			if (!clip.visible()) {
				return;
			}
			// With the page's widgets, the slide's fraction on the physical-pixel grid (REQ-UI-34).
			graphics.pose().pushMatrix();
			try {
				graphics.pose().translate(0F, pageShift());
				drawPageRows(graphics, theme, mouseX, mouseY, content);
			} finally {
				graphics.pose().popMatrix();
			}
		}
	}

	private void drawPageRows(GuiGraphicsExtractor graphics, Theme theme, int mouseX, int mouseY, ConfigLayout.Rect content) {
		int scroll = pageScroll;
		if (view.nothingFound()) {
			// REQ-UI-54: the search glass over the line, and the button (a widget) under it.
			Shapes.icon(graphics, IconShapes.Icon.SEARCH, content.x() + (content.w() - NO_HIT_ICON) / 2, content.y() + NO_HIT_ICON_Y, NO_HIT_ICON,
					Theme.TEXT_SECONDARY);
			String message = Ellipsis.fit(view.message(), content.w() - 2 * ConfigLayout.PAD, font::width);
			UiText.centred(graphics, font, message, content.x() + content.w() / 2, content.y() + NO_HIT_TEXT_Y, Theme.TEXT_SECONDARY);
			return;
		}
		for (ConfigLayout.Row row : page.page().rows()) {
			ConfigLayout.Rect rect = ConfigLayout.row(frame, scroll, row);
			if (rect.bottom() < content.y() || rect.y() > content.bottom()) {
				continue;
			}
			if (row instanceof ConfigLayout.Heading heading) {
				UiText.draw(graphics, font, Ellipsis.fit(heading.category().displayName(), rect.w(), font::width), rect.x(), rect.y(),
						Theme.TEXT_PRIMARY);
				int lineY = rect.y() + 14;
				for (String line : heading.description()) {
					UiText.draw(graphics, font, line, rect.x(), lineY, Theme.TEXT_SECONDARY);
					lineY += 10;
				}
				if (heading.cut() && rect.contains(mouseX, mouseY) && content.contains(mouseX, mouseY)) {
					// Beside what shows of the heading: it may be scrolled partly under the header.
					int top = Math.max(rect.y(), content.y());
					int bottom = Math.min(rect.bottom(), content.bottom());
					showTooltip(heading.category().description(), rect.x(), top, rect.w(), Math.max(0, bottom - top));
				}
			} else if (row instanceof ConfigLayout.RuleProblem problem) {
				// Why the rule does nothing, in the fixed error colour (REQ-GLOW-10, REQ-UI-12); cut off at its card's eased
				// height while the card opens or closes (REQ-UI-52).
				int bottom = problem.clipBottom() == Integer.MAX_VALUE ? content.bottom() : Math.min(content.bottom(), content.y() + problem.clipBottom() - scroll);
				try (Clip ignored = Clip.push(graphics, content.x(), content.y(), content.w(), Math.max(0, bottom - content.y()))) {
					int lineY = rect.y() + 1;
					for (String line : problem.lines()) {
						UiText.draw(graphics, font, line, rect.x(), lineY, Theme.ERROR);
						lineY += 10;
					}
				}
			} else if (row instanceof ConfigLayout.RuleEmpty) {
				// REQ-UI-54: where the rules would start, outlined like a rule header, with how to add one.
				Shapes.roundedHairline(graphics, rect.x(), rect.y(), rect.w(), rect.h(), Shapes.RADIUS_CONTROL, Theme.SEPARATOR);
				String hint = Ellipsis.fit(EMPTY_RULES, rect.w() - 16, font::width);
				UiText.draw(graphics, font, hint, rect.x() + 8, rect.y() + (rect.h() - font.lineHeight) / 2 + 1, Theme.TEXT_SECONDARY);
			} else if (row instanceof ConfigLayout.Section section) {
				String title = Ellipsis.fit(section.card().title(), rect.w(), font::width);
				int textY = rect.y() + 8;
				UiText.draw(graphics, font, title, rect.x(), textY, theme.accent());
				int lineX = rect.x() + font.width(title) + 6;
				if (lineX < rect.right()) {
					Shapes.hairlineH(graphics, lineX, textY + 4, rect.right() - lineX, Theme.SEPARATOR);
				}
			}
		}
	}

	/**
	 * The selected tab's highlight and its 2 px accent bar, under the tabs: where the indicator is, sliding to a newly selected
	 * tab (REQ-UI-45), on the physical-pixel grid (REQ-UI-34). A search that moves the selected tab moves it at once.
	 */
	private void drawTabIndicator(GuiGraphicsExtractor graphics, int x, int firstRowTop, int rowWidth, int rowHeight) {
		int tab = view.categories().indexOf(selected);
		if (tab < 0) {
			return;
		}
		if (tab != tabIndicator.target()) {
			tabIndicator.jumpTo(tab);
		}
		Theme theme = Theme.current();
		float top = tabIndicator.drawnTop(firstRowTop, rowHeight, Shapes.guiScale());
		Shapes.roundedRect(graphics, x, top, rowWidth, ConfigLayout.TAB, Shapes.RADIUS_CONTROL, theme.accentBackground());
		Shapes.fill(graphics, x, top + 4, x + 2, top + ConfigLayout.TAB - 4, theme.accent());
	}

	private void drawTab(GuiGraphicsExtractor graphics, Font font, int row, int x, int y, int w, int h, float hover) {
		Category category = view.categories().get(row);
		boolean current = category == selected;
		Theme theme = Theme.current();
		int tabHeight = ConfigLayout.TAB;
		// The selected tab's highlight is the indicator's; another tab's hover eases in and out (REQ-UI-45), faded where the
		// sliding indicator passes over it, so the hover never covers it.
		float away = Math.min(1F, Math.abs(tabIndicator.position() - row));
		if (!current && hover * away > 0F) {
			Shapes.roundedRect(graphics, x, y, w, tabHeight, Shapes.RADIUS_CONTROL, ColorMath.withAlpha(Math.round(255 * hover * away), Theme.CARD_HOVER));
		}
		// The number of options, or of hits while searching (REQ-UI-08).
		String count = Integer.toString(view.badge(category));
		int badgeWidth = font.width(count) + 8;
		int badgeX = x + w - 6 - badgeWidth;
		Shapes.roundedRect(graphics, badgeX, y + 5, badgeWidth, tabHeight - 10, Shapes.RADIUS_CONTROL, current ? theme.accent() : Theme.CARD);
		UiText.centred(graphics, font, count, badgeX + badgeWidth / 2, y + (tabHeight - font.lineHeight) / 2 + 1,
				current ? theme.textOnAccent() : Theme.TEXT_SECONDARY);
		String label = Ellipsis.fit(category.displayName(), badgeX - 6 - (x + 10), font::width);
		UiText.draw(graphics, font, label, x + 10, y + (tabHeight - font.lineHeight) / 2 + 1, current ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY);
	}

	/** The control for an option, by its kind. */
	private Widget control(Option option) {
		return switch (option) {
			case Toggle toggle -> ToggleSwitch.of(toggle.binding());
			case IntSlider slider -> {
				SliderModel model = SliderModel.ofInt(slider.min(), slider.max(), slider.step());
				yield new Slider(model, () -> slider.binding().get(), value -> slider.binding().set((int) value), session::commit,
						value -> slider.format((int) value), UiSound::click);
			}
			case Choice<?> choice -> dropdown(choice);
			case Checklist list -> new ChecklistButton(list, () -> toggleChecklist(list), () -> filter.expanded(list), UiSound::click);
			case Keybind keybind -> keybindButton(keybind);
			// Save in the picker is a discrete commit (REQ-UI-15).
			case ColorOption colour -> new ColorSwatch(colour.binding(), colour.storesAlpha(), colour.text().title(), this, session::commit, UiSound::click);
			case TextOption text -> textField(text);
			// An action (a rule header's Remove) is a discrete commit too; its tooltip says what it does.
			case ActionOption action -> {
				Button button = new Button(action.buttonLabel(), action.destructive() ? Button.Style.DESTRUCTIVE : Button.Style.NORMAL,
						() -> {
							if (!actionGuard.allow()) {
								return;
							}
							action.action().run();
							viewStale = true;
							session.commit();
						}, UiSound::click);
				button.setTooltip(action.text().description());
				yield button;
			}
			case InfoOption info -> new InfoText(info.value(), info.wide());
			// The picker writes each add at once (a discrete commit) and the badges count the new rule.
			case DatabaseOption database -> new Button(database.buttonLabel(), Button.Style.NORMAL,
					() -> open(new DatabasePickerOverlay(database.database(), this, () -> {
						viewStale = true;
						session.commit();
					}, UiSound::click)), UiSound::click);
		};
	}

	/**
	 * Typing applies at once; the field shows the error colour while the option says so (REQ-UI-12). A
	 * stored text longer than the field's limit (a hand edit) is shown whole and kept: the limit grows to it.
	 */
	private TextField textField(TextOption option) {
		String stored = option.binding().get();
		TextEditModel model = new TextEditModel(Math.max(option.maxLength(), stored.length()), GameClipboard.INSTANCE);
		model.setText(stored);
		TextField field = TextField.of(model, option.placeholder(), value -> {
			option.binding().set(value);
			// A rule's label or pattern is searchable: recount the badges and hits.
			viewStale = true;
		});
		field.markInvalidWhen(option.invalid());
		return field;
	}

	private <E> Dropdown<E> dropdown(Choice<E> choice) {
		return new Dropdown<>(choice, this, UiSound::click);
	}

	private Widget keybindButton(Keybind keybind) {
		for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
			if (mapping.getName().equals(keybind.keyMappingName())) {
				return new KeybindButton(new KeyMappingTarget(mapping), KeyMappingTarget::allKeys, KeyMappingTarget::displayName, UiSound::click);
			}
		}
		// Not registered in this game: shown, but nothing to bind.
		Button missing = new Button("Unavailable", Button.Style.NORMAL, () -> { }, () -> { });
		missing.setEnabled(false);
		return missing;
	}

	/**
	 * Ctrl+F (Cmd+F on macOS) focuses the search box while nothing else has the keyboard (REQ-UI-08); not
	 * AltGr+F, which types a character on some layouts, and not while a slider is held, so a search cannot
	 * hide the control being dragged. The F is the layout's, as in 26.3's own shortcuts (R63).
	 */
	@Override
	public boolean keyPressed(KeyEvent event) {
		// On the screen's clock source, as in super, so the search box's caret starts on it too.
		UiTime previous = UiClock.enter(getTime());
		try {
			if (ShortcutKeys.of(event) == InputConstants.KEY_F && shortcutCtrl(event) && keyboardFocus() == null && overlay() == null && !pressHeld()) {
				focus(search);
				search.model().selectAll();
				return true;
			}
			return super.keyPressed(event);
		} finally {
			UiClock.leave(previous);
		}
	}

	@Override
	public void onClose() {
		// removed() writes the changes; the same happens when another screen replaces this one.
		minecraft.gui.setScreen(parent);
	}

	/** Shown, also again after a screen opened from it returns: the next way it goes saves once. */
	@Override
	public void added() {
		super.added();
		// Each time the screen shows (also back from the HUD editor), never on a resize.
		motion.open();
		session.open();
		// The settings file could not be read and was copied aside: say where, once (EC-UI-16).
		String backup = ConfigManager.takeBackupForScreen();
		if (backup != null) {
			Notices.post(new Notice("Settings file backed up", List.of("A copy is in the config folder:", backup)));
		}
	}

	@Override
	protected boolean keyboardNavigation() {
		return true;
	}

	/** The sidebar, the search box, then the page in reading order (REQ-UI-18, T2.9b). */
	@Override
	protected void collectFocusOrder(List<Widget> out) {
		if (!view.categories().isEmpty()) {
			out.add(tabs);
		}
		out.add(search);
		// REQ-UI-54: the no-hit view's button, the stop after the box while it shows.
		if (clearSearch.width() > 0) {
			out.add(clearSearch);
		}
		page.focusOrder(out);
	}

	@Override
	protected void revealFocus(Widget widget) {
		if (pageWidgets.contains(widget)) {
			revealRow = widget;
		}
	}

	/** The sidebar's keys: Up/Down a category, Home/End the first or last, picked at once. */
	private boolean tabKey(NavKey key) {
		List<Category> shown = view.categories();
		int current = shown.indexOf(selected);
		int target = FocusCycle.listStep(current, shown.size(), key);
		if (target < 0) {
			return false;
		}
		if (target != current) {
			UiSound.click();
			show(shown.get(target), true);
			tabs.ensureVisible(target);
		}
		return true;
	}

	@Override
	protected float contentScale() {
		return motion.scale();
	}

	/**
	 * How far the page is drawn below its whole-px layout this frame, under 1 GUI px, so clicks meet the layout (AC-UI-03): the
	 * category slide on the physical-pixel grid less the whole GUI px it is laid out at (REQ-UI-34), and the scroll's glide
	 * likewise (REQ-UI-35).
	 */
	private float pageShift() {
		int scale = Shapes.guiScale();
		return motion.slideDrawn(scale) + pageScroll - scrollArea.drawnScroll(scale);
	}

	@Override
	protected float drawShiftY(Widget widget) {
		float shift = pageShift();
		return shift != 0F && pageWidgets.contains(widget) ? shift : 0F;
	}

	/** A press during a glide stops it where the page was drawn (EC-UI-25), so the pressed control stays under the pointer. */
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		UiTime previous = UiClock.enter(getTime());
		try {
			scrollArea.stopGlide();
			scrollArea.endDrag();
			return super.mouseClicked(event, doubleClick);
		} finally {
			UiClock.leave(previous);
		}
	}

	/**
	 * The fade of a category switch: a veil in the panel colour over the content, clearing over 200 ms. The content
	 * lies on the opaque panel colour, so this looks the same as fading the content in, with no alpha on each widget.
	 */
	@Override
	protected void drawOverWidgets(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		// REQ-UI-56: the page fades into the panel at an edge with more beyond, clear of the scrollbar and the panel's corner.
		ConfigLayout.Rect area = frame.content();
		int fadeWidth = area.w() - Math.max(ScrollbarPainter.HIT_WIDTH, Shapes.RADIUS_PANEL);
		EdgeFade.draw(graphics, area.x(), area.y(), fadeWidth, area.h(), scrollArea.drawnScroll(Shapes.guiScale()), scrollArea.maxScroll(), Theme.PANEL);
		int veil = motion.veilAlpha();
		if (veil > 0) {
			ConfigLayout.Rect content = frame.content();
			// Its bottom right corner is the panel's: rounded with it (REQ-UI-40).
			Shapes.roundedRect(graphics, content.x(), content.y(), content.w(), content.h(), Shapes.RADIUS_PANEL, Corners.BOTTOM_RIGHT,
					ColorMath.withAlpha(veil, Theme.PANEL & 0xFFFFFF));
		}
	}

	/**
	 * An overlay (a dropdown's list, the colour picker) is drawn unscaled and in the settled layout, so the motion ends
	 * first. The rest of a slide goes into the scroll, so the page stays where it is drawn and the control that opened
	 * the overlay keeps its place (a list anchored to a box that moved could close at once).
	 */
	@Override
	public void open(Overlay overlay) {
		// A glide stops where the page was drawn, so the control that opened the overlay keeps its place.
		scrollArea.stopGlide();
		int slide = motion.slideOffset();
		motion.finish();
		// The rule cards too, so a list opened from a card under one that moves stays by its box.
		ruleMotion.settle();
		if (slide != 0 && page != null && frame != null) {
			scrollArea.setScroll(scrollArea.scroll() - slide);
			page.layout(frame, scrollArea.scroll(), font::width, filter);
			pageScroll = scrollArea.scroll();
		}
		super.open(overlay);
	}

	/** The no-hit view's button (REQ-UI-54), for tests. */
	Button clearSearchButton() {
		return clearSearch;
	}

	/** For gametests: the motion, to step through or check. */
	/** Puts the search box's text through the search, as typing does, for tests. */
	void applyQueryForTests() {
		applyQuery(search.model().text());
	}

	/** Where the selected tab's highlight is now, in tabs from the first, for tests. */
	float tabIndicatorPosition() {
		return tabIndicator.position();
	}

	ConfigMotion motion() {
		return motion;
	}

	/** Every way the screen goes (Esc, replaced by another screen, a disconnect) saves once (REQ-UI-15, EC-UI-02). */
	@Override
	public void removed() {
		super.removed();
		session.close();
	}

	/**
	 * Saves now, for a game that is shutting down with the screen open: the game flushes the config
	 * before it removes the screen (REQ-CFG-10). The removal that follows then writes nothing more.
	 */
	@Override
	public void saveBeforeShutdown() {
		session.close();
	}
}
