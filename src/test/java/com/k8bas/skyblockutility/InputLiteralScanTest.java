package com.k8bas.skyblockutility;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AC-P263-04 (REQ-P263-04, R62): no input code relies on a GLFW number. Minecraft 26.3 replaces GLFW with SDL, which
 * renumbers keys, mouse buttons and modifier bits ({@code MOUSE_BUTTON_LEFT} 0 → 1, {@code KEY_ESCAPE} 256 → 41,
 * {@code MOD_SHIFT} 1 → 3, the unknown key -1 → 0; javap of both jars) and drops {@code org.lwjgl.glfw}. A number
 * literal still compiles there and silently means another key, so every key, button and modifier is named through
 * {@code InputConstants} or the event's own accessors, and a recompile gives it the right number. The unit tests are
 * scanned too, as they call the same input code. Comments and string literals are left out.
 */
class InputLiteralScanTest {
	private static final Path PROJECT = Path.of(System.getProperty("k8bas.projectDir", "."));

	/** A name that holds a key, scancode or mouse button, alone or as an accessor ({@code event.key()}). */
	private static final String INPUT = "(?:key|keyCode|keycode|scancode|button|mouseButton|input)(?:\\(\\))?";
	private static final String NUMBER = "-?\\d+\\b";

	private static final Map<String, Pattern> RULES = Map.of(
			"GLFW", Pattern.compile("org\\.lwjgl\\.glfw|\\bGLFW\\."),
			"input compared with a number", Pattern.compile("\\b" + INPUT + "\\s*[!=]=\\s*" + NUMBER
					+ "|(?<![\\w.])" + NUMBER + "\\s*[!=]=\\s*(?:\\w+\\.)*" + INPUT + "(?![\\w(])"),
			"input constant copied as a number", Pattern.compile("\\b(?:KEY|MOUSE_BUTTON|MOD|SCANCODE)_\\w+\\s*(?::\\s*Int\\s*)?=\\s*-?\\d+"),
			"modifier bit as a number", Pattern.compile("\\bmodifiers\\w*(?:\\(\\))?\\s*(?:&|and)\\s*\\d+|\\b\\d+\\s*(?:&|and)\\s*(?:\\w+\\.)*modifiers\\w*\\b"));

	/** A switch or when on an input value; its arms must not be numbers. */
	private static final Pattern INPUT_SWITCH = Pattern.compile("\\b(?:switch|when)\\s*\\(\\s*(?:[\\w.]+\\.)?" + INPUT + "\\s*\\)\\s*\\{");
	private static final Pattern NUMBER_ARM = Pattern.compile("\\bcase\\s+-?\\d+(?:\\s*,\\s*-?\\d+)*|(?m)^\\s*-?\\d+(?:\\s*,\\s*-?\\d+)*\\s*->");

	/**
	 * Calls that take a key or button: which argument it is, and how many arguments the call has (0: any). A number
	 * there is a GLFW key or button: a widget's {@code press(x, y, 0)}, {@code onMouse(3, name)}, {@code NavKey.of(258, …)},
	 * a text field's {@code key(65, ctrl, shift)}. The counts keep other calls of the same name out: the HUD editor
	 * model's {@code press(x, y, width, height)}, a test's {@code key(22, id, name, count)} for a sack item.
	 */
	private static final Map<String, int[]> INPUT_ARGUMENTS = Map.ofEntries(
			Map.entry("press", new int[] {2, 3}), Map.entry("release", new int[] {2, 3}), Map.entry("drag", new int[] {2, 3}),
			Map.entry("key", new int[] {0, 3}), Map.entry("onMouse", new int[] {0, 0}), Map.entry("captureMouse", new int[] {0, 0}), Map.entry("NavKey.of", new int[] {0, 0}),
			Map.entry("pressKey", new int[] {0, 0}), Map.entry("holdKey", new int[] {0, 0}), Map.entry("releaseKey", new int[] {0, 0}),
			Map.entry("pressMouse", new int[] {0, 0}), Map.entry("holdMouse", new int[] {0, 0}), Map.entry("releaseMouse", new int[] {0, 0}),
			Map.entry("MouseButtonInfo", new int[] {0, 0}), Map.entry("KeyEvent", new int[] {0, 0}), Map.entry("getOrCreate", new int[] {0, 0}),
			Map.entry("getKey", new int[] {0, 0}));
	private static final Pattern CALL = Pattern.compile("(?<![\\w])((?:NavKey\\.)?[a-zA-Z]+)\\s*\\(");

	@Test
	void noInputCodeUsesARawNumber() throws IOException {
		List<Path> files = SendScan.sources(PROJECT, "src/main/java", "src/main/kotlin", "src/gametest/java", "src/gametest/kotlin",
				"src/test/java", "src/test/kotlin");
		assertTrue(files.size() >= 400, "the scan sees the main, gametest and unit test sources: " + files.size());
		assertEquals(List.of(), violations(files));
	}

	@Test
	void theScanCatchesEachKindOfNumber() throws IOException {
		List<String> missed = new ArrayList<>();
		for (String code : List.of(
				"import org.lwjgl.glfw.GLFW;", "int k = org.lwjgl.glfw.GLFW.GLFW_KEY_A;", "int k = GLFW.GLFW_KEY_A;",
				"if (button != 0) {}", "if (event.button() == 1) {}", "if (0 == button) {}", "if (0 != event.button()) {}",
				"if (info.button() == 0) {}", "if (event.input() == 1) {}", "if (event.key() != -1) {}", "if (key == 32) {}",
				"if (scancode == 30) {}", "if (mouseButton == 2) {}",
				"private static final int KEY_A = 65, KEY_C = 67;", "private const val KEY_ESCAPE = 256", "const val MOD_SHIFT: Int = 1",
				"static final int MOUSE_BUTTON_X = 3;", "boolean s = (modifiers & 1) != 0;", "val s = (event.modifiers() and 1) != 0",
				"boolean s = (1 & modifiers) != 0;",
				"switch (key) { case 265 -> up(); }", "switch (key) { case 257, 335, 32 -> pick(); }", "switch (key) { case 256: break; }",
				"switch (event.button()) { case 0 -> click(); }", "fun of(key: Int) = when (key) {\n\t258 -> NEXT\n\telse -> NONE\n}",
				"val x = when (key) {\n\t32, 257, 335 -> ACTIVATE\n\telse -> NONE\n}", "when (event.button()) {\n\t1 -> menu()\n}",
				"list.press(list.x() + 10, list.y() + list.rows().rowTop(row) + 4, 0);", "w.release(1.0, 2.0, 0);", "capture.onMouse(3, \"key.mouse.4\");",
				"model.key(65, true, false);", "NavKey.of(258, false, false, false);", "input.pressKey(256);", "new MouseButtonInfo(0, 0);",
				"new KeyEvent(256, 1, 0);", "widget.captureMouse(3, \"key.mouse.4\");", "val y = when (key) {\n\t'x\n\t256 -> esc()\n}", "InputConstants.Type.MOUSE.getOrCreate(4);", "open(\"https://a.b\", button == 0);")) {
			if (violations(List.of(source(code))).isEmpty()) {
				missed.add(code);
			}
		}
		assertEquals(List.of(), missed, "raw numbers the scan let through");

		List<String> flagged = new ArrayList<>();
		for (String code : List.of(
				"if (button != InputConstants.MOUSE_BUTTON_LEFT) {}", "/* button != 0 in GLFW */ int x;", "// GLFW.GLFW_KEY_A was 65\nint y;",
				"String s = \"GLFW.GLFW_KEY_A, button == 0\";", "switch (status) { case 404 -> none(); }", "when (code) {\n\t404 -> none()\n}",
				"if (buttons == null) {}", "if (buttonsHeld == 0) {}", "if (keysTaken.size == 10) {}", "if (key.length() == 0) {}",
				"list.press(x, y, InputConstants.MOUSE_BUTTON_LEFT);", "w.release(x, y);", "List.of(1, 2, 3);", "Map.of(\"a\", 1);",
				"int width = font.width(text) == 0 ? 1 : 2;", "if (rows.size() != 0) {}", "model.press(5, 5, 320, 240);", "private static final int BUTTON_HEIGHT = 18;", "keys.menu(key(22, \"TUNGSTEN_KEY\", \"Tungsten Key\", \"1/22.2k\"));")) {
			if (!violations(List.of(source(code))).isEmpty()) {
				flagged.add(code + " -> " + violations(List.of(source(code))));
			}
		}
		assertEquals(List.of(), flagged, "named or unrelated code the scan flagged");
	}

	private static Path source(String code) throws IOException {
		Path file = Files.createTempFile("input-scan", ".java");
		file.toFile().deleteOnExit();
		Files.writeString(file, "class A {\n" + code + "\n}\n");
		return file;
	}

	/** "file:line: kind (match)" for every raw input number in [files]. */
	private static List<String> violations(List<Path> files) throws IOException {
		List<String> found = new ArrayList<>();
		for (Path file : files) {
			String code = codeOnly(Files.readString(file).replace("\r\n", "\n"));
			Path absolute = file.toAbsolutePath();
			String name = (absolute.startsWith(PROJECT.toAbsolutePath()) ? PROJECT.toAbsolutePath().relativize(absolute) : file.getFileName())
					.toString().replace('\\', '/');
			RULES.forEach((what, pattern) -> {
				Matcher m = pattern.matcher(code);
				while (m.find()) {
					found.add(where(name, code, m.start()) + what + " (" + m.group().strip() + ")");
				}
			});
			Matcher header = INPUT_SWITCH.matcher(code);
			while (header.find()) {
				String block = code.substring(header.end(), closing(code, header.end() - 1));
				Matcher arm = NUMBER_ARM.matcher(block);
				while (arm.find()) {
					found.add(where(name, code, header.end() + arm.start()) + "input switch arm as a number (" + arm.group().strip() + ")");
				}
			}
			Matcher call = CALL.matcher(code);
			while (call.find()) {
				int[] at = INPUT_ARGUMENTS.get(call.group(1));
				if (at == null) {
					continue;
				}
				List<String> arguments = arguments(code, call.end() - 1);
				boolean shape = (at[1] == 0 || arguments.size() == at[1]) && arguments.size() > at[0];
				if (shape && arguments.get(at[0]).matches("-?\\d+")) {
					found.add(where(name, code, call.start()) + "input argument as a number (" + call.group(1) + "(… " + arguments.get(at[0]) + " …))");
				}
			}
		}
		return found;
	}

	private static String where(String name, String code, int at) {
		return name + ":" + code.substring(0, at).split("\n", -1).length + ": ";
	}

	/** The index of the bracket that closes the one at [open]. */
	private static int closing(String code, int open) {
		int depth = 0;
		for (int i = open; i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '(' || c == '{' || c == '[') {
				depth++;
			} else if ((c == ')' || c == '}' || c == ']') && --depth == 0) {
				return i;
			}
		}
		return code.length();
	}

	/** The top-level arguments of the call whose '(' is at [open], trimmed. */
	private static List<String> arguments(String code, int open) {
		String inside = code.substring(open + 1, closing(code, open));
		List<String> parts = new ArrayList<>();
		int depth = 0;
		int start = 0;
		for (int i = 0; i < inside.length(); i++) {
			char c = inside.charAt(i);
			if (c == '(' || c == '{' || c == '[') {
				depth++;
			} else if (c == ')' || c == '}' || c == ']') {
				depth--;
			} else if (c == ',' && depth == 0) {
				parts.add(inside.substring(start, i).strip());
				start = i + 1;
			}
		}
		parts.add(inside.substring(start).strip());
		return parts;
	}

	/**
	 * The source with comments and string and character literals blanked out (a literal becomes {@code ""}), each
	 * line break kept, so a URL's "//" or a "GLFW." in a message hides nothing and line numbers stay right.
	 */
	static String codeOnly(String source) {
		StringBuilder out = new StringBuilder(source.length());
		int i = 0;
		while (i < source.length()) {
			char c = source.charAt(i);
			if (source.startsWith("//", i)) {
				while (i < source.length() && source.charAt(i) != '\n') {
					i++;
				}
			} else if (source.startsWith("/*", i)) {
				int end = source.indexOf("*/", i + 2);
				end = end < 0 ? source.length() : end + 2;
				keepBreaks(out, source, i, end);
				i = end;
			} else if (source.startsWith("\"\"\"", i)) {
				int end = source.indexOf("\"\"\"", i + 3);
				end = end < 0 ? source.length() : end + 3;
				out.append("\"\"");
				keepBreaks(out, source, i, end);
				i = end;
			} else if (c == '"' || c == '\'') {
				int j = i + 1;
				while (j < source.length() && source.charAt(j) != c && source.charAt(j) != '\n') {
					j += source.charAt(j) == '\\' ? 2 : 1;
				}
				out.append(c).append(c);
				// An unclosed literal stops before its line break, which is then copied like any other character.
				i = j < source.length() && source.charAt(j) == c ? j + 1 : Math.min(j, source.length());
			} else {
				out.append(c);
				i++;
			}
		}
		return out.toString();
	}

	private static void keepBreaks(StringBuilder out, String source, int from, int to) {
		for (int k = from; k < to; k++) {
			if (source.charAt(k) == '\n') {
				out.append('\n');
			}
		}
	}
}
