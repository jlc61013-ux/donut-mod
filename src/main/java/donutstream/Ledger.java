package donutstream;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads payment lines, keeps the recent ones and writes every one to a CSV file. */
final class Ledger {
    record Payment(String player, double amount, boolean incoming) {}

    private static final String NAME = "(\\.?[A-Za-z0-9_]{1,16})";
    private static final String MONEY = "\\$\\s?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s?([KkMmBbTt])?";
    // Anchored to the start of the line so a chat message cannot fake a payment.
    private static final Pattern IN = Pattern.compile("^" + NAME + " paid you " + MONEY + "\\.?$");
    private static final Pattern OUT = Pattern.compile("^You paid " + NAME + " " + MONEY + "\\.?$");

    final Deque<Payment> recent = new ArrayDeque<>();
    private final Path file;

    /** Per player: [0] = total they paid you, [1] = total you paid them. */
    final Map<String, double[]> totals = new HashMap<>();

    Ledger(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        if (!Files.exists(file)) return;
        try {
            for (String row : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] c = row.split(",", 5);
                if (c.length < 4 || !(c[1].equals("received") || c[1].equals("sent"))) continue;
                try {
                    count(c[2], Double.parseDouble(c[3]), c[1].equals("received"));
                } catch (NumberFormatException ignored) {
                    // skip a damaged row
                }
            }
        } catch (IOException ignored) {
            // totals start empty if the log cannot be read
        }
    }

    private void count(String player, double amount, boolean incoming) {
        totals.computeIfAbsent(player, k -> new double[2])[incoming ? 0 : 1] += amount;
    }

    static Payment parse(String line) {
        String text = line.replaceAll("\u00A7.", "").trim();
        Matcher m = IN.matcher(text);
        if (m.matches()) return new Payment(m.group(1), amount(m.group(2), m.group(3)), true);
        m = OUT.matcher(text);
        if (m.matches()) return new Payment(m.group(1), amount(m.group(2), m.group(3)), false);
        return null;
    }

    private static double amount(String number, String suffix) {
        double value = Double.parseDouble(number.replace(",", ""));
        if (suffix == null) return value;
        return value * switch (suffix.toUpperCase(Locale.ROOT)) {
            case "K" -> 1e3;
            case "M" -> 1e6;
            case "B" -> 1e9;
            default -> 1e12;
        };
    }

    static String money(double v) {
        String[] units = {"", "K", "M", "B", "T"};
        int i = 0;
        while (v >= 1000 && i < units.length - 1) { v /= 1000; i++; }
        String n = String.format(Locale.ROOT, "%.2f", v).replaceAll("\\.?0+$", "");
        return "$" + n + units[i];
    }

    boolean add(Payment p, String auction) {
        recent.addFirst(p);
        count(p.player(), p.amount(), p.incoming());
        while (recent.size() > 5) recent.removeLast();
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return write(String.join(",", time, p.incoming() ? "received" : "sent", p.player(),
                String.format(Locale.ROOT, "%.2f", p.amount()), "\"" + auction.replace("\"", "'") + "\""));
    }

    private boolean write(String row) {
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, "time,direction,player,amount,auction_item\n", StandardCharsets.UTF_8);
            }
            Files.writeString(file, row + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
