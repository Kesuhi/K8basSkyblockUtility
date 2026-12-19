package com.k8bas.skyblockutility.ui.screen;

import java.nio.file.Path;
import com.k8bas.skyblockutility.ui.render.Theme;
import com.k8bas.skyblockutility.ui.render.HairlineProbe;
import com.k8bas.skyblockutility.config.ConfigManager;
import com.k8bas.skyblockutility.highlight.HighlightRule;
import com.k8bas.skyblockutility.module.mobhighlighter.MobDatabaseEntry;
import com.k8bas.skyblockutility.module.mobhighlighter.MobRulesForTests;
import com.k8bas.skyblockutility.module.npcsearch.NpcDatabaseEntry;
import com.k8bas.skyblockutility.module.npcsearch.NpcRule;
import com.k8bas.skyblockutility.module.npcsearch.NpcRulesForTests;
import com.k8bas.skyblockutility.ui.option.Category;
import com.k8bas.skyblockutility.ui.option.RuleDatabase;
import com.k8bas.skyblockutility.ui.widget.PointerProbe;
import com.k8bas.skyblockutility.ui.widget.PointerShape;
import com.k8bas.skyblockutility.ui.widget.Widget;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * T2.5c, the database picker in a real client (the test client has no network, so the lists are
 * given to the databases directly):
 * <ul>
 *   <li>AC-UI-10 (in full): an entry added from the picker becomes a rule at once, is written at once
 *       and leaves the picker; Done closes it with no "Changes not saved" prompt; edits to it, a colour-only
 *       change of a second rule and the Remove of a third are in the file, and after a restart (the rules read
 *       back from the file) the entry is still gone from the picker;</li>
 *   <li>AC-UI-18 [C]: the NPC picker with 150 entries scrolls from start to end, in screenshots;</li>
 *   <li>EC-UI-08: when the fetch failed, the picker says the database is unavailable and offers nothing.</li>
 * </ul>
 */
public class DatabasePickerGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("k8bas-gametest");

	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1280, 960);
		List<HighlightRule> mobsBefore = context.computeOnClient(client -> MobRulesForTests.rules());
		List<NpcRule> npcsBefore = context.computeOnClient(client -> NpcRulesForTests.rules());
		RuleDatabase.State mobState = context.computeOnClient(client -> MobRulesForTests.databaseState());
		RuleDatabase.State npcState = context.computeOnClient(client -> NpcRulesForTests.databaseState());
		List<MobDatabaseEntry> mobEntries = context.computeOnClient(client -> MobRulesForTests.useDatabase(mobs(), RuleDatabase.State.READY));
		List<NpcDatabaseEntry> npcEntries = context.computeOnClient(client -> NpcRulesForTests.useDatabase(npcs(150), RuleDatabase.State.READY));
		try {
			context.runOnClient(client -> {
				client.options.guiScale().set(2);
				MobRulesForTests.use(List.of(RuleCardsGameTest.mob("keep", "Voidgloom", "Voidgloom", null, 0xFFAA00),
						RuleCardsGameTest.mob("drop", "Delete me", "Delete me", null, 0x00FF00)));
				NpcRulesForTests.use(List.of());
			});
			context.setScreen(() -> new ConfigScreen(null));
			context.waitForScreen(ConfigScreen.class);
			context.getInput().setCursorPos(2, 2);
			addFromThePicker(context);
			scrollSequence(context);
			unavailable(context);
		} finally {
			context.runOnClient(client -> {
				MobRulesForTests.useDatabase(mobEntries, mobState);
				NpcRulesForTests.useDatabase(npcEntries, npcState);
				MobRulesForTests.use(mobsBefore);
				NpcRulesForTests.use(npcsBefore);
				ConfigManager.save();
				ConfigManager.flush();
			});
			context.setScreen(() -> null);
			context.restoreDefaultGameOptions();
			context.getInput().resizeWindow(854, 480);
		}
	}

	/** AC-UI-10 in full. */
	private static void addFromThePicker(ClientGameTestContext context) {
		openPicker(context, Category.HIGHLIGHTS, "mob_highlighter.add_from_database");
		List<String> folders = context.computeOnClient(client -> picker(client).rows().stream().map(PickerRows.Row::label).toList());
		check(folders.equals(List.of("Dwarven Mines", "Hub", "The End")), "the islands, as closed folders: " + folders);
		Path folderShot = context.takeScreenshot("t2.5c-picker-folders");
		// AC-UI-34 [C] (T3.23): the picker panel's outline is a hairline, measured down from its top edge's middle.
		int[] panel = context.computeOnClient(client -> picker(client).panel());
		int pickerScale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		String line = HairlineProbe.check(HairlineProbe.read(folderShot), "the database picker's outline", pickerScale,
				(panel[0] + panel[2] / 2) * pickerScale, panel[1] * pickerScale, 0, 1, Theme.SEPARATOR);
		check(line.isEmpty(), line);
		// AC-UI-44 [C] (T3.33): the hand over a folder; the arrow over the settings under the modal picker.
		double[] folder = context.computeOnClient(client -> {
			Widget list = picker(client).list();
			return new double[] {list.x() + 20, list.y() + DatabasePickerOverlay.ROW_HEIGHT / 2.0};
		});
		PointerProbe.expect(context, folder[0], folder[1], PointerShape.HAND, "a picker folder");
		double[] under = context.computeOnClient(client -> ConfigScreenGameTest.controlOutsideTheOverlay(screen(client)));
		PointerProbe.expect(context, under[0], under[1], PointerShape.DEFAULT, "a settings control under the modal picker");
		int[] field = context.computeOnClient(client -> centreOf(picker(client).searchField()));
		click(context, field);
		context.getInput().typeChars("zeal");
		context.waitTicks(2);
		List<String> found = context.computeOnClient(client -> picker(client).rows().stream().map(PickerRows.Row::label).toList());
		check(found.equals(List.of("The End", "Special Zealot", "Zealot")), "\"zeal\" finds both Zealots in their open folder: " + found);
		context.takeScreenshot("t2.5c-picker-search");
		// AC-UI-44 [C]: the hand over an entry's Add button, the arrow over its name, the I-beam over the search box.
		int[] zealotAdd = addButton(context, "Zealot");
		PointerProbe.expect(context, zealotAdd[0], zealotAdd[1], PointerShape.HAND, "an entry's Add button");
		PointerProbe.expect(context, zealotAdd[0] - DatabasePickerOverlay.ADD_WIDTH - 20, zealotAdd[1], PointerShape.DEFAULT, "an entry's name");
		PointerProbe.expect(context, field[0], field[1], PointerShape.TEXT, "the picker's search box");
		int before = context.computeOnClient(client -> ConfigManager.saveRequests());
		click(context, addButton(context, "Zealot"));
		List<HighlightRule> rules = context.computeOnClient(client -> MobRulesForTests.rules());
		check(rules.size() == 3 && "zealot".equals(rules.get(2).sourceId) && "Zealot".equals(rules.get(2).label), "Add made the rule at once: " + rules);
		String added = rules.get(2).id;
		check(context.computeOnClient(client -> ConfigManager.saveRequests()) - before == 1, "and wrote it at once");
		context.waitTicks(2);
		List<String> after = context.computeOnClient(client -> picker(client).rows().stream().map(PickerRows.Row::label).toList());
		check(after.equals(List.of("The End", "Special Zealot")), "the added entry left the picker: " + after);
		int[] done = context.computeOnClient(client -> centreOf(picker(client).doneButton()));
		PointerProbe.expect(context, done[0], done[1], PointerShape.HAND, "the picker's Done button");
		click(context, done);
		check(context.computeOnClient(client -> screen(client).overlay()) == null, "Done closes the picker");
		check(context.computeOnClient(client -> client.gui.screen()) instanceof ConfigScreen, "with no prompt; the settings stay open");
		List<String> cards = context.computeOnClient(client -> screen(client).page().page().rows().stream()
				.filter(row -> row instanceof ConfigLayout.RuleHeader).map(row -> screen(client).page().header(((ConfigLayout.RuleHeader) row).rule()).title())
				.toList());
		check(cards.equals(List.of("Voidgloom", "Delete me", "Zealot")), "its card is in the list: " + cards);
		// AC-UI-44 [C]: the hand over a rule header and over its Remove button.
		int[] header = RuleCardsGameTest.headerPoint(context, "Zealot");
		PointerProbe.expect(context, header[0], header[1], PointerShape.HAND, "a rule header");
		int[] remove = RuleCardsGameTest.removeCentre(context, "mob_highlighter.rule.drop");
		PointerProbe.expect(context, remove[0], remove[1], PointerShape.HAND, "a rule's Remove button");

		// The added rule edited (its slim card: entity type and colour, R31), only the colour of the second changed,
		// the third removed with its header's button; then a restart.
		String rule = "mob_highlighter.rule.";
		RuleCardsGameTest.click(context, RuleCardsGameTest.headerPoint(context, "Zealot"));
		check(context.computeOnClient(client -> screen(client).page().page().rows().stream().noneMatch(row -> row instanceof ConfigLayout.OptionRow o
				&& (o.option().id().equals(rule + added + ".label") || o.option().id().equals(rule + added + ".pattern")))),
				"a rule from the database shows no label or pattern field (R31)");
		RuleCardsGameTest.replaceText(context, rule + added + ".type", "minecraft:enderman");
		RuleCardsGameTest.pickColour(context, rule + added + ".colour", "#00AAFF");
		RuleCardsGameTest.click(context, RuleCardsGameTest.headerPoint(context, "Voidgloom"));
		RuleCardsGameTest.pickColour(context, rule + "keep.colour", "#123456");
		RuleCardsGameTest.click(context, RuleCardsGameTest.removeCentre(context, rule + "drop"));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(!(context.computeOnClient(client -> client.gui.screen()) instanceof ConfigScreen), "Esc closed the settings");
		context.runOnClient(client -> ConfigManager.flush());
		List<HighlightRule> restarted = context.computeOnClient(client -> MobRulesForTests.useRulesFromFile());
		check(restarted.size() == 2, "the file holds the kept and the added rule: " + restarted.stream().map(r -> r.label).toList());
		HighlightRule keep = restarted.get(0);
		HighlightRule zealot = restarted.get(1);
		check("keep".equals(keep.id) && keep.color == 0x123456 && "Voidgloom".equals(keep.label) && "Voidgloom".equals(keep.namePattern),
				"only the colour of the second rule changed: " + keep.label + " " + Integer.toHexString(keep.color));
		check("zealot".equals(zealot.sourceId) && "Zealot".equals(zealot.label) && "minecraft:enderman".equals(zealot.entityTypeId)
				&& zealot.color == 0x00AAFF, "the added rule kept its edits and its source: " + zealot.label + " " + zealot.entityTypeId + " "
						+ Integer.toHexString(zealot.color) + " " + zealot.sourceId);
		context.setScreen(() -> new ConfigScreen(null));
		context.waitForScreen(ConfigScreen.class);
		openPicker(context, Category.HIGHLIGHTS, "mob_highlighter.add_from_database");
		click(context, context.computeOnClient(client -> centreOf(picker(client).searchField())));
		context.getInput().typeChars("zeal");
		context.waitTicks(2);
		List<String> reopened = context.computeOnClient(client -> picker(client).rows().stream().map(PickerRows.Row::label).toList());
		check(reopened.equals(List.of("The End", "Special Zealot")), "after the restart the added entry is still gone from the picker: " + reopened);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(client -> screen(client).overlay()) == null, "the picker is closed");
		LOGGER.info("database picker: folders {}, \"zeal\" found {}, Zealot added and written at once, gone from the picker; its edits, a "
				+ "colour-only change and a Remove survived a restart, and Zealot stayed out of the picker", folders, found);
	}

	/** The brightest pixel's r + g + b in the GUI box from (x0, y0) to (x1, y1) of a screenshot at GUI scale {@code scale}. */
	private static int brightest(java.awt.image.BufferedImage image, int x0, int y0, int x1, int y1, int scale) {
		int best = 0;
		for (int y = Math.max(0, y0 * scale); y < Math.min(image.getHeight(), y1 * scale); y++) {
			for (int x = Math.max(0, x0 * scale); x < Math.min(image.getWidth(), x1 * scale); x++) {
				int rgb = image.getRGB(x, y);
				best = Math.max(best, (rgb >> 16 & 0xFF) + (rgb >> 8 & 0xFF) + (rgb & 0xFF));
			}
		}
		return best;
	}

	/** AC-UI-18 [C]: the NPC picker scrolls from start to end. */
	private static void scrollSequence(ClientGameTestContext context) {
		openPicker(context, Category.WAYPOINTS, "npc_search.add_from_database");
		// Every folder open: a search that every entry matches.
		click(context, context.computeOnClient(client -> centreOf(picker(client).searchField())));
		context.getInput().typeChars("npc");
		context.waitTicks(2);
		int total = context.computeOnClient(client -> picker(client).rows().size());
		check(total > 150, "every folder and NPC: " + total + " rows");
		java.nio.file.Path start = context.takeScreenshot("t2.5c-npc-picker-start");
		// AC-UI-60 [C] (T3.49): at the top, more rows below: the bottom band's text is faded, dimmer than the middle rows'.
		int[] box = context.computeOnClient(client -> {
			Widget list = picker(client).list();
			return new int[] {list.x(), list.y(), list.x() + list.width() - 8, list.y() + list.height(), client.getWindow().getGuiScale()};
		});
		java.awt.image.BufferedImage image = com.k8bas.skyblockutility.ui.render.HairlineProbe.read(start);
		int bottomBand = brightest(image, box[0], box[3] - 6, box[2], box[3], box[4]);
		int middleRows = brightest(image, box[0], (box[1] + box[3]) / 2 - 27, box[2], (box[1] + box[3]) / 2 + 27, box[4]);
		check(bottomBand + 20 < middleRows, "the picker list fades at its bottom: " + bottomBand + " against " + middleRows + " in the middle");
		int[] middle = context.computeOnClient(client -> centreOf(picker(client).list()));
		int[] window = context.computeOnClient(client -> window(middle[0], middle[1]));
		context.getInput().setCursorPos(window[0], window[1]);
		context.waitTicks(2);
		int shots = 0;
		for (int notch = 0; notch < 200; notch++) {
			context.getInput().scroll(-1.0);
			context.waitTick();
			if (notch == 25) {
				context.takeScreenshot("t2.5c-npc-picker-middle");
				shots++;
			}
			boolean atEnd = context.computeOnClient(client -> picker(client).list().rows().scroll() == picker(client).list().rows().maxScroll());
			if (atEnd) {
				break;
			}
		}
		context.takeScreenshot("t2.5c-npc-picker-end");
		int last = context.computeOnClient(client -> picker(client).list().rows().visible().end() - 1);
		check(last == total - 1, "scrolled to the last row: " + last + " of " + (total - 1));
		// AC-UI-37 [C] (T3.27): its scrollbar idle (the pointer over the rows), then hovered, at GUI scales 1-4.
		for (int scale = 1; scale <= 4; scale++) {
			int s = scale;
			context.runOnClient(client -> client.options.guiScale().set(s));
			context.waitTicks(3);
			context.getInput().setCursorPos(window[0], window[1]);
			context.waitTicks(2);
			for (boolean hot : new boolean[] {false, true}) {
				int[] g = context.computeOnClient(client -> {
					var list = picker(client).list();
					var thumb = list.rows().thumb(list.height());
					return new int[] {list.x() + list.width(), list.y(), list.y() + list.height(), list.y() + thumb.offset(), thumb.length()};
				});
				if (hot) {
					int[] at = context.computeOnClient(client -> window(g[0] - 2, g[3] + g[4] / 2));
					context.getInput().setCursorPos(at[0], at[1]);
					context.waitTicks(2);
				}
				java.awt.image.BufferedImage shot = com.k8bas.skyblockutility.ui.render.HairlineProbe.read(
						context.takeScreenshot("t3.27-picker-" + (hot ? "hovered" : "idle") + "-scale-" + s));
				check(context.computeOnClient(client -> client.getWindow().getGuiScale()) == s, "GUI scale " + s + " applies");
				String problem = com.k8bas.skyblockutility.ui.widget.ScrollbarProbe.check(shot, "the picker's " + (hot ? "hovered" : "idle") + " scrollbar",
						s, g[0], g[1], g[2], g[3], g[4], hot);
				check(problem.isEmpty(), problem);
			}
		}
		context.runOnClient(client -> client.options.guiScale().set(2));
		context.waitTicks(3);
		int[] back = context.computeOnClient(client -> {
			int[] centre = centreOf(picker(client).list());
			return window(centre[0], centre[1]);
		});
		context.getInput().setCursorPos(back[0], back[1]);
		context.waitTicks(2);
		// The first Esc leaves the search field (REQ-UI-22), the second closes the picker.
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(client -> screen(client).overlay()) != null, "the first Esc only leaves the field");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(client -> screen(client).overlay()) == null, "the second closes the picker");
		LOGGER.info("database picker: {} NPC rows scrolled from start to end ({} screenshot in between)", total, shots);
	}

	/** EC-UI-08. */
	private static void unavailable(ClientGameTestContext context) {
		context.runOnClient(client -> MobRulesForTests.useDatabase(mobs(), RuleDatabase.State.UNAVAILABLE));
		openPicker(context, Category.HIGHLIGHTS, "mob_highlighter.add_from_database");
		String message = context.computeOnClient(client -> picker(client).message());
		check(message != null && message.contains("unavailable") && context.computeOnClient(client -> picker(client).rows().isEmpty()),
				"a failed fetch: the picker says so and offers nothing: " + message);
		context.takeScreenshot("t2.5c-picker-unavailable");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		LOGGER.info("database picker: a failed fetch shows \"{}\" and nothing to add", message);
	}

	private static void openPicker(ClientGameTestContext context, Category category, String optionId) {
		context.runOnClient(client -> screen(client).select(category));
		context.runOnClient(client -> screen(client).scrollTo(0));
		context.waitTicks(2);
		// Scrolled into view first; the button's place is read after the next layout.
		context.runOnClient(client -> {
			ConfigLayout.OptionRow row = optionRow(screen(client), optionId);
			screen(client).scrollArea().ensureVisible(row.y(), row.y() + row.height());
		});
		context.waitTicks(2);
		int[] button = context.computeOnClient(client -> centreOf(screen(client).page().control(optionRow(screen(client), optionId).option())));
		click(context, button);
		check(context.computeOnClient(client -> screen(client).overlay()) instanceof DatabasePickerOverlay, "the button opens the picker");
		context.waitTicks(2);
	}

	private static ConfigLayout.OptionRow optionRow(ConfigScreen screen, String optionId) {
		return screen.page().page().rows().stream().filter(r -> r instanceof ConfigLayout.OptionRow o && o.option().id().equals(optionId))
				.map(r -> (ConfigLayout.OptionRow) r).findFirst().orElseThrow(() -> new AssertionError("FAILED: no " + optionId));
	}

	/** The middle of an entry's Add button, in GUI pixels. */
	private static int[] addButton(ClientGameTestContext context, String name) {
		return context.computeOnClient(client -> {
			DatabasePickerOverlay picker = picker(client);
			List<PickerRows.Row> rows = picker.rows();
			for (int i = 0; i < rows.size(); i++) {
				if (rows.get(i).entry() != null && rows.get(i).label().equals(name)) {
					Widget list = picker.list();
					int[] add = DatabasePickerOverlay.addButton(list.width() - (picker.list().rows().overflows() ? com.k8bas.skyblockutility.ui.widget.ScrollbarPainter.HIT_WIDTH : 0), DatabasePickerOverlay.ROW_HEIGHT);
					return new int[] {list.x() + add[0] + add[2] / 2, list.y() + picker.list().rows().rowTop(i) + add[1] + add[3] / 2};
				}
			}
			throw new AssertionError("FAILED: no row " + name);
		});
	}

	private static List<MobDatabaseEntry> mobs() {
		List<MobDatabaseEntry> entries = new ArrayList<>();
		entries.add(mob("zealot", "Zealot", "The End", null));
		entries.add(mob("special_zealot", "Special Zealot", "The End", null));
		entries.add(mob("trick_or_treater", "Trick or Treater", "Hub", "Spooky Festival"));
		entries.add(mob("golden_goblin", "Golden Goblin", "Dwarven Mines", null));
		return entries;
	}

	private static MobDatabaseEntry mob(String id, String name, String island, String subfolder) {
		MobDatabaseEntry entry = new MobDatabaseEntry();
		entry.id = id;
		entry.displayName = name;
		entry.matchText = name;
		entry.island = island;
		entry.subfolder = subfolder;
		return entry;
	}

	private static List<NpcDatabaseEntry> npcs(int count) {
		List<NpcDatabaseEntry> entries = new ArrayList<>();
		String[] islands = {"Hub", "The End", "Dwarven Mines", "Crimson Isle", "The Park"};
		for (int i = 0; i < count; i++) {
			NpcDatabaseEntry entry = new NpcDatabaseEntry();
			entry.id = "npc_" + i;
			entry.displayName = String.format("NPC %03d", i);
			entry.matchText = entry.displayName;
			entry.island = islands[i % islands.length];
			entries.add(entry);
		}
		return entries;
	}

	private static DatabasePickerOverlay picker(Minecraft client) {
		if (!(screen(client).overlay() instanceof DatabasePickerOverlay picker)) {
			throw new AssertionError("FAILED: the picker is not open");
		}
		return picker;
	}

	private static int[] centreOf(Widget widget) {
		return new int[] {widget.x() + widget.width() / 2, widget.y() + widget.height() / 2};
	}

	private static void click(ClientGameTestContext context, int[] gui) {
		int[] window = context.computeOnClient(client -> window(gui[0], gui[1]));
		context.getInput().setCursorPos(window[0], window[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static int[] window(int guiX, int guiY) {
		var window = Minecraft.getInstance().getWindow();
		return new int[] {(int) Math.round((guiX + 0.5) * window.getScreenWidth() / window.getGuiScaledWidth()),
				(int) Math.round((guiY + 0.5) * window.getScreenHeight() / window.getGuiScaledHeight())};
	}

	private static ConfigScreen screen(Minecraft client) {
		if (!(client.gui.screen() instanceof ConfigScreen screen)) {
			throw new AssertionError("FAILED: the settings screen is not open: " + client.gui.screen());
		}
		return screen;
	}

	private static void check(boolean condition, String what) {
		if (!condition) {
			throw new AssertionError("FAILED: " + what);
		}
	}
}
