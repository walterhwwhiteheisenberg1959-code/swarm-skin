package dev.swarmskin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Builds a voxel version of the vanilla player model (one small cube per skin pixel on the surface
 * of every body box) and draws it using the player's own skin texture, so colors and lighting match
 * the normal model exactly.
 */
public final class SkinVoxels {
	private static final int TEX = 64;

	// Face order used everywhere: -X, +X, -Y (top), +Y (bottom), -Z (front), +Z (back).
	// Remember model space has Y pointing DOWN, so -Y is the top of a body part.

	// Part indices.
	private static final int HEAD = 0, HAT = 1, BODY = 2, JACKET = 3, R_ARM = 4, R_SLEEVE = 5,
			L_ARM = 6, L_SLEEVE = 7, R_LEG = 8, R_PANTS = 9, L_LEG = 10, L_PANTS = 11;
	private static final int PART_COUNT = 12;

	/** How far (in pixels) a voxel drifts per 1.0 of smoothed velocity (blocks per tick). */
	private static final float TRAIL = 18f;
	private static final float TRAIL_MAX = 6f;

	private static final class Cell {
		float cx, cy, cz;        // centre, in the part's local pixel space
		float hx, hy, hz;        // half extents in pixels
		final int[] u = new int[6];
		final int[] v = new int[6];
		float dx, dy, dz;        // unit-ish drift direction
		float phase, freq, lag;
		float height;            // pixels above the feet, used for the transformation wave
	}

	private static final class Voxels {
		final Cell[][] cells = new Cell[PART_COUNT][];
	}

	private static final Map<String, Voxels> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Voxels> eldest) {
			return size() > 24;
		}
	};

	private SkinVoxels() {}

	// ---------------------------------------------------------------------------------------------
	// Rendering
	// ---------------------------------------------------------------------------------------------

	/** Draws the swarm. Returns false if it could not (the caller then lets vanilla render). */
	public static boolean render(PlayerEntityModel<?> model, MatrixStack matrices, VertexConsumer vc,
			int light, int overlay, int color) {
		AbstractClientPlayerEntity player = SwarmState.player();
		if (player == null) return false;

		SkinTextures skin = player.getSkinTextures();
		boolean slim = skin.model() == SkinTextures.Model.SLIM;
		Voxels voxels = get(skin.texture(), slim);

		ModelPart[] parts = {
				model.head, model.hat, model.body, model.jacket,
				model.rightArm, model.rightSleeve, model.leftArm, model.leftSleeve,
				model.rightLeg, model.rightPants, model.leftLeg, model.leftPants
		};

		float time = (player.age + SwarmState.tickDelta()) / 20f;
		float progress = SwarmState.progress();
		float[] vel = new float[3];
		SwarmState.modelVelocity(vel);

		int a = (color >>> 24) & 0xFF;
		int r = (color >>> 16) & 0xFF;
		int g = (color >>> 8) & 0xFF;
		int b = color & 0xFF;

		for (int i = 0; i < PART_COUNT; i++) {
			ModelPart part = parts[i];
			if (!part.visible) continue;
			matrices.push();
			part.rotate(matrices);
			MatrixStack.Entry entry = matrices.peek();
			for (Cell c : voxels.cells[i]) {
				emitCell(vc, entry, c, time, progress, vel, light, overlay, r, g, b, a);
			}
			matrices.pop();
		}
		return true;
	}

	private static void emitCell(VertexConsumer vc, MatrixStack.Entry e, Cell c, float time, float progress,
			float[] vel, int light, int overlay, int r, int g, int b, int a) {
		// The wave: a band 10px tall that travels from the feet (height 0) to above the head (height 32+).
		float wave = MathHelper.clamp((progress * 42f - c.height) / 10f, 0f, 1f);
		wave = wave * wave * (3f - 2f * wave);

		float x = c.cx, y = c.cy, z = c.cz;
		if (wave > 0f) {
			float idle = (0.55f + 0.35f * MathHelper.sin(time * c.freq + c.phase)) * wave;
			x += c.dx * idle;
			y += c.dy * idle;
			z += c.dz * idle;

			// Voxels that lag behind when you move.
			float tx = -vel[0] * TRAIL * c.lag;
			float ty = -vel[1] * TRAIL * c.lag;
			float tz = -vel[2] * TRAIL * c.lag;
			float len = MathHelper.sqrt(tx * tx + ty * ty + tz * tz);
			if (len > TRAIL_MAX) {
				float k = TRAIL_MAX / len;
				tx *= k;
				ty *= k;
				tz *= k;
			}
			x += tx * wave;
			y += ty * wave;
			z += tz * wave;
		}

		float s = 1f / 16f;
		float x0 = (x - c.hx) * s, x1 = (x + c.hx) * s;
		float y0 = (y - c.hy) * s, y1 = (y + c.hy) * s;
		float z0 = (z - c.hz) * s, z1 = (z + c.hz) * s;

		// -X
		face(vc, e, c, 0, -1, 0, 0, light, overlay, r, g, b, a,
				x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		// +X
		face(vc, e, c, 1, 1, 0, 0, light, overlay, r, g, b, a,
				x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
		// -Y (top)
		face(vc, e, c, 2, 0, -1, 0, light, overlay, r, g, b, a,
				x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		// +Y (bottom)
		face(vc, e, c, 3, 0, 1, 0, light, overlay, r, g, b, a,
				x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		// -Z (front)
		face(vc, e, c, 4, 0, 0, -1, light, overlay, r, g, b, a,
				x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		// +Z (back)
		face(vc, e, c, 5, 0, 0, 1, light, overlay, r, g, b, a,
				x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
	}

	private static void face(VertexConsumer vc, MatrixStack.Entry e, Cell c, int f,
			float nx, float ny, float nz, int light, int overlay, int r, int g, int b, int a,
			float ax, float ay, float az, float bx, float by, float bz,
			float cx, float cy, float cz, float dx, float dy, float dz) {
		// Every vertex samples the centre of one skin texel, so the face is a flat colour.
		float u = (c.u[f] + 0.5f) / TEX;
		float v = (c.v[f] + 0.5f) / TEX;
		vert(vc, e, ax, ay, az, nx, ny, nz, u, v, light, overlay, r, g, b, a);
		vert(vc, e, bx, by, bz, nx, ny, nz, u, v, light, overlay, r, g, b, a);
		vert(vc, e, cx, cy, cz, nx, ny, nz, u, v, light, overlay, r, g, b, a);
		vert(vc, e, dx, dy, dz, nx, ny, nz, u, v, light, overlay, r, g, b, a);
	}

	private static void vert(VertexConsumer vc, MatrixStack.Entry e, float x, float y, float z,
			float nx, float ny, float nz, float u, float v, int light, int overlay,
			int r, int g, int b, int a) {
		vc.vertex(e, x, y, z).color(r, g, b, a).texture(u, v).overlay(overlay).light(light).normal(e, nx, ny, nz);
	}

	// ---------------------------------------------------------------------------------------------
	// Building the voxels
	// ---------------------------------------------------------------------------------------------

	private static Voxels get(Identifier texture, boolean slim) {
		String key = texture + (slim ? "#slim" : "#wide");
		Voxels v = CACHE.get(key);
		if (v == null) {
			v = build(slim, readOpacityMask(texture));
			CACHE.put(key, v);
		}
		return v;
	}

	/**
	 * Reads which skin pixels are not transparent, straight back from the GPU texture. This is only
	 * needed for the second skin layer (hat, jacket, sleeves, pants). If anything goes wrong we assume
	 * everything is opaque, which is harmless: the render layer discards transparent texels itself.
	 */
	private static boolean[] readOpacityMask(Identifier texture) {
		boolean[] mask = new boolean[TEX * TEX];
		Arrays.fill(mask, true);
		try {
			AbstractTexture tex = MinecraftClient.getInstance().getTextureManager().getTexture(texture);
			tex.bindTexture();
			try (NativeImage image = new NativeImage(NativeImage.Format.RGBA, TEX, TEX, false)) {
				image.loadFromTextureImage(0, false);
				for (int y = 0; y < TEX; y++) {
					for (int x = 0; x < TEX; x++) {
						int alpha = (image.getColor(x, y) >>> 24) & 0xFF;
						mask[y * TEX + x] = alpha > 25;
					}
				}
			}
		} catch (Throwable t) {
			System.err.println("[swarmskin] Could not read skin opacity, assuming opaque: " + t);
			Arrays.fill(mask, true);
		}
		return mask;
	}

	private static Voxels build(boolean slim, boolean[] mask) {
		int armW = slim ? 3 : 4;
		Voxels vox = new Voxels();
		//                   part      u   v   minX                 minY minZ  w     h   d  dilation pivotY  mask
		vox.cells[HEAD]     = box(HEAD,     0,  0, -4,                 -8, -4, 8,    8,  8, 0f,    0f,  null);
		vox.cells[HAT]      = box(HAT,     32,  0, -4,                 -8, -4, 8,    8,  8, 0.5f,  0f,  mask);
		vox.cells[BODY]     = box(BODY,    16, 16, -4,                  0, -2, 8,   12,  4, 0f,    0f,  null);
		vox.cells[JACKET]   = box(JACKET,  16, 32, -4,                  0, -2, 8,   12,  4, 0.25f, 0f,  mask);
		vox.cells[R_ARM]    = box(R_ARM,   40, 16, slim ? -2 : -3,     -2, -2, armW, 12, 4, 0f,    2f,  null);
		vox.cells[R_SLEEVE] = box(R_SLEEVE, 40, 32, slim ? -2 : -3,    -2, -2, armW, 12, 4, 0.25f, 2f,  mask);
		vox.cells[L_ARM]    = box(L_ARM,   32, 48, -1,                 -2, -2, armW, 12, 4, 0f,    2f,  null);
		vox.cells[L_SLEEVE] = box(L_SLEEVE, 48, 48, -1,                -2, -2, armW, 12, 4, 0.25f, 2f,  mask);
		vox.cells[R_LEG]    = box(R_LEG,    0, 16, -2,                  0, -2, 4,   12,  4, 0f,    12f, null);
		vox.cells[R_PANTS]  = box(R_PANTS,  0, 32, -2,                  0, -2, 4,   12,  4, 0.25f, 12f, mask);
		vox.cells[L_LEG]    = box(L_LEG,   16, 48, -2,                  0, -2, 4,   12,  4, 0f,    12f, null);
		vox.cells[L_PANTS]  = box(L_PANTS,  0, 48, -2,                  0, -2, 4,   12,  4, 0.25f, 12f, mask);
		return vox;
	}

	/**
	 * One box of the skin layout, split into 1px cubes. Only the outer shell is kept. Every cube gets,
	 * for each of its faces, the texel that vanilla would draw there (or its main colour for faces that
	 * face inward). If {@code mask} is given (second skin layer) cubes whose outer texels are all
	 * transparent are dropped.
	 */
	private static Cell[] box(int partId, int u0, int v0, float minX, float minY, float minZ,
			int w, int h, int d, float dil, float pivotY, boolean[] mask) {
		Random rnd = new Random(7919L * partId + 12345L);
		Cell[] out = new Cell[w * h * d];
		int n = 0;

		float sx = (w + 2 * dil) / w;
		float sy = (h + 2 * dil) / h;
		float sz = (d + 2 * dil) / d;
		float bcx = minX + w / 2f, bcy = minY + h / 2f, bcz = minZ + d / 2f;

		for (int ix = 0; ix < w; ix++) {
			for (int iy = 0; iy < h; iy++) {
				for (int iz = 0; iz < d; iz++) {
					boolean outer = ix == 0 || ix == w - 1 || iy == 0 || iy == h - 1 || iz == 0 || iz == d - 1;
					if (!outer) continue;

					int[] fu = new int[6];
					int[] fv = new int[6];
					Arrays.fill(fu, -1);
					Arrays.fill(fv, -1);
					// Skin layout: [right][front][left][back] along the row at v0 + d, top and bottom above it.
					if (ix == 0)     { fu[0] = u0 + (d - 1 - iz);          fv[0] = v0 + d + iy; }
					if (ix == w - 1) { fu[1] = u0 + d + w + iz;            fv[1] = v0 + d + iy; }
					if (iy == 0)     { fu[2] = u0 + d + ix;                fv[2] = v0 + (d - 1 - iz); }
					if (iy == h - 1) { fu[3] = u0 + d + w + ix;            fv[3] = v0 + iz; }
					if (iz == 0)     { fu[4] = u0 + d + ix;                fv[4] = v0 + d + iy; }
					if (iz == d - 1) { fu[5] = u0 + 2 * d + w + (w - 1 - ix); fv[5] = v0 + d + iy; }

					// Main colour = first outer face that is actually drawn.
					int pu = -1, pv = -1;
					for (int f = 0; f < 6; f++) {
						if (fu[f] < 0) continue;
						boolean opaque = mask == null || mask[fv[f] * TEX + fu[f]];
						if (opaque) {
							pu = fu[f];
							pv = fv[f];
							break;
						}
					}
					if (pu < 0) continue; // fully transparent second-layer cube

					Cell c = new Cell();
					for (int f = 0; f < 6; f++) {
						boolean usable = fu[f] >= 0 && (mask == null || mask[fv[f] * TEX + fu[f]]);
						c.u[f] = usable ? fu[f] : pu;
						c.v[f] = usable ? fv[f] : pv;
					}

					// Geometry: cube centre in box space, then scaled about the box centre to apply the dilation.
					float lx = minX + ix + 0.5f, ly = minY + iy + 0.5f, lz = minZ + iz + 0.5f;
					c.cx = bcx + (lx - bcx) * sx;
					c.cy = bcy + (ly - bcy) * sy;
					c.cz = bcz + (lz - bcz) * sz;
					c.hx = 0.5f * sx;
					c.hy = 0.5f * sy;
					c.hz = 0.5f * sz;
					c.height = 24f - (pivotY + c.cy);

					// Drift direction: mostly away from the box centre, with some randomness.
					float ox = lx - bcx, oy = ly - bcy, oz = lz - bcz;
					float ol = MathHelper.sqrt(ox * ox + oy * oy + oz * oz);
					if (ol < 1e-3f) { ox = 1; oy = 0; oz = 0; ol = 1; }
					float rx = (float) rnd.nextGaussian(), ry = (float) rnd.nextGaussian(), rz = (float) rnd.nextGaussian();
					float rl = MathHelper.sqrt(rx * rx + ry * ry + rz * rz);
					if (rl < 1e-3f) { rx = 0; ry = 1; rz = 0; rl = 1; }
					float dx = 0.6f * ox / ol + 0.8f * rx / rl;
					float dy = 0.6f * oy / ol + 0.8f * ry / rl;
					float dz = 0.6f * oz / ol + 0.8f * rz / rl;
					float dl = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
					c.dx = dx / dl;
					c.dy = dy / dl;
					c.dz = dz / dl;

					c.phase = rnd.nextFloat() * MathHelper.TAU;
					c.freq = 1.2f + rnd.nextFloat() * 1.8f;
					float lr = rnd.nextFloat();
					c.lag = lr * lr * lr * 1.2f; // most voxels barely lag, a few get left well behind

					out[n++] = c;
				}
			}
		}
		return Arrays.copyOf(out, n);
	}
}
