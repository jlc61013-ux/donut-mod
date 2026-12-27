package donutstream;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;

/** Glass player, smooth typing and a fall shockwave. */
public final class DonutStream implements ClientModInitializer {
    public static boolean glass = true;
    public static boolean smoothTyping = true;
    public static boolean typingSounds = true;
    private boolean shockwave = true;
    private boolean airborne;
    private double peakY;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tickShockwave);

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root = ClientCommands.literal("dt");
            root.then(ClientCommands.literal("glass").executes(c -> {
                glass = !glass;
                say("Glass player " + (glass ? "on" : "off"));
                return 1;
            }));
            root.then(ClientCommands.literal("shockwave").executes(c -> {
                shockwave = !shockwave;
                say("Fall shockwave " + (shockwave ? "on" : "off"));
                return 1;
            }));
            root.then(ClientCommands.literal("smooth").executes(c -> {
                smoothTyping = !smoothTyping;
                say("Smooth typing " + (smoothTyping ? "on" : "off"));
                return 1;
            }));
            root.then(ClientCommands.literal("sounds").executes(c -> {
                typingSounds = !typingSounds;
                say("Typing sounds " + (typingSounds ? "on" : "off"));
                return 1;
            }));
            dispatcher.register(root);
        });
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[Extras] " + text));
    }

    /** A ring of particles when you land after dropping 3 blocks or more. Only you see it. */
    private void tickShockwave(Minecraft mc) {
        if (mc.player == null || mc.level == null
                || mc.player.isInWater() || mc.player.getAbilities().flying) {
            airborne = false;
            return;
        }
        double y = mc.player.getY();
        if (!mc.player.onGround()) {
            peakY = airborne ? Math.max(peakY, y) : y;
            airborne = true;
            return;
        }
        if (airborne && shockwave && peakY - y >= 3) {
            for (int i = 0; i < 48; i++) {
                double angle = i * Math.PI * 2 / 48;
                double dx = Math.cos(angle);
                double dz = Math.sin(angle);
                mc.level.addParticle(ParticleTypes.CLOUD,
                        mc.player.getX() + dx * 0.6, y + 0.1, mc.player.getZ() + dz * 0.6,
                        dx * 0.35, 0.01, dz * 0.35);
            }
        }
        airborne = false;
    }
}
