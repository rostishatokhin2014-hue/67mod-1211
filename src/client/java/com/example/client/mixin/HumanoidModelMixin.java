package com.example.client.mixin;

import com.example.client.DanceClient;
import com.example.client.DanceStateAccess;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
		at = @At("TAIL")
	)
	private void mod67$dance(HumanoidRenderState state, CallbackInfo ci) {
		DanceClient.applyArms((HumanoidModel<?>) (Object) this, (DanceStateAccess) state);
	}
}
