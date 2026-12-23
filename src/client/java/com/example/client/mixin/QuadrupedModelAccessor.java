package com.example.client.mixin;

import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(QuadrupedModel.class)
public interface QuadrupedModelAccessor {
	@Accessor("rightFrontLeg")
	ModelPart mod67$rightFrontLeg();

	@Accessor("leftFrontLeg")
	ModelPart mod67$leftFrontLeg();

	@Accessor("rightHindLeg")
	ModelPart mod67$rightHindLeg();

	@Accessor("leftHindLeg")
	ModelPart mod67$leftHindLeg();
}
