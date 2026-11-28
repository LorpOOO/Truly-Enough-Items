package com.yanny.aci.tooltip;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public record RawTooltipNode(@Nullable String key, @Nullable String[] values, @Nullable Component componentValue, short flags, List<Integer> children) {
}
