package me.luligabi.amimi.common.util.render.widget;

import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.GuiTextures;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;
import brachy.modularui.widgets.ButtonWidget;
import me.luligabi.amimi.common.util.Lang;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.datafixers.util.Pair;
import me.luligabi.amimi.common.util.schema.MultiblockSchemaInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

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
public class SuppliedLayerButton extends ButtonWidget<SuppliedLayerButton> {

    private final Supplier<MultiblockSchemaInfo> info;
    private final Supplier<Integer> activeIndex;
    private int minLayer;
    private int maxLayer;
    private int currentLayer = Integer.MIN_VALUE;

    public void reset() {
        final Pair<BlockPos, BlockPos> bounds = info.get().getSchema(activeIndex.get()).mapSchema().getBounds();
        this.minLayer = bounds.getFirst().getY();
        this.maxLayer = Math.max(bounds.getSecond().getY() - 1, minLayer);
        this.currentLayer = Integer.MIN_VALUE;
        info.get().getRenderer().updateRenderFilter((blockPos, blockInfo) ->
                currentLayer == Integer.MIN_VALUE || currentLayer >= blockPos.getY());
    }

    private int nextLayer(boolean previous) {
        int next;
        if (previous) {
            next = currentLayer == Integer.MIN_VALUE ? maxLayer : currentLayer - 1;
        } else {
            next = currentLayer == Integer.MIN_VALUE ? minLayer : currentLayer + 1;
        }
        return next > maxLayer || next < minLayer ? Integer.MIN_VALUE : next;
    }

    public SuppliedLayerButton(Supplier<MultiblockSchemaInfo> info, Supplier<Integer> activeIndex) {
        this.info = info;
        this.activeIndex = activeIndex;
        reset();
        this.overlay(new LayerButtonOverlay(() -> currentLayer));
        this.tooltipDynamic(r -> {
            final boolean previous = Screen.hasShiftDown();
            final int next = this.nextLayer(previous);
            r.addLine(next == Integer.MIN_VALUE ? Lang.ALL_LAYERS.text() : Lang.LAYERS.text(next));
        }).tooltipAutoUpdate(true);

        this.onMousePressed((context, button) -> {
            if (button != 0) return false;
            if (!Screen.hasShiftDown()) {
                if (currentLayer == Integer.MIN_VALUE) {
                    currentLayer = minLayer;
                } else {
                    currentLayer++;
                }
            } else {
                if (currentLayer == Integer.MIN_VALUE) {
                    currentLayer = maxLayer;
                } else {
                    currentLayer--;
                }
            }
            if (currentLayer > maxLayer || currentLayer < minLayer) {
                currentLayer = Integer.MIN_VALUE;
            }
            info.get().getRenderer().notifyRecompile();
            return true;
        });
    }

    public class LayerButtonOverlay implements IDrawable {

        final Supplier<Integer> layer;

        public LayerButtonOverlay(final Supplier<Integer> layer) {
            this.layer = layer;
        }

        @Override
        public void draw(GuiContext context, int x, int y, int width, int height, WidgetTheme widgetTheme) {
            final IDrawable overlay;
            if (layer.get() == Integer.MIN_VALUE) {
                overlay = GuiTextures.BLOCK;
            } else {
                overlay = Text.dynamic(() -> Component.literal(Integer.toString(currentLayer)));
            }

            overlay.draw(context, x, y, width, height, widgetTheme);
        }
    }

}
