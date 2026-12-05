package dev.lorp.tei.lootview.neoforge.datagen;

import dev.lorp.tei.lootview.datagen.FakeLootProvider;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public class DataGeneration {
   public static void generate(GatherDataEvent event) {
      DataGenerator generator = event.getGenerator();
      PackOutput packOutput = generator.getPackOutput();
      CompletableFuture<Provider> lookupProvider = event.getLookupProvider();
      generator.addProvider(event.includeClient(), new LanguageProvider(packOutput, "en_us"));
      generator.addProvider(event.includeServer(), new FakeLootProvider(packOutput, lookupProvider));
   }
}
