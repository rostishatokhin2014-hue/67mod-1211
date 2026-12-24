package com.example.client.mixin;

import com.example.client.DanceClient;
import com.example.client.DanceStateAccess;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.zombie.AbstractZombieModel;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** У зомби своя анимация рук, которая перекрывает общую, поэтому применяем танец после неё. */
@Mixin(AbstractZombieModel.class)
public abstract class ZombieModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;)V",
		at = @At("TAIL")
	)
	private void mod67$dance(ZombieRenderState state, CallbackInfo ci) {
		DanceClient.applyArms((HumanoidModel<?>) (Object) this, (DanceStateAccess) state);
	}
}
