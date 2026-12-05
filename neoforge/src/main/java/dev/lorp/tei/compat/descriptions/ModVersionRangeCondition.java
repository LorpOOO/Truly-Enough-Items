package dev.lorp.tei.compat.descriptions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.ICondition.IContext;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

public record ModVersionRangeCondition(String modid, String versionRange) implements ICondition {
   public static final MapCodec<ModVersionRangeCondition> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
               Codec.STRING.fieldOf("modid").forGetter(ModVersionRangeCondition::modid),
               Codec.STRING.fieldOf("versionRange").forGetter(ModVersionRangeCondition::versionRange)
            )
            .apply(i, ModVersionRangeCondition::new)
   );

   public boolean test(IContext context) {
      return ModList.get().getModContainerById(this.modid).map(c -> {
         try {
            return VersionRange.createFromVersionSpec(this.versionRange).containsVersion(c.getModInfo().getVersion());
         } catch (InvalidVersionSpecificationException var3) {
            return false;
         }
      }).orElse(false);
   }

   public MapCodec<? extends ICondition> codec() {
      return CODEC;
   }
}
