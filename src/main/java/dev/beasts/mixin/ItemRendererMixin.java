package dev.beasts.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.beasts.client.Brillo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void beasts$empieza(ItemStack s, ItemDisplayContext d, boolean zurdo, PoseStack p, MultiBufferSource b, int luz, int capa, BakedModel m, CallbackInfo c) {
        Brillo.empieza(s);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void beasts$acaba(ItemStack s, ItemDisplayContext d, boolean zurdo, PoseStack p, MultiBufferSource b, int luz, int capa, BakedModel m, CallbackInfo c) {
        Brillo.acaba();
    }
}
