package dev.lorp.tei.plugin.external;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class ExternalViewerPlugin implements ITeiPlugin {
   private static volatile CatalogPlugin catalogBridge;
   private final CatalogPlugin catalog = new CatalogPlugin();
   private final WidgetPlugin widget = new WidgetPlugin();
   private RegistryAccess access;
   private int phase;
   private boolean catalogOk = true;
   private boolean widgetOk = true;

   public ExternalViewerPlugin() {
      catalogBridge = this.catalog;
   }

   @Nullable
   static ITeiPlugin catalog() {
      return catalogBridge;
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("external_viewer");
   }

   @Override
   public int priority() {
      return 500;
   }

   @Override
   public List<ItemStack> extraListStacks() {
      List<ItemStack> out = new ArrayList<>();
      if (this.catalogOk) {
         out.addAll(this.catalog.extraListStacks());
      }

      if (this.widgetOk) {
         out.addAll(this.widget.extraListStacks());
      }

      return out;
   }

   @Override
   public void prepare(RegistryAccess access) {
      this.access = access;
      this.phase = 0;
      this.catalogOk = true;
      this.widgetOk = true;
      this.startCatalog();
   }

   private void startCatalog() {
      try {
         this.catalog.prepare(this.access);
      } catch (Throwable var2) {
         this.catalogOk = false;
         TrulyEnoughItems.LOGGER.error("[TEI] Category bridge failed to prepare", var2);
         this.startWidget();
      }
   }

   private void startWidget() {
      this.phase = 1;

      try {
         this.widget.prepare(this.access);
      } catch (Throwable var2) {
         this.widgetOk = false;
         TrulyEnoughItems.LOGGER.error("[TEI] Widget bridge failed to prepare", var2);
      }
   }

   @Override
   public boolean prepareStep(long deadlineNs) {
      if (this.phase == 0) {
         boolean done = true;
         if (this.catalogOk) {
            try {
               done = this.catalog.prepareStep(deadlineNs);
            } catch (Throwable var5) {
               this.catalogOk = false;
               TrulyEnoughItems.LOGGER.error("[TEI] Category bridge failed while preparing", var5);
            }
         }

         if (done) {
            this.startWidget();
         }

         return false;
      } else if (this.phase == 1) {
         if (!this.widgetOk) {
            this.phase = 2;
            return true;
         }

         try {
            if (this.widget.prepareStep(deadlineNs)) {
               this.phase = 2;
               return true;
            }

            return false;
         } catch (Throwable var4) {
            this.widgetOk = false;
            this.phase = 2;
            TrulyEnoughItems.LOGGER.error("[TEI] Widget bridge failed while preparing", var4);
            return true;
         }
      } else {
         return true;
      }
   }

   @Override
   public void register(TeiRegistry registry) {
      if (this.catalogOk) {
         try {
            this.catalog.register(registry);
         } catch (Throwable var4) {
            TrulyEnoughItems.LOGGER.error("[TEI] Category bridge failed to register recipes", var4);
         }
      }

      if (this.widgetOk) {
         try {
            this.widget.register(registry);
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.error("[TEI] Widget bridge failed to register recipes", var3);
         }
      }
   }

   @Override
   public void clear() {
      try {
         this.catalog.clear();
      } catch (Throwable var3) {
         TrulyEnoughItems.LOGGER.error("[TEI] Category bridge failed to clear", var3);
      }

      try {
         this.widget.clear();
      } catch (Throwable var2) {
         TrulyEnoughItems.LOGGER.error("[TEI] Widget bridge failed to clear", var2);
      }
   }
}
