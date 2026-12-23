package com.example.client.mixin;

import com.example.client.DanceClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {

	@Shadow
	protected M model;

	// Цикл танца: 12 тиков (полтакта = 6 тиков, как "6" и "7" на сервере)
	private static final double CYCLE = 2 * Math.PI / 12.0;

	/** Тело: встаёт на задние лапы и покачивается. Вызывается в конце setupRotations. */
	@Inject(method = "setupRotations", at = @At("TAIL"))
	private void mod67$bodyPose(LivingEntity entity, PoseStack pose, float bob, float yBodyRot,
								float partial, float scale, CallbackInfo ci) {
		float t = DanceClient.elapsed(entity, partial);
		if (t < 0) return;
		float k = DanceClient.intensity(entity, partial);
		float phase = (float) (t * CYCLE);

		// Лошади и белые медведи встают на дыбы сами (сервер ставит флаг)
		if (entity instanceof AbstractHorse || entity instanceof PolarBear) return;

		if (this.model instanceof QuadrupedModel<?>) {
			// Корова, свинья, овца...: встаём на задние лапы, наклон вокруг задних ног
			float pivot = entity.getBbWidth() * 0.5f;
			float tilt = k * (58f + 4f * Mth.sin(phase));
			pose.translate(0f, 0f, pivot);
			pose.mulPose(Axis.XP.rotationDegrees(tilt));
			pose.translate(0f, 0f, -pivot);
		} else {
			// Остальные: покачиваются из стороны в сторону
			pose.mulPose(Axis.ZP.rotationDegrees(k * 9f * Mth.sin(phase)));
		}
	}

	/** Лапы и руки: поочерёдно вверх-вниз, как жест "6-7". Вызывается сразу после setupAnim. */
	@Inject(
		method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
			shift = At.Shift.AFTER
		)
	)
	private void mod67$limbs(LivingEntity entity, float entityYaw, float partial, PoseStack pose,
							 MultiBufferSource buffer, int light, CallbackInfo ci) {
		float t = DanceClient.elapsed(entity, partial);
		if (t < 0) return;
		float k = DanceClient.intensity(entity, partial);
		float s = Mth.sin((float) (t * CYCLE));

		if (this.model instanceof HumanoidModel<?> h) {
			// Руки вперёд-вверх, левая и правая поочерёдно: вверх/вниз
			float rightX = -1.5f - 0.9f * s;
			float leftX = -1.5f + 0.9f * s;
			h.rightArm.xRot = Mth.lerp(k, h.rightArm.xRot, rightX);
			h.leftArm.xRot = Mth.lerp(k, h.leftArm.xRot, leftX);
			h.rightArm.yRot = Mth.lerp(k, h.rightArm.yRot, 0f);
			h.leftArm.yRot = Mth.lerp(k, h.leftArm.yRot, 0f);
			h.rightArm.zRot = Mth.lerp(k, h.rightArm.zRot, 0f);
			h.leftArm.zRot = Mth.lerp(k, h.leftArm.zRot, 0f);
		} else if (this.model instanceof QuadrupedModel<?> && !(entity instanceof PolarBear)
				&& this.model instanceof QuadrupedModelAccessor q) {
			// Передние лапы работают как руки
			float rightX = -1.2f - 0.9f * s;
			float leftX = -1.2f + 0.9f * s;
			q.mod67$rightFrontLeg().xRot = Mth.lerp(k, q.mod67$rightFrontLeg().xRot, rightX);
			q.mod67$leftFrontLeg().xRot = Mth.lerp(k, q.mod67$leftFrontLeg().xRot, leftX);
			// Задние лапы чуть сгибаются в такт прыжкам
			float hind = 0.35f * Math.abs(s);
			q.mod67$rightHindLeg().xRot = Mth.lerp(k, q.mod67$rightHindLeg().xRot, hind);
			q.mod67$leftHindLeg().xRot = Mth.lerp(k, q.mod67$leftHindLeg().xRot, hind);
		}
	}
}
