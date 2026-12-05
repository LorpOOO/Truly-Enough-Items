package dev.lorp.tei.lootview.configuration;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

public abstract class LootCategory<T> {
   private final ResourceLocation key;
   private final Item icon;
   private final LootCategory.Type type;
   private final boolean hide;
   private final List<Ingredient> catalysts;

   public LootCategory(ResourceLocation key, Item icon, LootCategory.Type type, boolean hide, List<Ingredient> catalysts) {
      this.key = key;
      this.icon = icon;
      this.type = type;
      this.hide = hide;
      this.catalysts = catalysts;
   }

   public abstract boolean validate(T var1);

   @Override
   public boolean equals(Object o) {
      if (o != null && this.getClass() == o.getClass()) {
         LootCategory<?> that = (LootCategory<?>)o;
         return Objects.equals(this.key, that.key) && this.type == that.type;
      } else {
         return false;
      }
   }

   @Override
   public int hashCode() {
      return Objects.hash(this.key, this.type);
   }

   public ResourceLocation getKey() {
      return this.key;
   }

   public Item getIcon() {
      return this.icon;
   }

   public LootCategory.Type getType() {
      return this.type;
   }

   public boolean isHidden() {
      return this.hide;
   }

   public List<Ingredient> getCatalysts() {
      return this.catalysts;
   }

   public static enum Type {
      BLOCK,
      ENTITY,
      GAMEPLAY,
      TRADE;
   }
}
