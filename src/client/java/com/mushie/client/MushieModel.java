package com.mushie.client;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModel;

/** Un cubo de 16x16x16 (un bloque entero). Textura de 64x32. */
public class MushieModel extends EntityModel<MushieRenderState> {
	public MushieModel(ModelPart root) {
		super(root);
	}

	public static TexturedModelData createModelData() {
		ModelData data = new ModelData();
		ModelPartData root = data.getRoot();
		root.addChild("body",
				ModelPartBuilder.create().uv(0, 0).cuboid(-8.0f, 8.0f, -8.0f, 16.0f, 16.0f, 16.0f),
				ModelTransform.NONE);
		return TexturedModelData.of(data, 64, 32);
	}
}
