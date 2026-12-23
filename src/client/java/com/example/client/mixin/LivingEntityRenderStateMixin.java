package com.example.client.mixin;

import com.example.client.DanceStateAccess;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class LivingEntityRenderStateMixin implements DanceStateAccess {
	@Unique private float mod67$time = -1f;
	@Unique private float mod67$k;
	@Unique private float mod67$pivot;
	@Unique private boolean mod67$skip;

	@Override public float mod67$getTime() { return mod67$time; }
	@Override public float mod67$getK() { return mod67$k; }
	@Override public float mod67$getPivot() { return mod67$pivot; }
	@Override public boolean mod67$isSkip() { return mod67$skip; }

	@Override
	public void mod67$set(float time, float k, float pivot, boolean skip) {
		this.mod67$time = time;
		this.mod67$k = k;
		this.mod67$pivot = pivot;
		this.mod67$skip = skip;
	}
}
