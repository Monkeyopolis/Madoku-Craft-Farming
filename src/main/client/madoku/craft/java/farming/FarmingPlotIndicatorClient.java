package madoku.craft.java.farming;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Renders compact growth-time and growth-speed rows above managed crop plots. */
public final class FarmingPlotIndicatorClient {
	private static final Map<Long, ClientPlotState> STATES_BY_SOIL = new ConcurrentHashMap<>();
	private static final double MAX_DISTANCE = 8.0D;
	private static final char GROWTH_TIME_ICON = '\uE010';
	private static final char GROWTH_SPEED_ICON = '\uE011';
	private static final char SPACING = '\uE012';
	private static boolean initialized;

	private FarmingPlotIndicatorClient() {
	}

	public static void initialize() {
		if (initialized) return;
		initialized = true;
		ClientPlayNetworking.registerGlobalReceiver(FarmingPlotIndicatorPayloadManager.TYPE, (payload, context) -> {
			if (payload.removed()) STATES_BY_SOIL.remove(payload.soilPos());
			else STATES_BY_SOIL.put(payload.soilPos(), new ClientPlotState(
				BlockPos.of(payload.soilPos()), BlockPos.of(payload.cropPos()),
				Math.max(0.0F, payload.remainingGrowthTicks()),
				Math.max(0.0F, payload.growthSpeedMultiplier()),
				Math.max(0.0F, payload.worldClockRate()), currentGameTime()));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STATES_BY_SOIL.clear());
		WorldRenderEvents.AFTER_ENTITIES.register(context -> {
			if (context.matrixStack() != null && context.consumers() != null) render(context.matrixStack(), context.consumers(), context.camera());
		});
	}

	private static void render(PoseStack poseStack, MultiBufferSource buffers, Camera camera) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		long now = level.getGameTime();
		for (ClientPlotState state : STATES_BY_SOIL.values()) {
			BlockState soil = level.getBlockState(state.soilPos());
			if (!FarmingSoilRules.isFarmingSoil(soil)) continue;
			double x = state.soilPos().getX() + 0.5D;
			double y = state.soilPos().getY() + 1.35D;
			double z = state.soilPos().getZ() + 0.5D;
			if (camera.getPosition().distanceToSqr(x, y, z) > MAX_DISTANCE * MAX_DISTANCE) continue;
			double elapsed = Math.max(0L, now - state.receivedAtGameTime());
			double remaining = Math.max(0.0D, state.remainingGrowthTicks() - elapsed * state.growthSpeedMultiplier() * state.worldClockRate());
			long seconds = state.growthSpeedMultiplier() * state.worldClockRate() <= 0.0D
				? -1L : (long) Math.ceil(remaining / (state.growthSpeedMultiplier() * state.worldClockRate()) / 20.0D);
			long speed = Math.round((state.growthSpeedMultiplier() - 1.0D) * 100.0D);
			int light = LevelRenderer.getLightColor(level, state.cropPos());
			poseStack.pushPose();
			poseStack.translate(x - camera.getPosition().x, y - camera.getPosition().y, z - camera.getPosition().z);
			poseStack.mulPose(camera.rotation());
			poseStack.scale(-0.5F, -0.5F, 0.5F);
			draw(poseStack, buffers, Component.literal(icon(GROWTH_TIME_ICON, formatTime(seconds), 0xFFFFD34D)), light, 0.28F);
			draw(poseStack, buffers, Component.literal(icon(GROWTH_SPEED_ICON, speed + "%", 0xFF55FF77)), light, 0.0F);
			poseStack.popPose();
		}
	}

	private static void draw(PoseStack poseStack, MultiBufferSource buffers, Component component, int light, float y) {
		Minecraft minecraft = Minecraft.getInstance();
		int width = minecraft.font.width(component);
		minecraft.font.drawInBatch(component, -width / 2.0F, y, 0xFFFFFF, false, poseStack.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
	}

	private static String icon(char icon, String text, int color) {
		return String.valueOf(icon) + SPACING + text;
	}

	private static String formatTime(long seconds) {
		if (seconds < 0L) return "--";
		if (seconds == 0L) return "0";
		long hours = seconds / 3600L;
		long minutes = (seconds % 3600L) / 60L;
		long remaining = seconds % 60L;
		if (hours > 0L) return hours + ":" + twoDigits(minutes) + ":" + twoDigits(remaining);
		if (minutes > 0L) return minutes + ":" + twoDigits(remaining);
		return Long.toString(seconds);
	}

	private static String twoDigits(long value) { return value < 10L ? "0" + value : Long.toString(value); }
	private static long currentGameTime() { return Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime(); }

	private record ClientPlotState(BlockPos soilPos, BlockPos cropPos, float remainingGrowthTicks,
		float growthSpeedMultiplier, float worldClockRate, long receivedAtGameTime) {
	}
}
