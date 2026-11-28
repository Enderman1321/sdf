package pl.visualsy.plus.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import pl.visualsy.plus.core.ConfigManager;
import pl.visualsy.plus.core.Module;
import pl.visualsy.plus.core.Modules;
import pl.visualsy.plus.core.Setting;
import pl.visualsy.plus.core.UI;
import pl.visualsy.plus.hud.HudModule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleConsumer;

public class ClickGui extends Screen {
    private static final int W = 540, H = 330, SIDE = 128;
    private static final String[] TABS = {"Combat", "HUD", "Animations", "Sound", "World", "Client", "Cosmetics", "Configs", "Click GUI"};
    private static final String[] ICON = {"C", "H", "A", "S", "W", "L", "K", "F", "G"};
    private static final String[] SUB = {
            "Hit effects, kills, target marks", "On-screen elements", "Swing and camera",
            "Hit and kill sounds", "Particles, sky and light", "Performance",
            "Wings, capes, ears, tails, emotes", "Save, load and share", "GUI font and colour"};

    private static class Row {
        int x, y, w, h;
        boolean content;
        String tip;
        Runnable left, right;
        DoubleConsumer drag, wheel;

        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Set<Module> open = new HashSet<>();
    private final Map<Object, Float> anim = new HashMap<>();
    private long lastNs;
    private float dt = 0.016f;
    private int tab = 0;
    private double scroll = 0, scrollTarget = 0;
    private float openAnim = 0f;
    private String query = "";
    private int contentH, cTop, cBottom;
    private Row dragging;
    private String status = "";
    private long statusAt;

    public ClickGui() {
        super(Text.literal("Visualsy+"));
    }

    @Override
    public boolean shouldPause() { return false; }

    private Row add(int x, int y, int w, int h, boolean content) {
        Row r = new Row();
        r.x = x; r.y = y; r.w = w; r.h = h; r.content = content;
        rows.add(r);
        return r;
    }

    private static boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean inView(int mx, int my, int x, int y, int w, int h) {
        return over(mx, my, x, y, w, h) && my >= cTop && my <= cBottom;
    }

    private void status(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    /** Smooth 0..1 value that eases towards the target state. */
    private float an(Object key, boolean on) {
        float v = anim.getOrDefault(key, on ? 1f : 0f);
        v = MathHelper.clamp(v + (on ? dt : -dt) * 9f, 0f, 1f);
        anim.put(key, v);
        return v;
    }

    private static int mix(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private boolean matches(Module m) {
        String q = query.toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        if (m.name.toLowerCase(Locale.ROOT).contains(q) || m.desc.toLowerCase(Locale.ROOT).contains(q)) return true;
        for (Setting st : m.settings) if (st.label.toLowerCase(Locale.ROOT).contains(q)) return true;
        return false;
    }

    private static String tail(String s, int maxW) {
        while (s.length() > 1 && UI.w(s) > maxW) s = s.substring(1);
        return s;
    }

    private static String fit(String s, int maxW) {
        if (UI.w(s) <= maxW) return s;
        while (s.length() > 1 && UI.w(s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long ns = System.nanoTime();
        dt = lastNs == 0 ? 0.016f : Math.min(0.05f, (ns - lastNs) / 1.0e9f);
        lastNs = ns;

        super.render(c, mx, my, delta);
        rows.clear();
        openAnim = Math.min(1f, openAnim + dt * 5.5f);
        float oe = UI.easeOutCubic(openAnim);
        int x0 = (width - W) / 2, y0 = (height - H) / 2 + (int) ((1f - oe) * 16f);

        // soft shadow, window, sidebar
        for (int i = 6; i >= 1; i--) UI.rrect(c, x0 - i, y0 - i, W + 2 * i, H + 2 * i, 6 + i, ((7 - i) * 4) << 24);
        UI.rrect(c, x0, y0, W, H, 7, 0xF20D0D14);
        c.fillGradient(x0 + SIDE + 1, y0 + 3, x0 + W - 3, y0 + 80, UI.accent(34), 0x00000000);
        UI.rrect(c, x0, y0, SIDE, H, 7, 0xF7090910);
        c.fillGradient(x0 + 3, y0 + 3, x0 + SIDE - 3, y0 + 60, UI.accent(28), 0x00000000);
        c.drawBorder(x0, y0, W, H, UI.accent(55));
        UI.rect(c, x0 + SIDE, y0 + 10, 1, H - 20, 0x22FFFFFF);

        // logo
        UI.rrectGrad(c, x0 + 12, y0 + 12, 24, 24, 6, UI.accent(255), UI.accent2(255));
        UI.text(c, "V+", x0 + 17, y0 + 20, 0xFFFFFFFF, true);
        UI.gradText(c, "Visualsy+", x0 + 44, y0 + 14, true);
        UI.text(c, "v0.3  for 1.21.4", x0 + 44, y0 + 25, 0xFF70708A, false);

        // tabs
        int ty = y0 + 48;
        for (int i = 0; i < TABS.length; i++) {
            if (i == 0) { UI.text(c, "MODULES", x0 + 14, ty, 0xFF55556A, false); ty += 12; }
            if (i == 7) { ty += 4; UI.text(c, "MANAGE", x0 + 14, ty, 0xFF55556A, false); ty += 12; }
            boolean sel = i == tab, hov = over(mx, my, x0 + 8, ty, SIDE - 16, 24);
            float se = an("tab" + i, sel), he = an("tabh" + i, hov);
            UI.rrect(c, x0 + 8, ty, SIDE - 16, 24, 5, mix(mix(0x00FFFFFF, 0x14FFFFFF, he), UI.accent(64), se));
            UI.rect(c, x0 + 8, ty + 6, 2, (int) (12 * se), UI.accent(255));
            UI.rrect(c, x0 + 16, ty + 5, 14, 14, 4, mix(0x22FFFFFF, UI.accent(255), se));
            UI.text(c, ICON[i], x0 + 20, ty + 8, 0xFFFFFFFF, false);
            UI.text(c, TABS[i], x0 + 38, ty + 8, mix(0xFF9A9AAE, 0xFFFFFFFF, Math.max(se, he * 0.6f)), false);
            final int idx = i;
            add(x0 + 8, ty, SIDE - 16, 24, false).left = () -> { tab = idx; scroll = 0; scrollTarget = 0; };
            ty += 26;
        }
        UI.text(c, "ESC to close", x0 + 14, y0 + H - 16, 0xFF55556A, false);

        // header
        int cx = x0 + SIDE + 16, cw = W - SIDE - 34;
        var ms = c.getMatrices();
        ms.push();
        ms.translate(cx, y0 + 12, 0);
        ms.scale(1.5f, 1.5f, 1f);
        UI.text(c, TABS[tab], 0, 0, 0xFFFFFFFF, true);
        ms.pop();
        UI.text(c, SUB[tab], cx, y0 + 30, 0xFF7E7E94, false);
        if (tab <= 6) {
            Module.Category cat = Module.Category.values()[tab];
            int on = 0, tot = 0;
            String b;
            if (query.isEmpty()) {
                for (Module m : Modules.ALL) if (m.cat == cat) { tot++; if (m.enabled) on++; }
                b = on + " / " + tot + " on";
            } else {
                for (Module m : Modules.ALL) if (m.cat != Module.Category.SETTINGS && matches(m)) tot++;
                b = tot + (tot == 1 ? " result" : " results");
            }
            int bw = UI.w(b) + 14;
            UI.rrect(c, cx + cw - bw, y0 + 14, bw, 16, 8, UI.accent(60));
            UI.text(c, b, cx + cw - bw + 7, y0 + 19, 0xFFFFFFFF, false);

            int sbw = 132, sbx = cx + cw - bw - sbw - 8, sby = y0 + 14;
            boolean typing = !query.isEmpty();
            UI.rrect(c, sbx, sby, sbw, 16, 5, typing ? UI.accent(70) : 0x28FFFFFF);
            if (typing) UI.outline(c, sbx, sby, sbw, 16, 5, UI.accent(170));
            String shown = typing ? tail(query, sbw - 22) + ((System.currentTimeMillis() / 500) % 2 == 0 ? "_" : " ") : "Type to search...";
            UI.text(c, shown, sbx + 7, sby + 4, typing ? 0xFFFFFFFF : 0xFF6A6A80, false);
            if (typing) {
                UI.text(c, "x", sbx + sbw - 11, sby + 4, 0xFFB0B0C0, false);
                add(sbx + sbw - 16, sby, 16, 16, false).left = () -> { query = ""; scroll = 0; scrollTarget = 0; };
            }
        }
        UI.rect(c, cx, y0 + 44, cw, 1, 0x1CFFFFFF);

        // content
        cTop = y0 + 50;
        cBottom = y0 + H - 30;
        c.enableScissor(cx - 2, cTop, cx + cw + 2, cBottom);
        int y = cTop - (int) scroll;
        switch (tab) {
            case 0, 1, 2, 3, 4, 5, 6 -> y = modules(c, query.isEmpty() ? Module.Category.values()[tab] : null, cx, y, cw, mx, my);
            case 7 -> y = configs(c, cx, y, cw, mx, my);
            default -> y = settingsTab(c, cx, y, cw, mx, my);
        }
        c.disableScissor();
        contentH = y + (int) scroll - cTop;
        double maxScroll = Math.max(0, contentH - (cBottom - cTop));
        scrollTarget = MathHelper.clamp(scrollTarget, 0, maxScroll);
        scroll += (scrollTarget - scroll) * Math.min(1.0, dt * 16.0);
        if (Math.abs(scrollTarget - scroll) < 0.4) scroll = scrollTarget;
        scroll = MathHelper.clamp(scroll, 0, maxScroll);
        int viewH = cBottom - cTop;
        if (contentH > viewH) {
            int bh = Math.max(20, viewH * viewH / contentH);
            int by = cTop + (int) ((viewH - bh) * (scroll / (double) (contentH - viewH)));
            UI.rrect(c, cx + cw + 6, cTop, 3, viewH, 1, 0x1CFFFFFF);
            UI.rrect(c, cx + cw + 6, by, 3, bh, 1, UI.accent(210));
        }

        // footer
        UI.rect(c, x0 + SIDE + 1, y0 + H - 26, W - SIDE - 2, 1, 0x16FFFFFF);
        String tip = null;
        for (Row r : rows) {
            if (r.tip != null && r.hit(mx, my) && (!r.content || (my >= cTop && my <= cBottom))) tip = r.tip;
        }
        if (tip == null && System.currentTimeMillis() - statusAt < 4000) tip = status;
        if (tip == null) tip = "LMB toggle  |  RMB settings  |  just type to search  |  wheel over a slider = fine tune";
        UI.text(c, fit(tip, cw), cx, y0 + H - 17, 0xFF8C8CA2, false);

        if (openAnim < 1f) UI.rrect(c, x0 - 8, y0 - 8, W + 16, H + 16, 12, ((int) ((1f - oe) * 235) << 24));
    }

    private int modules(DrawContext c, Module.Category cat, int x, int y, int w, int mx, int my) {
        if (cat == Module.Category.HUD) {
            y = button(c, "Edit HUD positions", x, y, w, mx, my, () -> client.setScreen(new HudEditor()));
            y = button(c, "Reset HUD layout to defaults", x, y, w, mx, my, () -> {
                for (Module hm : Modules.ALL) if (hm instanceof HudModule hh) hh.resetPos();
                ConfigManager.saveCurrent();
                status("HUD layout reset");
            });
        }
        int shownCount = 0;
        for (Module m : Modules.ALL) {
            if (cat != null ? m.cat != cat : (m.cat == Module.Category.SETTINGS || !matches(m))) continue;
            shownCount++;
            boolean hov = inView(mx, my, x, y, w, 30);
            float he = an(List.of(m, "h"), hov), en = an(m, m.enabled);
            UI.rrect(c, x, y, w, 30, 5, mix(mix(0x1AFFFFFF, 0x2AFFFFFF, he), mix(UI.accent(44), UI.accent(76), he), en));
            UI.rect(c, x, y + 6, 2, (int) (18 * en), UI.accent(255));
            UI.text(c, m.name, x + 10, y + 6, mix(0xFFB4B4C4, 0xFFFFFFFF, en), false);
            String dsc = cat == null ? m.cat.label + "  -  " + m.desc : m.desc;
            UI.text(c, fit(dsc, w - 96), x + 10, y + 17, 0xFF72728A, false);
            if (en > 0.02f) UI.outline(c, x, y, w, 30, 5, UI.accent((int) (120 * en)));
            if (!m.settings.isEmpty()) UI.text(c, open.contains(m) ? "v" : ">", x + w - 52, y + 11, 0xAAFFFFFF, false);
            int sx = x + w - 36, sy = y + 9;
            UI.rrect(c, sx, sy, 28, 12, 6, mix(0xFF30303C, UI.accent(255), en));
            UI.rrect(c, sx + 2 + (int) (14 * en), sy + 2, 10, 8, 4, 0xFFFFFFFF);
            Row r = add(x, y, w, 30, true);
            r.tip = m.desc + "  (LMB toggle, RMB settings)";
            r.left = m::toggle;
            r.right = () -> { if (!open.remove(m)) open.add(m); };
            y += 33;
            if (open.contains(m)) {
                int top = y;
                for (Setting s : m.settings) y = setting(c, s, x + 12, y, w - 12, mx, my);
                final Module mm = m;
                boolean rh = inView(mx, my, x + 12, y, w - 12, 18);
                UI.rrect(c, x + 12, y, w - 12, 18, 4, rh ? 0x44FF5555 : 0x22FF5555);
                UI.text(c, "Reset " + m.name + " to defaults", x + 20, y + 5, 0xFFFFB0B0, false);
                add(x + 12, y, w - 12, 18, true).left = mm::resetAll;
                y += 22;
                UI.rect(c, x + 5, top, 1, y - top - 4, UI.accent(120));
                y += 4;
            }
        }
        if (shownCount == 0) UI.text(c, "No modules match \"" + query + "\"", x + 6, y + 6, 0xFF8C8CA2, false);
        return y;
    }

    private int setting(DrawContext c, Setting s, int x, int y, int w, int mx, int my) {
        boolean hov = inView(mx, my, x, y, w, 20);
        float he = an(List.of(s, "h"), hov);
        UI.rrect(c, x, y, w, 20, 4, mix(0x14FFFFFF, 0x26FFFFFF, he));
        Row r = add(x, y, w, 20, true);
        switch (s.type) {
            case BOOL -> {
                float e = an(s, s.b);
                UI.text(c, s.label, x + 8, y + 6, 0xFFD8D8E4, false);
                int bx = x + w - 32;
                UI.rrect(c, bx, y + 4, 24, 12, 6, mix(0xFF30303C, UI.accent(255), e));
                UI.rrect(c, bx + 2 + (int) (12 * e), y + 6, 10, 8, 4, 0xFFFFFFFF);
                r.left = () -> s.b = !s.b;
                r.right = s::reset;
            }
            case NUM -> {
                int fw = Math.max(0, (int) (w * s.fraction()));
                int fillCol = s.id.endsWith("_h")
                        ? (0xAA000000 | MathHelper.hsvToRgb((float) (s.n / 360.0), 1f, 1f)) : UI.accent(100);
                UI.rrect(c, x, y, fw, 20, 4, fillCol);
                UI.rrect(c, x + Math.max(0, Math.min(w - 4, fw - 2)), y + 3, 4, 14, 2, 0xFFFFFFFF);
                UI.text(c, s.label, x + 8, y + 6, 0xFFE4E4F0, false);
                String v = s.display();
                UI.text(c, v, x + w - 8 - UI.w(v), y + 6, 0xFFFFFFFF, false);
                r.drag = mxv -> s.setFraction((mxv - x) / (double) w);
                r.right = s::reset;
                r.wheel = d -> s.setFraction(s.fraction() + d * Math.max(s.step, (s.max - s.min) / 100.0) / (s.max - s.min));
            }
            case MODE -> {
                UI.text(c, s.label, x + 8, y + 6, 0xFFD8D8E4, false);
                String v = "<  " + s.modeName() + "  >";
                UI.text(c, v, x + w - 8 - UI.w(v), y + 6, UI.accent(255), false);
                r.left = () -> s.mode = (s.mode + 1) % s.modes.length;
                r.right = () -> s.mode = (s.mode + s.modes.length - 1) % s.modes.length;
            }
        }
        return y + 22;
    }

    private int button(DrawContext c, String label, int x, int y, int w, int mx, int my, Runnable act) {
        boolean hov = inView(mx, my, x, y, w, 24);
        float he = an("b" + label, hov);
        UI.rrect(c, x, y, w, 24, 5, mix(UI.accent(70), UI.accent(140), he));
        UI.text(c, label, x + 10, y + 8, 0xFFFFFFFF, false);
        add(x, y, w, 24, true).left = act;
        return y + 28;
    }

    private int configs(DrawContext c, int x, int y, int w, int mx, int my) {
        y = button(c, "Save current settings as new config", x, y, w, mx, my, () -> {
            int i = 1;
            while (ConfigManager.list().contains("config" + i)) i++;
            ConfigManager.saveNamed("config" + i);
            status("Saved as config" + i);
        });
        y = button(c, "Export share code to clipboard  (/aura config share)", x, y, w, mx, my, () -> {
            String code = ConfigManager.export();
            client.keyboard.setClipboard(code);
            status("Share code copied (" + code.length() + " chars)");
        });
        y = button(c, "Import share code from clipboard  (/aura config load)", x, y, w, mx, my, () ->
                status(ConfigManager.importCode(client.keyboard.getClipboard()) ? "Config imported" : "Clipboard does not hold a valid code"));
        y = button(c, "Reset everything to defaults", x, y, w, mx, my, () -> {
            ConfigManager.resetAll();
            status("All settings reset");
        });
        y += 4;
        UI.text(c, "SAVED CONFIGS   (LMB load, RMB delete)", x, y, 0xFF6A6A80, false);
        y += 14;
        List<String> names = ConfigManager.list();
        if (names.isEmpty()) UI.text(c, "none yet", x + 6, y, 0xFF666676, false);
        for (String n : names) {
            boolean hov = inView(mx, my, x, y, w, 24);
            float he = an(List.of("cfg", n), hov);
            UI.rrect(c, x, y, w, 24, 5, mix(0x1AFFFFFF, 0x2EFFFFFF, he));
            UI.rect(c, x, y + 5, 2, 14, UI.accent(255));
            UI.text(c, n, x + 10, y + 8, 0xFFFFFFFF, false);
            Row r = add(x, y, w, 24, true);
            r.tip = "LMB load '" + n + "', RMB delete";
            r.left = () -> status(ConfigManager.loadNamed(n) ? "Loaded " + n : "Could not load " + n);
            r.right = () -> status(ConfigManager.deleteNamed(n) ? "Deleted " + n : "Could not delete " + n);
            y += 27;
        }
        return y;
    }

    private int settingsTab(DrawContext c, int x, int y, int w, int mx, int my) {
        for (Setting s : Modules.gui.settings) y = setting(c, s, x, y, w, mx, my);
        y += 6;
        y = button(c, "Edit HUD positions", x, y, w, mx, my, () -> client.setScreen(new HudEditor()));
        y += 4;
        UI.text(c, "Custom font: put a font provider (e.g. your .ttf) in a", x, y, 0xFF777788, false);
        UI.text(c, "resource pack at assets/visualsy_plus/font/custom.json", x, y + 11, 0xFF777788, false);
        return y + 26;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row r = rows.get(i);
            if (!r.hit(mx, my)) continue;
            if (r.content && (my < cTop || my > cBottom)) continue;
            if (btn == 0) {
                if (r.drag != null) {
                    dragging = r;
                    r.drag.accept(mx);
                }
                if (r.left != null) r.left.run();
            } else if (btn == 1 && r.right != null) {
                r.right.run();
            }
            return true;
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
        if (dragging != null && btn == 0) {
            dragging.drag.accept(mx);
            return true;
        }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) {
        dragging = null;
        return super.mouseReleased(mx, my, btn);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        for (Row r : rows) {
            if (r.wheel != null && r.hit(mx, my) && my >= cTop && my <= cBottom) {
                r.wheel.accept(v);
                return true;
            }
        }
        scrollTarget -= v * 30;
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (tab <= 6 && chr >= 32 && chr != 127 && query.length() < 24) {
            query += chr;
            scroll = 0;
            scrollTarget = 0;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            scroll = 0;
            scrollTarget = 0;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && !query.isEmpty()) {
            query = "";
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void close() {
        ConfigManager.saveCurrent();
        super.close();
    }
}
