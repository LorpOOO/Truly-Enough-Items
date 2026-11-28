package me.luligabi.amimi.common.util.render;

import brachy.modularui.drawable.SchemaRenderer;
import brachy.modularui.drawable.schema.BlockHighlight;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;
import brachy.modularui.utils.Color;
import brachy.modularui.widget.sizer.Area;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import me.luligabi.amimi.client.ClientConfig;
import me.luligabi.amimi.common.mixin.BaseSchemaRendererAccessor;
import me.luligabi.amimi.common.util.HatchColorUtils;
import me.luligabi.amimi.common.util.schema.BlockInfo;
import me.luligabi.amimi.common.util.schema.MultiblockSchemaInfo;
import me.luligabi.amimi.common.viewer.MultiblockPreviewWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;

/*
 * This file is adapted code originally part of Modular UI Modern, hosted at https://github.com/brachy84/ModularUI-Modern
 *
 * This file is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This file is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this program. If not, see
 * <https://www.gnu.org/licenses/lgpl-3.0.html>.
 */
public class MultiblockRenderer extends SchemaRenderer {

    private final Map<BlockPos, BlockInfo> structureBlocks;

    public MultiblockRenderer(MultiblockSchemaInfo.SchemaData schemaData) {
        super(schemaData.mapSchema());
        this.structureBlocks = schemaData.structureBlocks();
        this.addHighlightCache(this.structureBlocks);
        this.highlightRenderer(new BlockHighlight(Color.withAlpha(Color.WHITE.main, 0.2f), 1));
    }

    // ModularUI builds the model view matrix with lookAt (rotation + camera translation), while the
    // chunk offset, world render pose and projection rebuild already subtract the camera position, so geometry gets
    // translated twice and appears focused on the wrong block. Strip the translation from the model view matrix
    // and rebuild the ray trace projection accordingly.
    //
    // probably related to https://github.com/brachy84/modularUI-Modern/issues/65
    @Override
    protected void setupCamera(final int width, final int height) {
        super.setupCamera(width, height);
        final Vector3f cameraPos = camera().pos();
        RenderSystem.getModelViewStack().translate(cameraPos);
        RenderSystem.applyModelViewMatrix();
        projection().set(RenderSystem.getProjectionMatrix())
                .mul(RenderSystem.getModelViewMatrix())
                .translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
    }

    @Override
    public void draw(final GuiContext context,
                     final int x,
                     final int y,
                     final int width,
                     final int height,
                     final WidgetTheme widgetTheme) {
        final int mouseX = context.getMouseX();
        final int mouseY = context.getMouseY();

        context.getGraphics().flush();
        context.graphicsPose().pushPose();

        final Matrix4f pose = context.getLastGraphicsPose();
        final Vector3f min = pose.transformPosition(x, y, 0, new Vector3f());
        final Vector3f max = pose.transformPosition(x + width, y + height, 0, new Vector3f());
        final int vx = Mth.floor(Math.min(min.x, max.x));
        final int vy = Mth.floor(Math.min(min.y, max.y));
        final int vw = Mth.ceil(Math.abs(max.x - min.x));
        final int vh = Mth.ceil(Math.abs(max.y - min.y));
        ((BaseSchemaRendererAccessor) this).getViewport().calculateOpenGLViewportFromRectangle(vx, vy, vw, vh);
        ((BaseSchemaRendererAccessor) this).getViewport().applyViewport();

        onSetupCamera();
        setupCamera(width, height);
        renderWorld(context.getGraphics().bufferSource(), context.getRenderPartialTicks());

        final PoseStack cameraPoseStack = this.createWorldRenderPose();
        BlockHitResult result = null;
        if (doRayTrace() || captureDebugInfo()) {
            if (Area.isInside(x, y, width, height, mouseX, mouseY)) {
                result = rayTrace(mouseX, mouseY, width, height);
            }
            if (result == null || result.getType() != HitResult.Type.BLOCK) {
                if (this.lastRayTrace() != null) {
                    onRayTraceFailed();
                }
            } else {
                onSuccessfulRayTrace(cameraPoseStack, result);
            }
            ((BaseSchemaRendererAccessor) this).setLastRayTrace(result);
        }

        if (MultiblockPreviewWidget.isRenderHatches()) {
            final boolean uniqueColors = ClientConfig.INSTANCE.uniqueHatchColors.getAsBoolean();
            final Vector3f cameraPos = camera().pos();
            for (final Map.Entry<BlockPos, BlockInfo> blocks : structureBlocks.entrySet()) {
                if (blocks.getValue().getColor() == null) continue;
                if (!this.renderFilter().shouldRender(blocks.getKey(), null)) continue;

                final CulledBlockHighlight highlight = uniqueColors ?
                    highlightCache.getOrDefault(blocks.getValue().getColor(), defaultHighlight) :
                    defaultHighlight;

                highlight.renderHighlight(cameraPoseStack, blocks.getKey(), null, cameraPos);
            }
        }

        resetCamera();

        context.graphicsPose().popPose();

        if (this.captureDebugInfo()) {
            drawProjectedBlockPos(context.getGraphics(), width, height);
        }
    }

    private void addHighlightCache(final Map<BlockPos, BlockInfo> structureBlocks) {
        if (structureBlocks == null) return;
        for (final BlockInfo info : structureBlocks.values()) {
            if (info.getColor() == null) continue;
            highlightCache.computeIfAbsent(info.getColor(), hc -> {
                return new CulledBlockHighlight(Color.withAlpha(info.getColor(), 0.9f), true, 1 / 16f);
            });
        }
    }

    private static final CulledBlockHighlight defaultHighlight = new CulledBlockHighlight(Color.withAlpha(HatchColorUtils.DEFAULT_COLOR, 0.9f), true, 1 / 16f);
    private static final Map<Integer, CulledBlockHighlight> highlightCache = new HashMap<>();

}
