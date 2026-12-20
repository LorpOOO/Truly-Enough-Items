package dev.lorp.tei.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.RecipeTreeScreen;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class TeiCommands {
   private TeiCommands() {
   }

   public static <S> LiteralArgumentBuilder<S> build() {
      SuggestionProvider<S> recipes = (ctx, b) -> SharedSuggestionProvider.suggestResource(
         IndexManager.get().displays().stream().map(TeiDisplay::id).filter(Objects::nonNull), b
      );
      SuggestionProvider<S> items = (ctx, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b);
      SuggestionProvider<S> itemRecipes = (ctx, b) -> {
         ItemStack stack = item(ctx);
         return stack.isEmpty()
            ? b.buildFuture()
            : SharedSuggestionProvider.suggestResource(IndexManager.get().recipesFor(stack).stream().map(TeiDisplay::id).filter(Objects::nonNull), b);
      };
      return LiteralArgumentBuilder.<S>literal("tei")
         .then(
            LiteralArgumentBuilder.<S>literal("why")
               .then(RequiredArgumentBuilder.<S, String>argument("item", StringArgumentType.greedyString()).executes(ctx -> TeiWhy.run(StringArgumentType.getString(ctx, "item"))))
         )
         .then(
            LiteralArgumentBuilder.<S>literal("view")
               .then(
                  LiteralArgumentBuilder.<S>literal("recipe")
                     .then(RequiredArgumentBuilder.<S, ResourceLocation>argument("id", ResourceLocationArgument.id()).suggests(recipes).executes(TeiCommands::viewRecipe))
               )
               .then(LiteralArgumentBuilder.<S>literal("tree").executes(ctx -> {
                  later(() -> Minecraft.getInstance().setScreen(new RecipeTreeScreen(null)));
                  return 1;
               }))
         )
         .then(
            LiteralArgumentBuilder.<S>literal("tree")
               .then(
                  LiteralArgumentBuilder.<S>literal("goal")
                     .then(RequiredArgumentBuilder.<S, ResourceLocation>argument("item", ResourceLocationArgument.id()).suggests(items).executes(TeiCommands::goal))
               )
               .then(
                  LiteralArgumentBuilder.<S>literal("resolution")
                     .then(
                        RequiredArgumentBuilder.<S, ResourceLocation>argument("item", ResourceLocationArgument.id())
                           .suggests(items)
                           .then(
                              RequiredArgumentBuilder.<S, ResourceLocation>argument("recipe", ResourceLocationArgument.id())
                                 .suggests(itemRecipes)
                                 .executes(TeiCommands::resolution)
                           )
                     )
               )
         );
   }

   private static <S> ItemStack item(CommandContext<S> ctx) {
      try {
         ResourceLocation id = ctx.getArgument("item", ResourceLocation.class);
         return BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
      } catch (IllegalArgumentException e) {
         return ItemStack.EMPTY;
      }
   }

   private static <S> int viewRecipe(CommandContext<S> ctx) {
      ResourceLocation id = ctx.getArgument("id", ResourceLocation.class);
      TeiDisplay d = IndexManager.get().byRecipeId(id);
      if (d == null) {
         fail(Component.translatable("tei.command.no_recipe", id.toString()));
         return 0;
      }

      later(() -> RecipeScreen.openDisplays(List.of(d)));
      return 1;
   }

   private static <S> int goal(CommandContext<S> ctx) {
      ItemStack stack = item(ctx);
      if (stack.isEmpty()) {
         fail(Component.translatable("tei.command.no_item", ctx.getArgument("item", ResourceLocation.class).toString()));
         return 0;
      }

      TeiDisplay d = treeRecipe(IndexManager.get(), stack);
      if (d == null) {
         fail(Component.translatable("tei.command.no_tree_recipe", stack.getHoverName()));
         return 0;
      }

      RecipeTreeScreen.setGoal(d, stack);
      say(Component.translatable("tei.command.goal_set", stack.getHoverName()));
      return 1;
   }

   private static <S> int resolution(CommandContext<S> ctx) {
      ItemStack stack = item(ctx);
      ResourceLocation id = ctx.getArgument("recipe", ResourceLocation.class);
      if (stack.isEmpty()) {
         fail(Component.translatable("tei.command.no_item", ctx.getArgument("item", ResourceLocation.class).toString()));
         return 0;
      }

      TeiDisplay d = IndexManager.get().byRecipeId(id);
      if (d == null) {
         fail(Component.translatable("tei.command.no_recipe", id.toString()));
         return 0;
      }

      RecipeTreeScreen.setResolution(stack.getItem(), d);
      say(Component.translatable("tei.command.resolution_set", stack.getHoverName(), id.toString()));
      return 1;
   }

   private static TeiDisplay treeRecipe(RecipeIndex index, ItemStack stack) {
      ResourceLocation def = DefaultRecipes.get(stack);
      TeiDisplay d = def == null ? null : index.byRecipeId(def);
      if (d != null) {
         return d;
      }

      for (TeiDisplay r : index.recipesFor(stack)) {
         if (r.usableForRecipeTree()) {
            return r;
         }
      }

      return null;
   }

   private static void later(Runnable r) {
      Minecraft mc = Minecraft.getInstance();
      mc.tell(r);
   }

   private static void say(Component c) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.displayClientMessage(Component.literal("[TEI] ").append(c), false);
      }
   }

   private static void fail(Component c) {
      say(c.copy().withStyle(ChatFormatting.RED));
   }
}
