package me.luligabi.amimi.common.util;


import aztech.modern_industrialization.compat.rei.machines.ReiMachineRecipes;
import aztech.modern_industrialization.machines.multiblocks.ShapeTemplate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.*;
import java.util.stream.Collectors;

public record MultiblockSet(ResourceLocation machine,
                            List<ShapeTemplate> shapeTemplates,
                            Set<Ingredient> materials) {

    public ResourceLocation getCategoryId() {
        final ResourceLocation id = this.machine();
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "/multi_info/" + id.getPath());
    }

    public static List<MultiblockSet> fromShapes(final List<ReiMachineRecipes.MultiblockShape> shapes,
                                                 final RegistryAccess registries) {
        return shapes.stream()
            .sorted(Comparator.comparing(
                ReiMachineRecipes.MultiblockShape::alternative,
                Comparator.nullsFirst(String::compareTo)
            ))
            .collect(Collectors.groupingBy(
                ReiMachineRecipes.MultiblockShape::machine,
                LinkedHashMap::new,
                Collectors.mapping(ReiMachineRecipes.MultiblockShape::shapeTemplate, Collectors.toList())
            ))
            .entrySet().stream()
            .map(entry -> {
                final Set<Ingredient> materials = entry.getValue().stream()
                    .flatMap(template -> template.simpleMembers.values().stream())
                    .map(member -> member.getItemPreviewState(registries))
                    .filter(state -> !state.isEmpty())
                    .collect(Collectors.toCollection(LinkedHashSet::new));

                return new MultiblockSet(entry.getKey(), entry.getValue(), materials);
            })
            .toList();
    }
}
