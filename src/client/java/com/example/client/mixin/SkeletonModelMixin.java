package com.example.client.mixin;

import com.example.client.DanceClient;
import com.example.client.DanceStateAccess;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** У скелетов своя поза рук (лук), применяем танец поверх неё. */
@Mixin(SkeletonModel.class)
public abstract class SkeletonModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/SkeletonRenderState;)V",
		at = @At("TAIL")
	)
	private void mod67$dance(SkeletonRenderState state, CallbackInfo ci) {
		DanceClient.applyArms((HumanoidModel<?>) (Object) this, (DanceStateAccess) state);
	}
}
