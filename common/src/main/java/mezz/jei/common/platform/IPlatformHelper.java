package mezz.jei.common.platform;

public interface IPlatformHelper {
   IPlatformFluidHelperInternal<?> getFluidHelper();

   IPlatformRenderHelper getRenderHelper();

   IPlatformRecipeHelper getRecipeHelper();
}
