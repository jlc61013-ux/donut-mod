package donutstream.mixin;

import donutstream.DonutStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A soft click for each thing typed into chat. Other text boxes stay silent. */
@Mixin(EditBox.class)
public abstract class TypingSoundMixin {
    @Inject(method = "insertText", at = @At("TAIL"))
    private void donutstream$click(String text, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!DonutStream.typingSounds || text.isEmpty() || !(mc.gui.screen() instanceof ChatScreen)) return;
        // Small random pitch change so it sounds less robotic.
        float pitch = 1.6f + (float) Math.random() * 0.3f;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.25f));
    }
}
