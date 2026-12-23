package com.example.client.mixin;

import com.example.client.DanceStateAccess;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	private static final double CYCLE = 2 * Math.PI / 12.0;

	/** Руки вперёд-вверх, поочерёдно вверх/вниз. */
	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
		at = @At("TAIL")
	)
	private void mod67$dance(HumanoidRenderState state, CallbackInfo ci) {
		DanceStateAccess d = (DanceStateAccess) state;
		float t = d.mod67$getTime();
		if (t < 0) return;
		float k = d.mod67$getK();
		float s = Mth.sin((float) (t * CYCLE));
		HumanoidModel<?> h = (HumanoidModel<?>) (Object) this;

		h.rightArm.xRot = Mth.lerp(k, h.rightArm.xRot, -1.5f - 0.9f * s);
		h.leftArm.xRot = Mth.lerp(k, h.leftArm.xRot, -1.5f + 0.9f * s);
		h.rightArm.yRot = Mth.lerp(k, h.rightArm.yRot, 0f);
		h.leftArm.yRot = Mth.lerp(k, h.leftArm.yRot, 0f);
		h.rightArm.zRot = Mth.lerp(k, h.rightArm.zRot, 0f);
		h.leftArm.zRot = Mth.lerp(k, h.leftArm.zRot, 0f);
	}
}
