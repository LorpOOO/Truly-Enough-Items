package dev.lorp.tei.lootview.api;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.CoreListNode;
import dev.lorp.tei.lootview.core.tooltip.TooltipContext;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.slf4j.Logger;

public abstract class ListNode extends CoreListNode<IServerUtils, IDataNode, IClientUtils> implements IDataNode {
   private static final Logger LOGGER = LogUtils.getLogger();

   public ListNode() {
   }

   public ListNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
   }

   public final void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      List<IDataNode> nodes = this.nodes();
      int countIndex = buf.writerIndex();
      int successfulNodes = 0;
      buf.writeInt(nodes.size());

      for (IDataNode node : nodes) {
         int startOfNode = buf.writerIndex();

         try {
            buf.writeResourceLocation(node.getId());
            node.encode(utils, buf);
            successfulNodes++;
         } catch (Throwable var10) {
            buf.writerIndex(startOfNode);
            LOGGER.warn("Failed to write node in {}", TooltipContext.get(), var10);
         }
      }

      if (successfulNodes != nodes.size()) {
         int endIndex = buf.writerIndex();
         buf.writerIndex(countIndex);
         buf.writeInt(successfulNodes);
         buf.writerIndex(endIndex);
      }

      this.encodeNode(utils, buf);
   }
}
