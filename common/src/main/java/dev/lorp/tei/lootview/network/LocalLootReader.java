package dev.lorp.tei.lootview.network;

import dev.lorp.tei.lootview.manager.LootServerRegistry;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class LocalLootReader extends AbstractServer {
   private final LootServerRegistry registry;
   private final Level level;
   private final Deque<EntityType<?>> waiting = new ArrayDeque<>();
   private final Map<EntityType<?>, List<Entity>> made = new IdentityHashMap<>();

   public LocalLootReader(LootServerRegistry registry, Level level, Set<ResourceLocation> tables) {
      this.registry = registry;
      this.level = level;
      for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
         if (type != EntityType.PLAYER && (tables.contains(type.getDefaultLootTable().location()) || registry.hasEntityVariants(type))) {
            this.waiting.add(type);
         }
      }
   }

   public boolean createEntities(long nanos) {
      long end = System.nanoTime() + nanos;
      while (!this.waiting.isEmpty() && System.nanoTime() < end) {
         EntityType<?> type = this.waiting.poll();
         this.made.put(type, this.registry.createEntities(type, this.level));
      }

      return this.waiting.isEmpty();
   }

   @Override
   protected List<Entity> entitiesOf(LootServerRegistry serverRegistry, EntityType<?> type, Level level) {
      List<Entity> ready = this.made.remove(type);
      return ready != null ? ready : super.entitiesOf(serverRegistry, type, level);
   }

   @Override
   protected void sendStartMessage(ServerPlayer player, StartMessage message) {
   }

   @Override
   protected void sendLootDataChunkMessage(ServerPlayer player, LootDataChunkMessage message) {
   }

   @Override
   protected void sendDoneMessage(ServerPlayer player, DoneMessage message) {
   }
}
