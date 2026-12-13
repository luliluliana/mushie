package com.mushie.client;

import com.mushie.MushieMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

public class MushieModClient implements ClientModInitializer {
	public static final EntityModelLayer MUSHIE_LAYER =
			new EntityModelLayer(Identifier.of(MushieMod.MOD_ID, "mushie"), "main");

	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(MUSHIE_LAYER, MushieModel::createModelData);
		EntityRendererRegistry.register(MushieMod.MUSHIE, MushieRenderer::new);
	}
}
