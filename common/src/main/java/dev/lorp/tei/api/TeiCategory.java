package dev.lorp.tei.api;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record TeiCategory(ResourceLocation id, Component title, ItemStack icon, int width, int height, List<ItemStack> workstations, int order) {
   public TeiCategory(ResourceLocation id, Component title, ItemStack icon, int width, int height, List<ItemStack> workstations, int order) {
      workstations = List.copyOf(workstations);
      this.id = id;
      this.title = title;
      this.icon = icon;
      this.width = width;
      this.height = height;
      this.workstations = workstations;
      this.order = order;
   }

   public Component title() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return m != null && m.title() != null ? m.title() : this.title;
   }

   public ItemStack icon() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return m != null && m.icon() != null ? m.icon() : this.icon;
   }

   public int width() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return m != null && m.width() != null ? m.width() : this.width;
   }

   public int height() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return m != null && m.height() != null ? m.height() : this.height;
   }

   public int order() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return m != null && m.order() != null ? m.order() : this.order;
   }

   public List<ItemStack> workstations() {
      TeiMenus.Menu m = TeiMenus.get(this.id);
      return CategoryWorkstations.merge(this.id, m != null && m.workstations() != null ? m.workstations() : this.workstations);
   }

   @Override
   public boolean equals(Object o) {
      return this == o || o instanceof TeiCategory c && this.id.equals(c.id);
   }

   @Override
   public int hashCode() {
      return this.id.hashCode();
   }

   public String translationKey() {
      return "tei.category." + this.id.getNamespace() + "." + this.id.getPath().replace('/', '.');
   }
}
