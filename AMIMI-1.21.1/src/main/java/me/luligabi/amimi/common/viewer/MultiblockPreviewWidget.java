package me.luligabi.amimi.common.viewer;

import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.drawable.GuiTextures;
import brachy.modularui.integration.recipeviewer.RecipeSlotRole;
import brachy.modularui.integration.recipeviewer.RecipeViewerSlotWidget;
import brachy.modularui.utils.Alignment;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widget.scroll.HorizontalScrollData;
import brachy.modularui.widgets.*;
import brachy.modularui.widgets.dynamic.DynamicHandler;
import brachy.modularui.widgets.dynamic.DynamicWidget;
import brachy.modularui.widgets.layout.Flow;
import com.mojang.datafixers.util.Pair;
import guideme.Guide;
import guideme.PageAnchor;
import guideme.internal.GuideMEClient;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import me.luligabi.amimi.client.ClientConfig;
import me.luligabi.amimi.common.AMIMI;
import me.luligabi.amimi.common.util.Lang;
import me.luligabi.amimi.common.util.render.MultiblockRenderer;
import me.luligabi.amimi.common.util.MultiblockSet;
import me.luligabi.amimi.common.util.render.widget.SuppliedLayerButton;
import me.luligabi.amimi.common.util.schema.MultiblockSchemaInfo;
import me.luligabi.amimi.common.util.render.widget.SuppliedUITexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/*
 * This file is adapted code originally part of GregTech:CEu, hosted at https://github.com/GregTechCEu/GregTech-Modern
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
@Accessors(chain = true)
public class MultiblockPreviewWidget extends ParentWidget<MultiblockPreviewWidget> {

    private final MultiblockSet multiblockDefinition;
    private final int width;
    private final int height;

    private final DynamicHandler schemaHandler = new DynamicHandler();
    private final DynamicHandler partsHandler = new DynamicHandler();

    @Getter
    @Setter
    private MultiblockSchemaInfo multiblockSchemaInfo;

    @Getter
    private static boolean renderHatches = true;

    private int activeIndex = -1;

    private @Nullable SuppliedLayerButton layerButton;

    public MultiblockPreviewWidget(final MultiblockSet definition,
                                   final MultiblockSchemaInfo schemaInfo,
                                   final int width,
                                   final int height) {
        this.multiblockDefinition = definition;
        this.width = width;
        this.height = height;
        if (!AMIMI.isClientThread()) return;

        this.multiblockSchemaInfo = schemaInfo == null ? new MultiblockSchemaInfo() : schemaInfo;
        this.initSchemas();
        this.changeViewedShape(true, false);

        this.schemaHandler.widgetProvider(() -> this.multiblockSchemaInfo.getMultiSchema());
        this.partsHandler.widgetProvider(() -> new ListWidget<>()
            .width(this.width)
            .height(22)
            .scrollDirection(new HorizontalScrollData())
            .children(
                this.multiblockSchemaInfo.getSchema(this.activeIndex).blockCounts(),
                blocks -> {
                    final ItemStack stack = new ItemStack(blocks.getFirst(), blocks.getSecond());

                    return Flow.row()
                        .coverChildrenWidth()
                        .height(18)
                        .top(0)
                        .marginRight(4)
                        .crossAxisAlignment(Alignment.CrossAxis.CENTER)
                        .child(
                            RecipeViewerSlotWidget.create(ItemStack.class)
                                .recipeSlotRole(RecipeSlotRole.OUTPUT)
                                .value(stack)
                                .background(IDrawable.EMPTY)
                                .size(16)
                                .tooltip(r -> r.addFromItem(stack))
                        );
                })
        );

        this.size(this.width + 8, this.height + 22 + 12)
            .padding(4)
            .child(
                Flow.row()
                    .coverChildren()
                    .crossAxisAlignment(Alignment.CrossAxis.START)
                    .child(
                        Flow.col()
                            .name("main")
                            .coverChildren()
                            .child(new DynamicWidget<>()
                                .name("schema_view")
                                .coverChildrenWidth()
                                .coverChildrenHeight()
                                .clientOnlyHandler(this.schemaHandler))
                            .child(new DynamicWidget<>()
                                .name("parts_view")
                                .width(this.width)
                                .height(22)
                                .leftRel(0)
                                .clientOnlyHandler(this.partsHandler))
                    )
                    .child(
                        Flow.col()
                            .name("buttons")
                            .coverChildren()
                            .decoration()
                            .top(0)
                            .right(0)
                            .childIf(
                                ClientConfig.INSTANCE.enableOpenGuidePageButton.getAsBoolean() && this.multiblockSchemaInfo.getGuidePage() != null,
                                () -> new ButtonWidget<>()
                                    .onMousePressed((c, b) -> {
                                        final Pair<Guide, PageAnchor> guidePage = this.multiblockSchemaInfo.getGuidePage();
                                        GuideMEClient.openGuideAtAnchor(guidePage.getFirst(), guidePage.getSecond());
                                        return true;
                                    })
                                    .overlay(GuiTextures.HELP)
                                    .tooltip(r -> r.addLine(Lang.OPEN_GUIDE.text()))
                            )
                            .child(
                                new ButtonWidget<>()
                                    .onMousePressed((c, b) -> {
                                        renderHatches = !renderHatches;
                                        return true;
                                    })
                                    .overlay(new SuppliedUITexture(() -> renderHatches ? GuiTextures.VISIBLE : GuiTextures.INVISIBLE))
                                    .tooltipDynamic(r -> {
                                        r.addLine((renderHatches ? Lang.HIDE_HATCH_PLACEMENTS : Lang.SHOW_HATCH_PLACEMENTS).text());
                                    }).tooltipAutoUpdate(true)
                            )
                            .childIf(
                                this.multiblockSchemaInfo.schemaSize() > 1,
                                () -> new ButtonWidget<>()
                                    .onMousePressed((c, b) -> {
                                        this.changeViewedShape(false, !Screen.hasShiftDown());
                                        return true;
                                    })
                                    .overlay(new SuppliedUITexture(() -> Screen.hasShiftDown() ? GuiTextures.LEFTLOAD : GuiTextures.RIGHTLOAD))
                                    .tooltipDynamic(r -> {
                                        r.addLine((Screen.hasShiftDown() ? Lang.SHOW_PREVIOUS_SHAPE : Lang.SHOW_NEXT_SHAPE).text());
                                    }).tooltipAutoUpdate(true)
                            )
                            .child(this.layerButton = new SuppliedLayerButton(
                                () -> this.multiblockSchemaInfo,
                                () -> this.activeIndex
                            ))
                    )
            );
    }

    private void initSchemas() {
        this.multiblockSchemaInfo.initSchemas(multiblockDefinition);
    }

    private void changeViewedShape(final boolean init,
                                   final boolean forward) {
        final int schemaSize = this.multiblockSchemaInfo.schemaSize();
        if (!init && schemaSize == 1) return;

        final int previousIndex = this.activeIndex;
        if (init) {
            this.activeIndex = 0;
        } else {
            if (forward) {
                this.activeIndex = (this.activeIndex + 1) % schemaSize;
            } else {
                this.activeIndex = (this.activeIndex - 1 + schemaSize) % schemaSize;
            }
        }
        final MultiblockSchemaInfo.SchemaData data = this.multiblockSchemaInfo.getSchema(this.activeIndex);

        final float yaw;
        final float pitch;
        float scale = data.scale();
        if (this.multiblockSchemaInfo.getMultiSchema() != null) {
            yaw = this.multiblockSchemaInfo.getMultiSchema().getYaw();
            pitch = this.multiblockSchemaInfo.getMultiSchema().getPitch();

            // keep scale if tiers are the same size (i.e. EBF),
            // restore schema's scale if not (i.e. distillation tower)
            if (previousIndex != -1) {
                final MultiblockSchemaInfo.SchemaData previousData = this.multiblockSchemaInfo.getSchema(previousIndex);

                if (previousData.structureBlocks().size() == data.structureBlocks().size()) {
                    scale = previousData.scale();
                }
            }
        } else {
            yaw = MultiblockSchemaInfo.PREVIEW_YAW;
            pitch = MultiblockSchemaInfo.PREVIEW_PITCH;
            scale = data.scale();
        }

        this.multiblockSchemaInfo.setRenderer(new MultiblockRenderer(data));
        if (this.layerButton != null) {
            this.layerButton.reset();
        }
        final SchemaWidget schema = this.multiblockSchemaInfo.getRenderer().asWidget()
            .tooltipDynamic(text -> {
                BlockHitResult hit = this.multiblockSchemaInfo.getRenderer().lastRayTrace();
                if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                    final List<Component> tooltip = data.structureBlocks().get(hit.getBlockPos()).getTooltip();
                    if (tooltip != null) {
                        tooltip.forEach(text::addLine);
                    }
                }
            }).tooltipAutoUpdate(true)
            .size(this.width, this.height)
            .yaw(yaw)
            .pitch(pitch)
            .scale(scale);

        this.multiblockSchemaInfo.setMultiSchema(schema);
        this.refreshViewWidget();
    }

    private void refreshViewWidget() {
        if (partsHandler != null) {
            this.partsHandler.notifyUpdate();
        }
        if (this.multiblockSchemaInfo.getRenderer() != null) {
            this.multiblockSchemaInfo.getRenderer().notifyRecompile();
            this.schemaHandler.notifyUpdate();
        }
    }

}