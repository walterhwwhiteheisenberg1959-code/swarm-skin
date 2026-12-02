package dev.swarmskin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side swarm state: whether the power is on, how far the "wave" has travelled up the body,
 * a smoothed copy of the player's velocity (used to leave voxels behind), and which player the
 * renderer is currently drawing.
 */
public final class SwarmState {
	/** Progress change per client tick. 0.07 means the wave takes about 0.7 seconds. */
	private static final float WAVE_STEP = 0.07f;

	private static boolean enabled;
	private static float progress;
	private static float prevProgress;
	private static double smoothVx, smoothVy, smoothVz;

	// Set by LivingEntityRendererMixin for the duration of one entity render.
	private static AbstractClientPlayerEntity current;
	private static float currentTickDelta;
	private static float currentProgress;

	private SwarmState() {}

	public static boolean toggle() {
		enabled = !enabled;
		return enabled;
	}

	public static void tick(MinecraftClient client) {
		prevProgress = progress;
		progress = MathHelper.clamp(progress + (enabled ? WAVE_STEP : -WAVE_STEP), 0f, 1f);

		if (client.player != null) {
			Vec3d v = client.player.getVelocity();
			double vy = client.player.isOnGround() ? 0.0 : v.y;
			smoothVx += (v.x - smoothVx) * 0.3;
			smoothVy += (vy - smoothVy) * 0.3;
			smoothVz += (v.z - smoothVz) * 0.3;
		}
	}

	/** Called at the start of every living-entity render. */
	public static void begin(LivingEntity entity, float tickDelta) {
		current = null;
		if (!(entity instanceof AbstractClientPlayerEntity player)) return;
		if (player != MinecraftClient.getInstance().player) return;
		float p = MathHelper.lerp(tickDelta, prevProgress, progress);
		if (!enabled && p <= 0.0005f) return;
		current = player;
		currentTickDelta = tickDelta;
		currentProgress = p;
	}

	public static void end() {
		current = null;
	}

	/** The player currently being drawn as a swarm, or null when the normal model should be used. */
	public static AbstractClientPlayerEntity player() {
		return current;
	}

	public static float tickDelta() {
		return currentTickDelta;
	}

	/** 0 = normal body, 1 = fully a swarm. */
	public static float progress() {
		return currentProgress;
	}

	/**
	 * The smoothed velocity in the model's own coordinate space (x = model x, y = down, z = model
	 * -z is "forward"), written into out[0..2]. See LivingEntityRenderer: it rotates by
	 * (180 - bodyYaw) around Y and then scales by (-1, -1, 1).
	 */
	public static void modelVelocity(float[] out) {
		float bodyYaw = MathHelper.lerpAngleDegrees(currentTickDelta, current.prevBodyYaw, current.bodyYaw);
		double theta = Math.toRadians(bodyYaw - 180.0);
		double cos = Math.cos(theta);
		double sin = Math.sin(theta);
		double xr = smoothVx * cos + smoothVz * sin;
		double zr = -smoothVx * sin + smoothVz * cos;
		out[0] = (float) -xr;
		out[1] = (float) -smoothVy;
		out[2] = (float) zr;
	}
}
