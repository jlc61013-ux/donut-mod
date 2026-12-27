package donutstream;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DonutStream implements ClientModInitializer {
    private static final long RESULT_MS = 120_000;

    private final Ledger ledger = new Ledger(
            FabricLoader.getInstance().getConfigDir().resolve("donutstream-payments.csv"));

    // Current auction. "bids" is the total each player has paid during it.
    private final Map<String, Double> bids = new LinkedHashMap<>();
    private ItemStack item = ItemStack.EMPTY;
    private long endsAt;
    private long resultUntil;
    private boolean running;
    private boolean cancelled;
    private boolean showHud = true;
    private int seconds = 60;

    public static boolean glass = true;
    public static boolean smoothTyping = true;
    private boolean shockwave = true;
    private int moneyPage; // 0 = closed
    private int outline;
    private static final int[] OUTLINE_COLORS = {0xFF00E5FF, 0xFFFF4FD8, 0xFF7CFF4F, 0xFFFFD000, 0xFFFFFFFF, 0};
    private boolean airborne;
    private double peakY;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("donutstream", "main"));
        KeyMapping start = key("start", InputConstants.KEY_J, category);
        KeyMapping cancel = key("cancel", InputConstants.KEY_K, category);
        KeyMapping hud = key("hud", InputConstants.KEY_H, category);

        KeyMapping money = key("money", InputConstants.KEY_L, category);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (money.consumeClick()) moneyPage = moneyPage >= pages() ? 0 : moneyPage + 1;
            tickShockwave(mc);
            while (start.consumeClick()) startAuction(mc);
            while (cancel.consumeClick()) finish(true);
            while (hud.consumeClick()) showHud = !showHud;
            if (running && System.currentTimeMillis() >= endsAt) finish(false);
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onPayment(Ledger.parse(message.getString()));
        });

        // Fixed choices only: 26.4 changed how typed command arguments work.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root = ClientCommands.literal("dt");
            for (int choice : new int[] {30, 60, 120, 300}) {
                root.then(ClientCommands.literal("time" + choice).executes(c -> {
                    seconds = choice;
                    say("Auction length set to " + choice + "s");
                    return 1;
                }));
            }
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
            root.then(ClientCommands.literal("outline").executes(c -> {
                outline = (outline + 1) % OUTLINE_COLORS.length;
                say(OUTLINE_COLORS[outline] == 0 ? "Block outline off" : "Block outline color changed");
                return 1;
            }));
            // Fake $5K bid to check the overlay. Not written to the log.
            root.then(ClientCommands.literal("test").executes(c -> {
                if (running) bids.merge("TestPlayer", 5000.0, Double::sum);
                say("Test payment of $5K");
                return 1;
            }));
            dispatcher.register(root);
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> drawOutline());

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donutstream", "overlay"),
                (graphics, delta) -> draw(graphics));
    }

    private void drawOutline() {
        Minecraft mc = Minecraft.getInstance();
        int color = OUTLINE_COLORS[outline];
        if (color == 0 || mc.level == null || mc.gui.hud.isHidden()) return;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            Gizmos.cuboid(new AABB(hit.getBlockPos()).inflate(0.004), GizmoStyle.stroke(color, 3.0f));
        }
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

    private int pages() {
        return Math.max(1, (ledger.totals.size() + 9) / 10);
    }

    private List<String> moneyLines() {
        List<String> lines = new ArrayList<>();
        double in = 0, out = 0;
        for (double[] t : ledger.totals.values()) { in += t[0]; out += t[1]; }
        lines.add("MONEY  page " + moneyPage + "/" + pages() + "  (L = next / close)");
        lines.add("Received " + Ledger.money(in) + "   Sent " + Ledger.money(out));
        ledger.totals.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0]))
                .skip((moneyPage - 1) * 10L)
                .limit(10)
                .forEach(e -> lines.add(e.getKey() + "  paid you " + Ledger.money(e.getValue()[0])
                        + "  |  you paid " + Ledger.money(e.getValue()[1])));
        return lines;
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.donutstream." + name, InputConstants.Type.KEYBOARD, code, category));
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[Stream] " + text));
    }

    private void startAuction(Minecraft mc) {
        if (mc.player == null) return;
        if (running) { say("An auction is already running."); return; }
        ItemStack held = mc.player.getMainHandItem();
        if (held.isEmpty()) { say("Hold the item you want to auction first."); return; }
        item = held.copy(); // snapshot: switching slots does not change the auction
        bids.clear();
        endsAt = System.currentTimeMillis() + seconds * 1000L;
        running = true;
        cancelled = false;
        say("Auction started: " + itemName());
    }

    private String itemName() {
        return item.getCount() + "x " + item.getHoverName().getString();
    }

    private void finish(boolean wasCancelled) {
        if (!running) return;
        running = false;
        cancelled = wasCancelled;
        resultUntil = System.currentTimeMillis() + RESULT_MS;
        List<String> lines = results();
        lines.forEach(DonutStream::say);
    }

    private void onPayment(Ledger.Payment p) {
        if (p == null) return;
        boolean bid = running && p.incoming() && System.currentTimeMillis() < endsAt;
        if (bid) bids.merge(p.player(), p.amount(), Double::sum);
        if (!ledger.add(p, bid ? itemName() : "")) say("Could not save that payment to the log file!");
    }

    private List<Map.Entry<String, Double>> ranked() {
        return bids.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .toList();
    }

    /** Winner first, then everyone who is owed their money back. Ties go to whoever paid first. */
    private List<String> results() {
        List<String> lines = new ArrayList<>();
        List<Map.Entry<String, Double>> order = ranked();
        lines.add((cancelled ? "CANCELLED: " : "ENDED: ") + itemName());
        for (int i = 0; i < order.size(); i++) {
            String label = i == 0 && !cancelled ? "Winner: " : "Refund: ";
            lines.add(label + order.get(i).getKey() + " " + Ledger.money(order.get(i).getValue()));
        }
        if (order.isEmpty()) lines.add("No payments");
        return lines;
    }

    private void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!showHud || mc.player == null || mc.gui.hud.isHidden()) return;
        long now = System.currentTimeMillis();

        List<String> lines = new ArrayList<>();
        boolean showAuction = moneyPage == 0 && (running || now < resultUntil);
        if (moneyPage > 0) {
            lines.addAll(moneyLines());
        } else if (running) {
            long left = Math.max(0, (endsAt - now + 999) / 1000);
            lines.add("AUCTION  " + String.format("%d:%02d", left / 60, left % 60));
            lines.add(itemName());
            ranked().stream().limit(3).forEach(e ->
                    lines.add(e.getKey() + "  " + Ledger.money(e.getValue())));
        } else if (showAuction) {
            lines.addAll(results());
        }
        if (moneyPage == 0 && !ledger.recent.isEmpty()) {
            lines.add("Recent payments");
            for (Ledger.Payment p : ledger.recent) {
                lines.add((p.incoming() ? "+ " : "- ") + p.player() + " " + Ledger.money(p.amount()));
            }
        }
        if (lines.isEmpty()) return;

        int width = 0;
        for (String line : lines) width = Math.max(width, mc.font.width(line));
        int x = 6, y = 6;
        int top = showAuction ? y + 20 : y;
        g.fill(x - 3, y - 3, x + Math.max(width, 16) + 3, top + lines.size() * 11 + 1, 0xA0000000);
        if (showAuction) g.item(item, x, y);
        for (int i = 0; i < lines.size(); i++) {
            g.text(mc.font, lines.get(i), x, top + i * 11, 0xFFFFFFFF, true);
        }
    }
}
