package dev.lorp.tei.lootview.core.tooltip;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.ICoreClientUtils;
import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.slf4j.Logger;

public class TooltipNodePalette {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final Map<CacheKey, TooltipNode> pool = new HashMap<>();
   private final List<TooltipNode> idToNode = new ArrayList<>();
   // TooltipNode has identity equality, so this gives the same answer as idToNode.indexOf without the linear scan.
   private final Map<TooltipNode, Integer> nodeToId = new IdentityHashMap<>();
   private int hits = 0;
   private int misses = 0;

   public TooltipNode getOrCreate(CacheKey key) {
      if (this.pool.containsKey(key)) {
         this.hits++;
         return this.pool.get(key);
      } else {
         TooltipNode newNode = new TooltipNode(key);
         this.misses++;
         this.pool.put(key, newNode);
         this.nodeToId.put(newNode, this.idToNode.size());
         this.idToNode.add(newNode);
         return newNode;
      }
   }

   public int getNodeId(TooltipNode node) {
      Integer id = this.nodeToId.get(node);
      return id != null ? id : -1;
   }

   public TooltipNode getNodeById(int id) {
      return this.idToNode.get(id);
   }

   public void encode(ICoreServerUtils<?> utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(this.idToNode.size());

      for (TooltipNode node : this.idToNode) {
         node.encode(utils, buf);
      }
   }

   public void decode(ICoreClientUtils<?, ?, ?> utils, RegistryFriendlyByteBuf buf) {
      int size = buf.readVarInt();
      List<RawTooltipNode> rawTooltipNodes = new ArrayList<>(size);
      this.idToNode.clear();
      this.nodeToId.clear();
      this.pool.clear();

      for (int i = 0; i < size; i++) {
         rawTooltipNodes.add(TooltipNode.decodeRaw(utils, buf));
      }

      for (int i = 0; i < size; i++) {
         RawTooltipNode raw = rawTooltipNodes.get(i);
         List<TooltipNode> nodeChildren = new ArrayList<>(raw.children().size());

         for (Integer id : raw.children()) {
            nodeChildren.add(this.idToNode.get(id));
         }

         TooltipNode.getOrCreate(utils.getTooltipCache(), raw.key(), raw.values(), raw.componentValue(), raw.flags(), nodeChildren);
      }
   }

   public void clear() {
      this.idToNode.clear();
      this.nodeToId.clear();
      this.pool.clear();
      this.hits = 0;
      this.misses = 0;
   }

   public void logStatistics() {
      double total = (double)(this.hits + this.misses);
      LOGGER.info("Node Statistics:");
      LOGGER.info("Total Requests: {}", (int)total);
      LOGGER.info("Hits (Reused):  {} ({})", this.hits, String.format("%.2f%%", (double)this.hits / total * 100.0));
      LOGGER.info("Misses (New):   {} ({})", this.misses, String.format("%.2f%%", (double)this.misses / total * 100.0));
   }
}
