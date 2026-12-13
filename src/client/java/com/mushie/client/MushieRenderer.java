package com.mushie.client;

import com.mushie.MushieEntity;
import com.mushie.MushieMod;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public class MushieRenderer extends MobEntityRenderer<MushieEntity, MushieRenderState, MushieModel> {
	private static final Identifier TEXTURE = Identifier.of(MushieMod.MOD_ID, "textures/entity/mushie.png");

	public MushieRenderer(EntityRendererFactory.Context context) {
		super(context, new MushieModel(context.getPart(MushieModClient.MUSHIE_LAYER)), 0.5f);
	}

	@Override
	public Identifier getTexture(MushieRenderState state) {
		return TEXTURE;
	}

	@Override
	public MushieRenderState createRenderState() {
		return new MushieRenderState();
	}

	@Override
	public void updateRenderState(MushieEntity entity, MushieRenderState state, float tickProgress) {
		super.updateRenderState(entity, state, tickProgress);
		state.squish = MathHelper.lerp(tickProgress, entity.prevSquish, entity.squish);
		state.hasHat = !entity.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
	}

	/** Squash & stretch estilo slime. */
	@Override
	protected void scale(MushieRenderState state, MatrixStack matrices) {
		float g = state.squish / 1.5f;
		float h = 1.0f / (g + 1.0f);
		matrices.scale(h, 1.0f / h, h);
	}
}
