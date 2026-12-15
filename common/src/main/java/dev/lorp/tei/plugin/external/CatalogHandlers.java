package dev.lorp.tei.plugin.external;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;

public final class CatalogHandlers {
   public static volatile Map<ResourceLocation, List<IRecipeTransferHandler<?, ?>>> transfer = Map.of();
   public static volatile List<IUniversalRecipeTransferHandler<?>> universal = List.of();
   public static volatile List<Entry<Class<?>, IGhostIngredientHandler<?>>> ghost = List.of();
   public static volatile List<Entry<Class<?>, IGuiContainerHandler<?>>> containers = List.of();
   public static volatile List<IGlobalGuiHandler> global = List.of();
   public static volatile List<Entry<Class<?>, IScreenHandler<?>>> screens = List.of();

   private CatalogHandlers() {
   }

   static final class Collector {
      final Map<ResourceLocation, List<IRecipeTransferHandler<?, ?>>> transfer = new LinkedHashMap<>();
      final List<IUniversalRecipeTransferHandler<?>> universal = new ArrayList<>();
      final List<Entry<Class<?>, IGhostIngredientHandler<?>>> ghost = new ArrayList<>();
      final List<Entry<Class<?>, IGuiContainerHandler<?>>> containers = new ArrayList<>();
      final List<IGlobalGuiHandler> global = new ArrayList<>();
      final List<Entry<Class<?>, IScreenHandler<?>>> screens = new ArrayList<>();

      void add(RecipeType<?> type, IRecipeTransferHandler<?, ?> handler) {
         if (type != null && handler != null) {
            this.transfer.computeIfAbsent(type.getUid(), k -> new ArrayList<>()).add(handler);
         }
      }

      IRecipeTransferRegistration transferRegistration(IJeiHelpers helpers) {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("getJeiHelpers", (p, a) -> helpers);
         h.put("getTransferHelper", (p, a) -> CatalogTransfer.HELPER);
         h.put(
            "addRecipeTransferHandler",
            (p, a) -> {
               if (a.length == 1 && a[0] instanceof IRecipeTransferInfo<?, ?> info) {
                  this.add(info.getRecipeType(), CatalogTransfer.HELPER.createUnregisteredRecipeTransferHandler(info));
               } else if (a.length == 2 && a[0] instanceof IRecipeTransferHandler<?, ?> handler) {
                  this.add((RecipeType<?>)a[1], handler);
               } else if (a.length == 7) {
                  IRecipeTransferInfo<?, ?> info = CatalogTransfer.HELPER
                     .createBasicRecipeTransferInfo((Class)a[0], (MenuType)a[1], (RecipeType)a[2], (Integer)a[3], (Integer)a[4], (Integer)a[5], (Integer)a[6]);
                  this.add(info.getRecipeType(), CatalogTransfer.HELPER.createUnregisteredRecipeTransferHandler(info));
               }

               return null;
            }
         );
         h.put("addUniversalRecipeTransferHandler", (p, a) -> {
            if (a[0] instanceof IUniversalRecipeTransferHandler<?> u) {
               this.universal.add(u);
            } else if (a[0] instanceof IRecipeTransferHandler<?, ?> r) {
               this.add(r.getRecipeType(), r);
            }

            return null;
         });
         return CatalogProxy.of(IRecipeTransferRegistration.class, h);
      }

      IGuiHandlerRegistration guiRegistration(IJeiHelpers helpers) {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("getJeiHelpers", (p, a) -> helpers);
         h.put("addGhostIngredientHandler", (p, a) -> {
            this.ghost.add(Map.entry((Class<?>)a[0], (IGhostIngredientHandler<?>)a[1]));
            return null;
         });
         h.put("addGuiContainerHandler", (p, a) -> {
            this.containers.add(Map.entry((Class<?>)a[0], (IGuiContainerHandler<?>)a[1]));
            return null;
         });
         h.put("addGenericGuiContainerHandler", (p, a) -> {
            this.containers.add(Map.entry((Class<?>)a[0], (IGuiContainerHandler<?>)a[1]));
            return null;
         });
         h.put("addGuiScreenHandler", (p, a) -> {
            this.screens.add(Map.entry((Class<?>)a[0], (IScreenHandler<?>)a[1]));
            return null;
         });
         h.put("addGlobalGuiHandler", (p, a) -> {
            this.global.add((IGlobalGuiHandler)a[0]);
            return null;
         });
         return CatalogProxy.of(IGuiHandlerRegistration.class, h);
      }

      void publish() {
         Map<ResourceLocation, List<IRecipeTransferHandler<?, ?>>> t = new LinkedHashMap<>();
         this.transfer.forEach((k, v) -> t.put(k, List.copyOf(v)));
         CatalogHandlers.transfer = t;
         CatalogHandlers.universal = List.copyOf(this.universal);
         CatalogHandlers.ghost = List.copyOf(this.ghost);
         CatalogHandlers.containers = List.copyOf(this.containers);
         CatalogHandlers.global = List.copyOf(this.global);
         CatalogHandlers.screens = List.copyOf(this.screens);
      }
   }
}
