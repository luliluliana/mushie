package com.mushie.client;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModel;

/** Cubo 16x16x16 + gorro (Stemcap). Textura de 64x64: arriba el cuerpo, abajo el gorro. */
public class MushieModel extends EntityModel<MushieRenderState> {
	private final ModelPart hat;

	public MushieModel(ModelPart root) {
		super(root);
		this.hat = root.getChild("hat");
	}

	public static TexturedModelData createModelData() {
		ModelData data = new ModelData();
		ModelPartData root = data.getRoot();
		root.addChild("body",
				ModelPartBuilder.create().uv(0, 0).cuboid(-8.0f, 8.0f, -8.0f, 16.0f, 16.0f, 16.0f),
				ModelTransform.NONE);
		root.addChild("hat",
				ModelPartBuilder.create().uv(0, 32).cuboid(-8.0f, 4.0f, -8.0f, 16.0f, 4.0f, 16.0f, new Dilation(0.4f)),
				ModelTransform.NONE);
		return TexturedModelData.of(data, 64, 64);
	}

	@Override
	public void setAngles(MushieRenderState state) {
		super.setAngles(state);
		this.hat.visible = state.hasHat;
	}
}
