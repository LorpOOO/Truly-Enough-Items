package dev.lorp.tei.lootview.plugin.common.nodes;

import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.ListNode;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;

public abstract class CompositeNode extends ListNode {
   public CompositeNode(List<IDataNode> children) {
      children.forEach(this::addChildren);
   }

   public CompositeNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
   }
}
