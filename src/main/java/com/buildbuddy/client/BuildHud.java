package com.buildbuddy.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

/** The Build Buddy panel on the right side of the screen. */
final class BuildHud {
    private BuildHud() {}

    private static final int BG = 0xB0102030;
    private static final int ACCENT = 0xFF4FC3F7;
    private static final int LABEL = 0xFF9FC4FF;
    private static final int VALUE = 0xFFFAFCFF;
    private static final int DIM = 0xFF8090A8;
    private static final int GOOD = 0xFF46C46E;
    private static final int GOLD = 0xFFF6C846;
    private static final int MAX_TEXT = 170;

    private record Row(String label, String value, int color) {}

    static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;
        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();

        // Toast (shown even while the panel is off, so you see the toggle).
        if (System.currentTimeMillis() < BuildBuddyClient.toastUntil) {
            String t = BuildBuddyClient.toastText;
            int tw = font.width(t) + 10;
            int tx = screenW / 2 - tw / 2;
            int ty = 40;
            g.fill(tx, ty, tx + tw, ty + font.lineHeight + 6, BG);
            g.outline(tx, ty, tw, font.lineHeight + 6, ACCENT);
            g.text(font, t, tx + 5, ty + 4, ACCENT, true);
        }
        if (!BuildBuddyClient.enabled) return;

        BlockPos c1 = BuildBuddyClient.corner1;
        BlockPos c2 = BuildBuddyClient.corner2;
        List<Row> rows = new ArrayList<>();

        if (c1 == null) {
            rows.add(new Row("Tip", "Look at a block + press G", DIM));
        } else if (c2 == null) {
            rows.add(new Row("Corner 1", BuildBuddyClient.fmt(c1), VALUE));
            rows.add(new Row("Tip", "Press G on the other corner", DIM));
        } else {
            int w = Math.abs(c2.getX() - c1.getX()) + 1;
            int h = Math.abs(c2.getY() - c1.getY()) + 1;
            int l = Math.abs(c2.getZ() - c1.getZ()) + 1;
            long solid = (long) w * h * l;
            long innerW = Math.max(0, w - 2), innerL = Math.max(0, l - 2);
            long walls = (long) (w * l - innerW * innerL) * h;
            long floor = (long) w * l;

            rows.add(new Row("Size", w + " wide x " + l + " long x " + h + " tall", GOLD));
            rows.add(new Row("Solid", count(solid), VALUE));
            rows.add(new Row("Walls", count(walls), VALUE));
            rows.add(new Row("Floor", count(floor), VALUE));

            int minY = Math.min(c1.getY(), c2.getY());
            int layer = player.getBlockY() - minY;
            String layerText = layer >= 1 && layer <= h + 1
                    ? "Standing on layer " + layer + " of " + h
                    : "Y " + player.getBlockY() + " (build starts Y " + minY + ")";
            rows.add(new Row("Layer", layerText, layer >= 1 && layer <= h ? GOOD : VALUE));
        }

        // Offset from corner 1 to the block you are looking at.
        BlockPos target = BuildBuddyClient.lookedAtBlock(mc);
        if (c1 != null && target != null) {
            rows.add(new Row("Aiming", offset(c1, target), VALUE));
        }

        // Tutorial checklist.
        boolean hasSteps = !TutorialSteps.isEmpty();

        // Layout.
        int pad = 5;
        int rowH = font.lineHeight + 2;
        int labelW = 0;
        int valueW = font.width("BUILD BUDDY");
        for (Row r : rows) {
            labelW = Math.max(labelW, font.width(r.label()));
            valueW = Math.max(valueW, font.width(r.value()));
        }
        List<String> stepLines = new ArrayList<>();
        String upcoming = "";
        if (hasSteps) {
            stepLines = wrap(font, TutorialSteps.current(), MAX_TEXT);
            upcoming = TutorialSteps.upcoming();
            if (!upcoming.isEmpty()) upcoming = clip(font, "Next: " + upcoming, MAX_TEXT);
        }
        int innerW = Math.max(labelW + 6 + valueW, hasSteps ? MAX_TEXT : 0);
        int w = pad + innerW + pad;
        int h = pad + rowH + rows.size() * rowH + pad - 2;
        if (hasSteps) {
            h += 4 + rowH + stepLines.size() * rowH + (upcoming.isEmpty() ? 0 : rowH) + 6;
        }

        int x = screenW - w - 4;
        int y = 56;

        g.fill(x, y, x + w, y + h, BG);
        g.fill(x, y, x + w, y + 2, ACCENT);
        g.fill(x, y + h - 1, x + w, y + h, 0x604FC3F7);

        int cy = y + pad;
        g.text(font, "BUILD BUDDY", x + pad, cy, ACCENT, true);
        cy += rowH;
        int vx = x + pad + labelW + 6;
        for (Row r : rows) {
            g.text(font, r.label(), x + pad, cy, LABEL, true);
            g.text(font, r.value(), vx, cy, r.color(), true);
            cy += rowH;
        }

        if (hasSteps) {
            g.fill(x + pad, cy + 1, x + w - pad, cy + 2, 0x40FFFFFF);
            cy += 4;
            g.text(font, "Step " + TutorialSteps.position() + "   [ ]", x + pad, cy, GOLD, true);
            cy += rowH;
            for (String line : stepLines) {
                g.text(font, line, x + pad, cy, VALUE, true);
                cy += rowH;
            }
            if (!upcoming.isEmpty()) {
                g.text(font, upcoming, x + pad, cy, DIM, true);
                cy += rowH;
            }
            int barW = w - pad * 2;
            int filled = Math.round(barW * TutorialSteps.progress());
            g.fill(x + pad, cy + 1, x + pad + barW, cy + 4, 0xFF26304A);
            g.fill(x + pad, cy + 1, x + pad + filled, cy + 4, GOOD);
        }
    }

    /** "1,234 (19 stacks + 18)". */
    private static String count(long n) {
        long stacks = n / 64;
        long rest = n % 64;
        String s = String.format("%,d", n);
        if (stacks == 0) return s;
        return s + " (" + stacks + (stacks == 1 ? " stack" : " stacks") + (rest > 0 ? " + " + rest : "") + ")";
    }

    private static String offset(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        List<String> parts = new ArrayList<>();
        if (dx != 0) parts.add(Math.abs(dx) + (dx > 0 ? " east" : " west"));
        if (dz != 0) parts.add(Math.abs(dz) + (dz > 0 ? " south" : " north"));
        if (dy != 0) parts.add(Math.abs(dy) + (dy > 0 ? " up" : " down"));
        return parts.isEmpty() ? "on corner 1" : String.join(", ", parts) + " from corner 1";
    }

    private static List<String> wrap(Font font, String text, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.width(candidate) > maxW && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out.size() > 3 ? out.subList(0, 3) : out;
    }

    private static String clip(Font font, String text, int maxW) {
        if (font.width(text) <= maxW) return text;
        String t = text;
        while (!t.isEmpty() && font.width(t + "...") > maxW) t = t.substring(0, t.length() - 1);
        return t + "...";
    }
}
