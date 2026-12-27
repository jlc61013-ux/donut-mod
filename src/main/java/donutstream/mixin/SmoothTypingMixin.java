package donutstream.mixin;

import donutstream.DonutStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An underline that glides along behind the cursor as you type. */
@Mixin(EditBox.class)
public abstract class SmoothTypingMixin {
    @Unique private double donutstream$x = -1;
    @Unique private long donutstream$last;

    @Inject(method = "extractWidgetRenderState", at = @At("TAIL"))
    private void donutstream$glide(GuiGraphicsExtractor g, CallbackInfo ci) {
        EditBox box = (EditBox) (Object) this;
        if (!DonutStream.smoothTyping || !box.isFocused()) return;
        String value = box.getValue();
        int cursor = Math.max(0, Math.min(box.getCursorPosition(), value.length()));
        double target = Math.min(box.getX() + Minecraft.getInstance().font.width(value.substring(0, cursor)),
                box.getX() + box.getWidth() - 6);
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - donutstream$last) / 1e9);
        donutstream$last = now;
        if (donutstream$x < 0) donutstream$x = target;
        donutstream$x += (target - donutstream$x) * (1 - Math.exp(-18 * seconds));
        int x = (int) Math.round(donutstream$x);
        g.fill(x, box.getY() + 9, x + 6, box.getY() + 10, 0xFF00E5FF);
    }
}
