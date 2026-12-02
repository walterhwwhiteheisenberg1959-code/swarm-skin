package dev.swarmskin.mixin;

import dev.swarmskin.SkinVoxels;
import dev.swarmskin.SwarmState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the player model's boxes with voxels. By the time render() is called the vanilla code
 * has already posed every ModelPart (walking, sneaking, swimming...), so the voxels inherit all of
 * it. Armor models are not PlayerEntityModels, so armor, held items and capes are untouched.
 */
@Mixin(AnimalModel.class)
public abstract class AnimalModelMixin {
	@Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V",
			at = @At("HEAD"), cancellable = true)
	private void swarmskin$render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color,
			CallbackInfo ci) {
		if (SwarmState.player() == null) return;
		if (!((Object) this instanceof PlayerEntityModel<?> model)) return;
		if (SkinVoxels.render(model, matrices, vertices, light, overlay, color)) {
			ci.cancel();
		}
	}
}
