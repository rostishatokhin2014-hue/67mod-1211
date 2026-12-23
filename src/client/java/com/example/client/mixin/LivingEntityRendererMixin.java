package com.example.client.mixin;

import com.example.client.DanceClient;
import com.example.client.DanceStateAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {

	@Shadow
	protected M model;

	// Цикл танца: 12 тиков (полтакта = 6 тиков, как "6" и "7" на сервере)
	private static final double CYCLE = 2 * Math.PI / 12.0;

	/** Кладём данные танца в состояние отрисовки. */
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At("TAIL")
	)
	private void mod67$extract(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
		float t = DanceClient.elapsed(entity, partial);
		DanceStateAccess d = (DanceStateAccess) state;
		if (t < 0) {
			d.mod67$set(-1f, 0f, 0f, false);
			return;
		}
		boolean skip = entity instanceof AbstractHorse || entity instanceof PolarBear;
		d.mod67$set(t, DanceClient.intensity(entity, partial), entity.getBbWidth() * 0.5f, skip);
	}

	/** Тело: корова, свинья, овца встают на задние лапы; остальные покачиваются. */
	@Inject(
		method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
		at = @At("TAIL")
	)
	private void mod67$bodyPose(LivingEntityRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		DanceStateAccess d = (DanceStateAccess) state;
		float t = d.mod67$getTime();
		if (t < 0 || d.mod67$isSkip()) return;
		float k = d.mod67$getK();
		float phase = (float) (t * CYCLE);

		if ((Object) this.model instanceof QuadrupedModel<?>) {
			// наклон назад вокруг задних ног (перед моба поднимается)
			float pivot = d.mod67$getPivot();
			float tilt = k * (58f + 4f * Mth.sin(phase));
			pose.translate(0f, 0f, pivot);
			pose.mulPose(Axis.XP.rotationDegrees(tilt));
			pose.translate(0f, 0f, -pivot);
		} else {
			pose.mulPose(Axis.ZP.rotationDegrees(k * 9f * Mth.sin(phase)));
		}
	}
}
