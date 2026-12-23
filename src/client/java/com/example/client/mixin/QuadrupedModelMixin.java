package com.example.client.mixin;

import com.example.client.DanceStateAccess;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(QuadrupedModel.class)
public abstract class QuadrupedModelMixin {
	@Shadow @Final protected ModelPart rightHindLeg;
	@Shadow @Final protected ModelPart leftHindLeg;
	@Shadow @Final protected ModelPart rightFrontLeg;
	@Shadow @Final protected ModelPart leftFrontLeg;

	private static final double CYCLE = 2 * Math.PI / 12.0;

	/** Передние лапы поочерёдно вверх-вниз, как жест "6-7". */
	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)V",
		at = @At("TAIL")
	)
	private void mod67$dance(LivingEntityRenderState state, CallbackInfo ci) {
		DanceStateAccess d = (DanceStateAccess) state;
		float t = d.mod67$getTime();
		if (t < 0 || d.mod67$isSkip()) return;
		float k = d.mod67$getK();
		float s = Mth.sin((float) (t * CYCLE));

		rightFrontLeg.xRot = Mth.lerp(k, rightFrontLeg.xRot, -1.2f - 0.9f * s);
		leftFrontLeg.xRot = Mth.lerp(k, leftFrontLeg.xRot, -1.2f + 0.9f * s);
		float hind = 0.35f * Math.abs(s);
		rightHindLeg.xRot = Mth.lerp(k, rightHindLeg.xRot, hind);
		leftHindLeg.xRot = Mth.lerp(k, leftHindLeg.xRot, hind);
	}
}
