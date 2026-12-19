package com.k8bas.skyblockutility.render.marker;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * T3.0n, beams and rings in a real frame:
 * <ul>
 *   <li>AC-MARK-01: a white label with a red beam 30 blocks away; behind stone, a glass pane, a 3-block
 *       water column and ice the label stays legible and the beam shows above the obstacle.</li>
 *   <li>REQ-MARK-02: a wall that fills the view hides the beam completely (depth-tested).</li>
 *   <li>AC-MARK-03: a ring of radius 3 on a water surface is visible in the open, untinted, and hidden
 *       behind a stone wall.</li>
 *   <li>AC-MARK-06: 150 label-and-beam markers keep the marker pass at 1 ms or less on average over 600
 *       frames, both its submit step and what it adds to the whole main pass (A/B against no markers),
 *       and a marker behind the camera is counted as not submitted.</li>
 *   <li>REQ-MARK-03 with Improved Transparency (the Fabulous preset): the label stays pure white behind
 *       water and ice, the ring on water stays untinted, and stone still hides the ring.</li>
 *   <li>EC-MARK-06: beams stay with F1; EC-MARK-11: no beam above the build height.</li>
 *   <li>The ring pipeline is vanilla's debug quads under this mod's id, setting for setting (RingPipeline, so
 *       Iris can be given it; the Iris check itself runs with Iris and a shaderpack at G3).</li>
 * </ul>
 */
public class MarkerBeamRingGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("k8bas-gametest");
	private static final int WHITE = 0xFFFFFF;

	/** Every setting of the ring pipeline equals vanilla's debug quads except its id. */
	private static void checkRingPipeline() {
		RenderPipeline ring = RingPipeline.PIPELINE;
		RenderPipeline vanilla = RenderPipelines.DEBUG_QUADS;
		check(ring != vanilla && ring.getLocation().equals(RingPipeline.LOCATION), "the ring has its own pipeline: " + ring.getLocation());
		check(ring.getShaders().equals(vanilla.getShaders()), "the same shaders: " + ring.getShaders());
		check(ring.getShaderDefines().equals(vanilla.getShaderDefines()), "the same defines: " + ring.getShaderDefines());
		// 26.3's builder keeps bind groups in a hash set, so their list order is that set's iteration order; uniforms are
		// matched by name when a pipeline compiles, so only which groups there are counts.
		check(ring.getBindGroupLayouts().size() == vanilla.getBindGroupLayouts().size()
				&& new HashSet<>(ring.getBindGroupLayouts()).equals(new HashSet<>(vanilla.getBindGroupLayouts())),
				"the same bind groups: " + ring.getBindGroupLayouts() + " vs " + vanilla.getBindGroupLayouts());
		check(ring.getVertexFormatBindings().equals(vanilla.getVertexFormatBindings()), "the same vertex format");
		check(ring.getColorTargetStates().equals(vanilla.getColorTargetStates()), "the same blending");
		check(ring.pushConstantSize() == vanilla.pushConstantSize(), "the same push constant size");
		check(Objects.equals(ring.getDepthStencilState(), vanilla.getDepthStencilState()), "the same depth test, no depth write");
		check(ring.getPolygonMode() == vanilla.getPolygonMode() && ring.isCull() == vanilla.isCull()
				&& ring.getPrimitiveTopology() == vanilla.getPrimitiveTopology() && ring.wantsDepthTexture() == vanilla.wantsDepthTexture(),
				"the same polygon mode, culling, topology and depth texture use");
	}

	private static final class TestProvider implements MarkerProvider {
		volatile List<Marker> markers = List.of();

		@Override
		public boolean isActive() {
			return !markers.isEmpty();
		}

		@Override
		public void collect(Consumer<Marker> out) {
			markers.forEach(out);
		}

		@Override
		public void reset() {
			markers = List.of();
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> checkRingPipeline());
		TestProvider provider = new TestProvider();
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			context.runOnClient(client -> {
				WorldMarkers.add(provider);
				WorldMarkers.setHideLabelsWithHud(false);
				setHudHidden(client, true);
				client.options.cloudStatus().set(CloudStatus.OFF);
			});
			try {
				beamsShowAboveObstacles(context, singleplayer, server, provider);
				ringsOnWater(context, singleplayer, server, provider);
				withImprovedTransparency(context, singleplayer, server, provider);
				beamsStayWithF1AndAreClipped(context, provider);
				performanceWith150Markers(context, singleplayer, server, provider);
			} finally {
				context.runOnClient(client -> {
					WorldMarkers.remove(provider);
					WorldMarkers.setHideLabelsWithHud(true);
					WorldMarkers.setRecordFrames(false);
					setHudHidden(client, false);
				});
			}
		}
	}

	private static Marker labelAndBeam(double x, double y, double z, String text) {
		MarkerLabel label = MarkerLabel.of(new MarkerLabel.Line(Component.literal(text), WHITE)).asSeeThrough();
		return new Marker(MarkerAnchor.fixed(x, y, z), label, new MarkerBeam(0xFF0000), null);
	}

	/** AC-MARK-01 (beam part) and the depth test of REQ-MARK-02. */
	private static void beamsShowAboveObstacles(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server,
			TestProvider provider) {
		// Walls 5 blocks out, up to y -57: the label (at eye height, 30 blocks out) is behind them, the sky above them is clear.
		Map<String, String[]> obstacles = new LinkedHashMap<>();
		obstacles.put("nothing", new String[0]);
		obstacles.put("stone", new String[] {"fill -8 -60 5 8 -57 5 minecraft:stone"});
		obstacles.put("glass pane", new String[] {"fill -8 -60 5 8 -57 5 minecraft:glass_pane"});
		obstacles.put("water", new String[] {"fill -8 -60 5 8 -57 9 minecraft:glass", "fill -7 -59 6 7 -57 8 minecraft:water"});
		obstacles.put("ice", new String[] {"fill -8 -60 5 8 -57 5 minecraft:ice"});
		Marker marker = labelAndBeam(0.5, -58.5, 30.5, "Beam Test");
		Map<String, Shot> shots = new LinkedHashMap<>();
		for (Map.Entry<String, String[]> obstacle : obstacles.entrySet()) {
			server.runCommand("fill -8 -60 1 8 -40 40 minecraft:air");
			for (String command : obstacle.getValue()) {
				server.runCommand(command);
			}
			shots.put(obstacle.getKey(), shoot(context, singleplayer, server, provider, marker, "t3.0n-beam-" + obstacle.getKey().replace(' ', '-')));
		}
		// A wall that fills the whole view: the beam behind it must not show anywhere.
		server.runCommand("fill -8 -60 1 8 -40 40 minecraft:air");
		server.runCommand("fill -20 -60 5 20 -30 5 minecraft:stone");
		Shot hidden = shoot(context, singleplayer, server, provider,
				new Marker(MarkerAnchor.fixed(0.5, -60, 30.5), null, new MarkerBeam(0xFF0000), null), "t3.0n-beam-behind-a-full-wall");
		// Only the wall: a /fill of more than 32768 blocks fails without changing anything.
		server.runCommand("fill -20 -60 5 20 -30 5 minecraft:air");
		LOGGER.info("beams: {}; behind a wall that fills the view {}", shots, hidden);

		Shot open = shots.get("nothing");
		check(open.textPixels > 30 && open.topChanged > 20, "label and beam are visible in the open: " + open);
		for (Map.Entry<String, Shot> entry : shots.entrySet()) {
			Shot shot = entry.getValue();
			check(shot.textPixels >= open.textPixels * 0.9, "the label stays legible behind " + entry.getKey() + ": " + shot + " vs " + open);
			check(shot.topChanged > 20, "the beam shows above the " + entry.getKey() + ": " + shot);
		}
		// Counts red beam pixels, not every change: a terrain section being rebuilt can leave a one-frame gap in either shot.
		check(hidden.frame.beams() == 1, "the hidden beam was submitted, so the wall is what hides it: " + hidden);
		check(hidden.redPixels == 0 && open.redPixels > 20, "a beam behind a wall that fills the view is hidden (depth-tested): " + hidden + " vs open " + open);
	}

	/** AC-MARK-03: a ring of radius 3 on a water surface. */
	private static void ringsOnWater(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server,
			TestProvider provider) {
		Marker onGrass = new Marker(MarkerAnchor.fixed(0.5, -60, 15.5), null, null, new MarkerRing(3, 0x80FF00FF, MarkerRing.Style.BOTH));
		Shot grass = shoot(context, singleplayer, server, provider, onGrass, "t3.0n-ring-on-grass");
		server.runCommand("fill -8 -61 9 8 -61 22 minecraft:water");
		// A full water block's surface is 8/9 of a block up.
		Marker ring = new Marker(MarkerAnchor.fixed(0.5, -61 + 8.0 / 9.0, 15.5), null, null, new MarkerRing(3, 0x80FF00FF, MarkerRing.Style.BOTH));
		Shot open = shoot(context, singleplayer, server, provider, ring, "t3.0n-ring-open");
		server.runCommand("fill -8 -60 5 8 -57 5 minecraft:stone");
		Shot behind = shoot(context, singleplayer, server, provider, ring, "t3.0n-ring-behind-stone");
		server.runCommand("fill -8 -60 5 8 -57 5 minecraft:air");
		server.runCommand("fill -8 -61 9 8 -61 22 minecraft:grass_block");
		LOGGER.info("ring: on grass {}, on water {}, on water behind stone {}", grass, open, behind);
		// The outline is opaque magenta: magenta pixels on the water mean the water did not tint it.
		check(grass.magentaPixels > 50, "the ring is visible on grass: " + grass);
		check(open.magentaPixels > 50, "the ring on the water is visible in the open, untinted: " + open);
		check(behind.frame.rings() == 1, "the ring behind the wall was submitted, so the wall is what hides it: " + behind);
		check(behind.magentaPixels == 0, "the ring is hidden behind a stone wall: " + behind);
	}

	/**
	 * REQ-MARK-03 and REQ-P263-06 (AC-P263-06) with Improved Transparency (the Fabulous preset), the only
	 * transparency setting 26.3 offers besides the default. On 26.3 it draws translucent terrain and features
	 * order-independently and composites them over the main target by depth: see-through labels behind every
	 * obstacle and at 5 and 30 blocks, a depth-tested label and a beam hidden by stone, and the ring. On 26.2,
	 * before the fix, a see-through label behind water or ice ended up under that layer (0 exact-white pixels)
	 * and a ring on water was tinted (0 magenta pixels).
	 */
	private static void withImprovedTransparency(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server,
			TestProvider provider) {
		// Sampled during a rendered frame: whether the classic translucent pass ran, not the option read back. The
		// default mode must read as classic first, so a sample that is always true cannot pass.
		context.runOnClient(client -> FrameTimer.register());
		context.waitTicks(2);
		check(!context.computeOnClient(client -> FrameTimer.improvedTransparency()), "without Improved Transparency a frame runs the classic pass");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		try {
			context.waitTicks(22);
			boolean fabulous = context.computeOnClient(client -> FrameTimer.improvedTransparency());
			Marker marker = labelAndBeam(0.5, -58.5, 30.5, "Beam Test");
			server.runCommand("fill -8 -60 1 8 -40 40 minecraft:air");
			Shot open = shoot(context, singleplayer, server, provider, marker, "t3.0n-fabulous-beam-nothing");
			server.runCommand("fill -8 -60 5 8 -57 9 minecraft:glass");
			server.runCommand("fill -7 -59 6 7 -57 8 minecraft:water");
			Shot water = shoot(context, singleplayer, server, provider, marker, "t3.0n-fabulous-beam-water");
			server.runCommand("fill -8 -60 5 8 -57 9 minecraft:air");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:ice");
			Shot ice = shoot(context, singleplayer, server, provider, marker, "t3.0n-fabulous-beam-ice");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:stone");
			Shot stone = shoot(context, singleplayer, server, provider, marker, "t3.0n-fabulous-beam-stone");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:light_blue_stained_glass");
			Shot stainedGlass = shoot(context, singleplayer, server, provider, marker, "t3.0n-fabulous-beam-stained-glass");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:air");
			// The same label 5 blocks away, behind ice 2.5 blocks out.
			Marker near = labelAndBeam(0.5, -58.5, 5.5, "Beam Test");
			Shot nearOpen = shoot(context, singleplayer, server, provider, near, "t3.0n-fabulous-5-nothing");
			server.runCommand("fill -8 -60 3 8 -57 3 minecraft:ice");
			Shot nearIce = shoot(context, singleplayer, server, provider, near, "t3.0n-fabulous-5-ice");
			server.runCommand("fill -8 -60 3 8 -57 3 minecraft:air");
			// REQ-P263-06: a depth-tested label (no see-through request) and a beam are still hidden by any block in front.
			Marker depthTested = new Marker(MarkerAnchor.fixed(0.5, -58.5, 10.5),
					MarkerLabel.of(new MarkerLabel.Line(Component.literal("Depth Test"), WHITE)), null, null);
			Shot depthOpen = shoot(context, singleplayer, server, provider, depthTested, "t3.0n-fabulous-depth-label-nothing");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:stone");
			Shot depthBehind = shoot(context, singleplayer, server, provider, depthTested, "t3.0n-fabulous-depth-label-stone");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:air");
			server.runCommand("fill -20 -60 5 20 -30 5 minecraft:stone");
			Shot beamHidden = shoot(context, singleplayer, server, provider,
					new Marker(MarkerAnchor.fixed(0.5, -60, 30.5), null, new MarkerBeam(0xFF0000), null), "t3.0n-fabulous-beam-behind-a-full-wall");
			server.runCommand("fill -20 -60 5 20 -30 5 minecraft:air");
			server.runCommand("fill -8 -61 9 8 -61 22 minecraft:water");
			Marker onWater = new Marker(MarkerAnchor.fixed(0.5, -61 + 8.0 / 9.0, 15.5), null, null, new MarkerRing(3, 0x80FF00FF, MarkerRing.Style.BOTH));
			Shot ring = shoot(context, singleplayer, server, provider, onWater, "t3.0n-fabulous-ring-on-water");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:stone");
			Shot ringBehind = shoot(context, singleplayer, server, provider, onWater, "t3.0n-fabulous-ring-behind-stone");
			server.runCommand("fill -8 -60 5 8 -57 5 minecraft:air");
			server.runCommand("fill -8 -61 9 8 -61 22 minecraft:grass_block");
			LOGGER.info("improved transparency (in the frame: {}): open {}, behind water {}, behind ice {}, stone {}, stained glass {}; "
					+ "at 5 blocks open {}, behind ice {}; depth-tested label open {}, behind stone {}; beam behind a full wall {}; "
					+ "ring on water {}, behind stone {}", fabulous, open, water, ice, stone, stainedGlass, nearOpen, nearIce, depthOpen,
					depthBehind, beamHidden, ring, ringBehind);
			check(fabulous, "Improved Transparency is really on: a rendered frame used it");
			check(open.textPixels > 30, "the label is visible in the open with Improved Transparency: " + open);
			check(open.redPixels > 20, "the beam is visible in the open with Improved Transparency: " + open);
			for (Shot behind : List.of(water, ice, stone, stainedGlass)) {
				check(behind.textPixels >= open.textPixels * 0.9, "the label stays pure white behind water, ice, stone and stained glass "
						+ "with Improved Transparency: " + behind + " vs " + open);
				check(behind.topChanged > 20, "the beam shows above the obstacle with Improved Transparency: " + behind);
			}
			check(nearOpen.textPixels > 30 && nearIce.textPixels >= nearOpen.textPixels * 0.9,
					"a label 5 blocks away stays pure white behind ice with Improved Transparency: " + nearIce + " vs " + nearOpen);
			check(depthOpen.frame.submitted() == 1 && depthOpen.brightPixels > 30,
					"a depth-tested label is visible in the open with Improved Transparency: " + depthOpen);
			check(depthBehind.frame.submitted() == 1 && depthBehind.brightPixels == 0,
					"stone hides a depth-tested label with Improved Transparency: " + depthBehind);
			check(beamHidden.frame.beams() == 1 && beamHidden.redPixels == 0,
					"a beam behind a wall that fills the view is hidden with Improved Transparency: " + beamHidden);
			check(ring.magentaPixels > 50, "the ring on water is visible and untinted with Improved Transparency: " + ring);
			check(ringBehind.frame.rings() == 1 && ringBehind.magentaPixels == 0, "stone still hides the ring with Improved Transparency: " + ringBehind);
		} finally {
			context.runOnClient(client -> client.options.improvedTransparency().set(false));
			context.waitTicks(20);
		}
	}

	/** EC-MARK-06 and EC-MARK-11. */
	private static void beamsStayWithF1AndAreClipped(ClientGameTestContext context, TestProvider provider) {
		context.runOnClient(client -> {
			WorldMarkers.setHideLabelsWithHud(true);
			provider.markers = List.of(labelAndBeam(0.5, -58.5, 20.5, "F1 Beam"));
		});
		context.waitTicks(5);
		WorldMarkers.Frame f1 = context.computeOnClient(client -> WorldMarkers.lastFrame());
		context.runOnClient(client -> {
			WorldMarkers.setHideLabelsWithHud(false);
			provider.markers = List.of(labelAndBeam(0.5, 400, 20.5, "Above"), labelAndBeam(0.5, -100, 20.5, "Below"));
		});
		context.waitTicks(5);
		WorldMarkers.Frame clipped = context.computeOnClient(client -> WorldMarkers.lastFrame());
		context.runOnClient(client -> provider.markers = List.of());
		LOGGER.info("beams with F1 {}; above and below the world {}", f1, clipped);
		check(f1.beams() == 1 && f1.submitted() == 1, "with F1 the label hides, the beam stays: " + f1);
		check(clipped.beams() == 1, "no beam above the build height, one from the floor for a marker below the world: " + clipped);
	}

	/** AC-MARK-06: 150 label-and-beam markers ahead and one behind the camera. */
	private static void performanceWith150Markers(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server,
			TestProvider provider) {
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		singleplayer.getConnection().waitForChunksRender();
		List<Marker> markers = new ArrayList<>();
		for (int i = 0; i < 15; i++) {
			for (int j = 0; j < 10; j++) {
				markers.add(labelAndBeam(-14.5 + 2 * i, -58.5, 20.5 + 4 * j, "Marker " + i + "/" + j));
			}
		}
		markers.add(labelAndBeam(0.5, -58.5, -20.5, "Behind"));
		context.runOnClient(client -> {
			provider.markers = List.copyOf(markers);
			WorldMarkers.setRecordFrames(true);
		});
		context.waitFor(client -> WorldMarkers.stats().frames() >= 600, 20 * 120);
		WorldMarkers.Stats stats = context.computeOnClient(client -> WorldMarkers.stats());
		WorldMarkers.Frame frame = context.computeOnClient(client -> WorldMarkers.lastFrame());
		context.runOnClient(client -> WorldMarkers.setRecordFrames(false));
		// The glyph, beam and ring geometry is built later in the frame: time whole frames with and without the markers.
		FrameTimer.Comparison comparison = FrameTimer.compare(context, () -> provider.markers = List.copyOf(markers), () -> provider.markers = List.of(), 600);
		LOGGER.info("151 markers: {} frames, submit step average {} ms per frame; last frame {}; A/B {}", stats.frames(),
				String.format("%.3f", stats.averageMillis()), frame, comparison);
		check(stats.averageMillis() <= 1.0, "the submit step averages at most 1 ms per frame over 600 frames: " + stats);
		check(comparison.frameDelta() <= 1.0, "the markers add at most 1 ms of CPU to the mean frame time: " + comparison);
		check(comparison.with().minDrawn() == 150 && comparison.without().maxDrawn() == 0, "every timed frame drew all or none of the markers: " + comparison);
		check(frame.beams() == 150 && frame.submitted() == 150, "all 150 markers ahead are drawn with their beams, so the full load is timed: " + frame);
		check(frame.culled() == 1, "the marker behind the camera is not submitted: " + frame);
	}

	private static Shot shoot(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server, TestProvider provider,
			Marker marker, String name) {
		server.runCommand("tp @a 0.5 -60 0.5 0 0");
		context.runOnClient(client -> provider.markers = List.of());
		singleplayer.getConnection().waitForChunksRender();
		context.waitTicks(10);
		Path without = context.takeScreenshot(name + "-without");
		context.runOnClient(client -> provider.markers = List.of(marker));
		context.waitTicks(5);
		Path with = context.takeScreenshot(name);
		WorldMarkers.Frame frame = context.computeOnClient(client -> WorldMarkers.lastFrame());
		context.runOnClient(client -> provider.markers = List.of());
		return Shot.of(with, without, frame);
	}

	/**
	 * A screenshot pair: exact-white text pixels added, pixels changed in the top 8% of the image (above
	 * the walls, where only the beam can be), every changed pixel, added magenta pixels (within 0x0F of #FF00FF, so untinted), added
	 * pixels with the red beam's hue, and added near-white pixels (every channel at least 0xE0, for text blended by Improved
	 * Transparency's composite); and what the toolkit counted in the frame of the first.
	 */
	private record Shot(int textPixels, int topChanged, int changed, int magentaPixels, int redPixels, int brightPixels, WorldMarkers.Frame frame) {
		static Shot of(Path with, Path without, WorldMarkers.Frame frame) {
			try {
				BufferedImage a = ImageIO.read(with.toFile());
				BufferedImage b = ImageIO.read(without.toFile());
				int top = (int) (a.getHeight() * 0.08);
				int text = 0, topChanged = 0, changed = 0, magenta = 0, red = 0, bright = 0;
				for (int y = 0; y < a.getHeight(); y++) {
					for (int x = 0; x < a.getWidth(); x++) {
						int rgbWith = a.getRGB(x, y) & 0xFFFFFF;
						int rgbWithout = b.getRGB(x, y) & 0xFFFFFF;
						if (rgbWith != rgbWithout) {
							changed++;
							if (y < top) {
								topChanged++;
							}
							if (rgbWith == WHITE) {
								text++;
							}
							int r = rgbWith >> 16 & 0xFF, g = rgbWith >> 8 & 0xFF, bl = rgbWith & 0xFF;
							// Magenta through the lightmap: within a few steps of #FF00FF, not tinted blue or grey.
							if (r >= 0xF0 && g <= 0x10 && bl >= 0xF0) {
								magenta++;
							}
							if (r >= g + 40 && r >= bl + 40) {
								red++;
							}
							if (r >= 0xE0 && g >= 0xE0 && bl >= 0xE0) {
								bright++;
							}
						}
					}
				}
				return new Shot(text, topChanged, changed, magenta, red, bright, frame);
			} catch (IOException e) {
				throw new AssertionError("cannot read screenshots", e);
			}
		}
	}

	private static void setHudHidden(Minecraft client, boolean hidden) {
		if (client.gui.hud.isHidden() != hidden) {
			client.gui.hud.toggle();
		}
	}

	private static void check(boolean condition, String what) {
		if (!condition) {
			throw new AssertionError("FAILED: " + what);
		}
	}
}
