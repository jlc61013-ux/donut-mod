package donutstream.mixin;

import donutstream.DonutStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws your own body the way the game draws an invisible teammate: see-through. */
@Mixin(LivingEntityRenderer.class)
public abstract class GlassPlayerMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void donutstream$glass(LivingEntity entity, LivingEntityRenderState state, float tick, CallbackInfo ci) {
        // Only ever your own character, never other players.
        if (DonutStream.glass && entity == Minecraft.getInstance().player) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
        }
    }
}
