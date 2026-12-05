package dev.lorp.tei.lootview.core.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class CoreListNode<TServerUtils extends ICoreServerUtils<?>, TDataNode extends ICoreDataNode<TServerUtils>, TClientUtils extends ICoreClientUtils<TDataNode, ?, TClientUtils>>
   implements ICoreDataNode<TServerUtils> {
   @Nullable
   private List<TDataNode> nodes;

   public CoreListNode() {
   }

   public CoreListNode(TClientUtils utils, RegistryFriendlyByteBuf buf) {
      int count = buf.readInt();
      if (count == 0) {
         this.nodes = Collections.emptyList();
      } else if (count == 1) {
         this.nodes = Collections.singletonList(utils.getDataNodeFactory(buf.readResourceLocation()).apply(utils, buf));
      } else {
         this.nodes = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            this.nodes.add(utils.getDataNodeFactory(buf.readResourceLocation()).apply(utils, buf));
         }

         Collections.sort(this.nodes);
         this.nodes = Collections.unmodifiableList(this.nodes);
      }
   }

   @NotNull
   public List<TDataNode> nodes() {
      return Objects.requireNonNullElse(this.nodes, Collections.emptyList());
   }

   public void addChildren(TDataNode node) {
      if (this.nodes == null) {
         this.nodes = new ArrayList<>();
      }

      this.nodes.add(node);
   }

   public void optimizeList() {
      if (this.nodes != null && !this.nodes.isEmpty()) {
         for (TDataNode node : this.nodes) {
            if (node instanceof CoreListNode<?, ?, ?> listNode) {
               listNode.optimizeList();
            }
         }

         this.nodes.removeIf(nodex -> nodex instanceof CoreListNode<?, ?, ?> listNodex ? listNodex.nodes().isEmpty() : false);
         if (this.nodes.isEmpty()) {
            this.nodes = null;
         }
      }
   }

   public abstract void encodeNode(TServerUtils var1, RegistryFriendlyByteBuf var2);
}
