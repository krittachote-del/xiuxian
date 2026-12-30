package com.xiuxian;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.*;

@Mod.EventBusSubscriber(modid = Xiuxian.ID, value = Dist.CLIENT)
public class Client {
    static final int[] COLOR = {0xFFFFFF, 0x4466CC, 0x33DDFF, 0xAA88FF, 0x66FFAA, 0xFFAA44, 0xFF5566,
            0x22FFCC, 0xDDEEFF, 0xFF77DD, 0x9966FF, 0x3399FF, 0xFF9922, 0xFFD040};
    static final String[] LABELS = {"ทะลวงระดับ", "สกิลประจำระดับ", "กายธรรมจักรพรรดิ", "ทำลายดวงดาว", "บัญชาเก้าสวรรค์"};
    static final int[] CODES = {GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_V};
    static final int[] ACTIONS = {0, 1, 2, 4, 5};
    static final KeyMapping[] KEYS = new KeyMapping[5];
    static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);

    record Fx(int kind, int realm, Vec3 pos, int start, int life, int owner) {}

    static final List<Fx> FX = new ArrayList<>();
    static final Map<Integer, int[]> STATE = new HashMap<>();
    static int time, cut = -1, cutYaw;
    static boolean mine;
    static Vec3 cutPos, cam;
    static CameraType oldCam;
    static VertexConsumer vc;
    static Matrix4f mat;

    @Mod.EventBusSubscriber(modid = Xiuxian.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (int i = 0; i < 5; i++) {
                KEYS[i] = new KeyMapping(LABELS[i], InputConstants.Type.KEYSYM, CODES[i], "บำเพ็ญเพียร");
                e.register(KEYS[i]);
            }
        }
    }

    static void send(int action) {
        Xiuxian.NET.sendToServer(new Xiuxian.Msg(action, 0, 0, 0, 0, 0, 0));
    }

    static void receive(Xiuxian.Msg m) {
        Minecraft mc = Minecraft.getInstance();
        if (m.type() == 10) {
            STATE.put(m.a(), new int[]{m.b(), m.c(), (int) m.x()});
        } else if (m.type() == 11) {
            int[] life = {14, 30, 60, 80, 24};
            FX.add(new Fx(m.a(), m.b(), new Vec3(m.x(), m.y(), m.z()), time, life[m.a()], m.c()));
        } else if (m.type() == 12 && mc.player != null) {
            cut = 0;
            cutYaw = m.c();
            cutPos = new Vec3(m.x(), m.y(), m.z());
            mine = m.a() == mc.player.getId();
            if (mine) {
                oldCam = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
    }

    static void endCut() {
        if (cut >= 0 && mine) Minecraft.getInstance().options.setCameraType(oldCam);
        cut = -1;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            FX.clear();
            STATE.clear();
            endCut();
            return;
        }
        if (mc.isPaused()) return;
        time++;
        for (int i = 0; i < 5; i++) while (KEYS[i].consumeClick()) send(ACTIONS[i]);
        FX.removeIf(f -> time - f.start() > f.life());
        if (cut >= 0) {
            if (mine) {
                mc.player.setYRot(cutYaw);
                mc.player.setXRot(0);
            }
            if (++cut > 260) endCut();
        }
    }

    @SubscribeEvent
    public static void air(PlayerInteractEvent.LeftClickEmpty e) {
        send(3);
    }

    @SubscribeEvent
    public static void freeze(MovementInputUpdateEvent e) {
        if (cut >= 0 && mine) {
            e.getInput().forwardImpulse = 0;
            e.getInput().leftImpulse = 0;
            e.getInput().jumping = false;
        }
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (cut < 0 || !mine) return;
        float shake = cut > 132 && cut < 232 ? (float) Math.sin(cut * 2.7 + e.getPartialTick() * 3) * 1.2f : 0;
        e.setYaw(cutYaw + shake);
        e.setPitch(-22 + shake);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.ComputeFogColor e) {
        if (cut >= 0 && cut < 232) {
            e.setRed(0.03f);
            e.setGreen(0.02f);
            e.setBlue(0.07f);
        }
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (cut >= 0 && mine) {
            if (cut > 132 && cut < 228 && cut % 12 < 2) g.fill(0, 0, w, h, 0x50FFFFFF);
            g.fill(0, 0, w, h / 9, 0xFF000000);
            g.fill(0, h - h / 9, w, h, 0xFF000000);
            String s = cut < 40 ? "ฟ้าดินแปรปรวน..." : cut < 130 ? "ดวงตาแห่งวิถีสวรรค์ได้เปิดออก"
                    : cut < 228 ? "ทัณฑ์สวรรค์สูงสุด!" : "จักรพรรดิผู้ยิ่งใหญ่ ถือกำเนิด";
            g.drawCenteredString(mc.font, s, w / 2, h - h / 18 - 4, 0xFFFFD040);
            return;
        }
        int[] s = STATE.get(mc.player.getId());
        if (s == null || mc.options.hideGui) return;
        int color = 0xFF000000 | COLOR[s[0]];
        g.drawString(mc.font, "ระดับ " + s[0] + " : " + Xiuxian.NAMES[s[0]], 8, 8, color);
        if (s[0] < Xiuxian.MAX) {
            int need = Xiuxian.need(s[0]);
            g.fill(8, 22, 110, 27, 0xA0000000);
            g.fill(9, 23, 9 + 100 * Math.min(s[2], need) / need, 26, color);
            g.drawString(mc.font, s[2] >= need ? "กด B เพื่อทะลวง!" : s[2] + "/" + need + " (ย่อค้างเพื่อนั่งสมาธิ)", 8, 31, 0xFFFFFFFF);
        }
    }

    // ---------- 3D drawing ----------
    static void vert(Vec3 p, int c, int a) {
        vc.vertex(mat, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .color(c >> 16 & 255, c >> 8 & 255, c & 255, Math.max(0, Math.min(255, a))).endVertex();
    }

    static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col, int al) {
        vert(a, col, al); vert(b, col, al); vert(c, col, al); vert(d, col, al);
        vert(d, col, al); vert(c, col, al); vert(b, col, al); vert(a, col, al);
    }

    static Vec3 on(Vec3 c, Vec3 u, Vec3 v, double r, double ang) {
        return c.add(u.scale(Math.cos(ang) * r)).add(v.scale(Math.sin(ang) * r));
    }

    static void ring(Vec3 c, Vec3 u, Vec3 v, double r1, double r2, int col, int al) {
        for (int i = 0; i < 32; i++) {
            double p = i * Math.PI / 16, q = (i + 1) * Math.PI / 16;
            quad(on(c, u, v, r1, p), on(c, u, v, r2, p), on(c, u, v, r2, q), on(c, u, v, r1, q), col, al);
        }
    }

    static void beam(Vec3 a, Vec3 b, double w, int col, int al) {
        Vec3 d = b.subtract(a);
        Vec3 s = d.cross(Math.abs(d.y) > Math.abs(d.x) + Math.abs(d.z) ? X : UP).normalize();
        Vec3 t = d.cross(s).normalize().scale(w);
        s = s.scale(w);
        quad(a.subtract(s), a.add(s), b.add(s), b.subtract(s), col, al);
        quad(a.subtract(t), a.add(t), b.add(t), b.subtract(t), col, al);
    }

    static void bolt(Vec3 a, Vec3 b, Random rnd, double jit, double w, int col, int al) {
        Vec3 prev = a;
        for (int i = 1; i <= 10; i++) {
            Vec3 n = a.add(b.subtract(a).scale(i / 10.0));
            if (i < 10) n = n.add((rnd.nextDouble() - .5) * jit, (rnd.nextDouble() - .5) * jit, (rnd.nextDouble() - .5) * jit);
            beam(prev, n, w, col, al);
            prev = n;
        }
    }

    static void rune(Vec3 c, double r, int n, double rot, int col, int al) {
        ring(c, X, Z, r * .95, r, col, al);
        ring(c, X, Z, r * .6, r * .64, col, al);
        for (int i = 0; i < n; i++) {
            beam(on(c, X, Z, r * .95, rot + i * 2 * Math.PI / n),
                    on(c, X, Z, r * .95, rot + (i + (n >= 5 ? 2 : 1)) * 2 * Math.PI / n), .015, col, al);
        }
    }

    static Vec3 fwd(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    static Vec3 side(Vec3 f) { return new Vec3(f.z, 0, -f.x); }

    static void box(Vec3 c, Vec3 f, double hw, double hh, double hd, int col, int al) {
        Vec3 x = side(f).scale(hw), y = UP.scale(hh), z = f.scale(hd);
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            p[i] = c.add(x.scale((i & 1) == 0 ? -1 : 1)).add(y.scale((i & 2) == 0 ? -1 : 1)).add(z.scale((i & 4) == 0 ? -1 : 1));
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}, {2, 3, 7, 6}, {0, 1, 5, 4}};
        for (int[] q : faces) quad(p[q[0]], p[q[1]], p[q[2]], p[q[3]], col, al);
    }

    static void aura(Vec3 p, Vec3 f, float t, int r, boolean body, boolean firstPerson) {
        int c = COLOR[r];
        rune(p.add(0, .06, 0), .7 + r * .13, 3 + r / 2, t * .02, c, 50 + r * 8);
        if (r >= 4) rune(p.add(0, .1, 0), .4 + r * .07, 4, -t * .04, c, 70);
        if (body) dharma(p.subtract(f.scale(4)), f, t);
        if (firstPerson) return;
        Vec3 s = side(f), h = p.subtract(f.scale(.45)).add(0, 1.6, 0);
        int orbs = Math.min(r, 9);
        for (int i = 0; i < orbs; i++) {
            Vec3 o = on(p.add(0, 1 + .25 * Math.sin(t * .1 + i), 0), X, Z, 1.1 + r * .03, t * .06 + i * 2 * Math.PI / orbs);
            box(o, f, .06, .06, .06, c, 230);
        }
        if (r >= 3) ring(h, s, UP, .45, .5, c, 170);
        if (r >= 6) ring(h, s, UP, .7, .73, c, 140);
        if (r >= 8) {
            for (int i = 0; i < 12; i++) {
                double a = t * .03 + i * Math.PI / 6;
                beam(on(h, s, UP, .75, a), on(h, s, UP, 1.1, a), .015, c, 150);
            }
        }
        if (r >= 9) {
            for (int sd = -1; sd <= 1; sd += 2) {
                for (int i = 0; i < Math.min(r - 5, 7); i++) {
                    Vec3 root = h.add(0, -.4, 0);
                    Vec3 tip = root.add(s.scale(sd * (1.2 + i * .25))).add(0, 1.4 - i * .35 + .15 * Math.sin(t * .08), 0).subtract(f.scale(.4));
                    beam(root, tip, .045, c, 110);
                }
            }
        }
        if (r >= 7) {
            for (int i = 0; i < 36; i++) {
                double a = t * .08 - i * .2, size = .16 * (1 - i / 45.0);
                Vec3 q = p.add(Math.cos(a) * 1.8, 1.1 + .8 * Math.sin(a * .7), Math.sin(a) * 1.8);
                box(q, f, size, size, size, i == 0 ? 0xFFFFFF : c, 160);
            }
        }
        if (r >= 12) beam(p.add(0, 2.8, 0), p.add(0, 16, 0), .1, c, 60);
        if (r >= 13) {
            for (int i = 1; i <= 9; i++) ring(p.add(0, 3 + i * 1.3, 0), X, Z, .8 + i * .45, .9 + i * .45, c, 100 - i * 7);
        }
    }

    static void dharma(Vec3 p, Vec3 f, float t) {
        int g = 0xFFC030, a = 45;
        Vec3 s = side(f);
        box(p.add(0, 3.4, 0), f, 4, .8, 2, g, a);
        box(p.add(0, 6.5, 0), f, 2, 2.2, 1, g, a);
        box(p.add(0, 10.2, 0), f, 1.2, 1.3, 1.2, g, a + 20);
        for (int i = -2; i <= 2; i++) {
            beam(p.add(s.scale(i * .55)).add(0, 11.5, 0), p.add(s.scale(i * .85)).add(0, 13.3 - Math.abs(i) * .4, 0), .15, g, 160);
        }
        for (int k = -1; k <= 1; k += 2) {
            Vec3 elbow = p.add(s.scale(k * 3.6)).add(0, 5.4, 0);
            beam(p.add(s.scale(k * 2.2)).add(0, 8.3, 0), elbow, .5, g, a + 20);
            beam(elbow, p.add(f.scale(2)).add(s.scale(k)).add(0, 4.9, 0), .4, g, a + 20);
            box(p.add(s.scale(k * .45)).add(f.scale(1.25)).add(0, 10.4, 0), f, .22, .08, .05, 0xFFFFFF, 255);
        }
        Vec3 w = p.subtract(f.scale(1.5)).add(0, 9.5, 0);
        ring(w, s, UP, 4, 4.2, g, 140);
        ring(w, s, UP, 5, 5.1, g, 100);
        for (int i = 0; i < 12; i++) {
            double ang = t * .02 + i * Math.PI / 6;
            beam(on(w, s, UP, 2, ang), on(w, s, UP, 5.8, ang), .07, g, 90);
        }
    }

    static void sphere(Vec3 c, double r, int col, int al) {
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 16; j++) {
                quad(point(c, r, i, j), point(c, r, i + 1, j), point(c, r, i + 1, j + 1), point(c, r, i, j + 1), col, al);
            }
        }
    }

    static Vec3 point(Vec3 c, double r, int i, int j) {
        double a = -Math.PI / 2 + i * Math.PI / 10, b = j * Math.PI / 8;
        return c.add(Math.cos(a) * Math.cos(b) * r, Math.sin(a) * r, Math.cos(a) * Math.sin(b) * r);
    }

    static Vec3 randomDir(Random r) {
        return new Vec3(r.nextDouble() - .5, r.nextDouble() - .5, r.nextDouble() - .5).normalize();
    }

    static void effect(Fx x, float t) {
        float a = Math.max(0, Math.min(1, (t - x.start()) / x.life()));
        int r = x.realm(), c = COLOR[r], al = (int) (220 * (1 - a));
        Vec3 p = x.pos();
        Random rnd = new Random(x.start() * 31L + x.kind());
        if (x.kind() == 0) { // punch
            Vec3 d = p.subtract(cam).normalize(), u = d.cross(UP).normalize(), v = u.cross(d);
            double R = .5 + r * .25;
            ring(p, u, v, R * a * .8, R * a, c, al);
            for (int i = 0; i < 5 + r * 2; i++) {
                Vec3 n = randomDir(rnd);
                beam(p.add(n.scale(R * a * .6)), p.add(n.scale(R * (a + .35))), .012 + r * .003, i % 3 == 0 ? 0xFFFFFF : c, al);
            }
            if (r >= 4) ring(p, X, Z, R * a * 1.2, R * a * 1.35, c, al);
            if (r >= 7) ring(p, u, d, R * a, R * a * 1.12, 0xFFFFFF, al);
            if (r >= 10) beam(p.add(0, -R, 0), p.add(0, R * 4, 0), .25 * (1 - a), c, al);
            if (r >= 13) for (int i = 0; i < 5; i++) bolt(p, p.add(randomDir(rnd).scale(7 * a + 1)), rnd, 1.2, .07, 0xFFF0B0, al);
        } else if (x.kind() == 1) { // skill
            double R = 3 + r * 1.3, now = R * Math.min(1, a * 2);
            ring(p.add(0, .2, 0), X, Z, now * .85, now, c, al);
            rune(p.add(0, .15, 0), now * .8, 3 + r / 2, t * .1, c, al);
            int n = Math.min(3 + r, 14);
            for (int i = 0; i < n; i++) {
                Vec3 q = on(p, X, Z, now, i * 2 * Math.PI / n + t * .05);
                beam(q, q.add(0, 1 + r * .5 * (1 - a), 0), .08 + r * .015, c, al);
            }
            if (r >= 5) ring(p.add(0, 1.2, 0), X, Z, now * .7, now * .75, 0xFFFFFF, al);
            if (r >= 7) {
                for (int i = 0; i < 50; i++) {
                    double ang = t * .35 - i * .2, size = .35 * (1 - i / 60.0);
                    box(p.add(Math.cos(ang) * R * .35, a * 12 - i * .12, Math.sin(ang) * R * .35), Z, size, size, size, c, al);
                }
            }
            if (r >= 10) {
                for (int i = 0; i < r; i++) {
                    Vec3 q = on(p, X, Z, R * (.3 + .7 * rnd.nextDouble()), rnd.nextDouble() * 6.283)
                            .add(0, Math.max(0, 16 * (1 - a * 2.2)), 0);
                    beam(q, q.add(0, 4, 0), .16, 0xFFFFFF, al);
                    beam(q.add(-.7, 3, 0), q.add(.7, 3, 0), .12, c, al);
                }
            }
            if (r >= 13) {
                for (int i = 1; i <= 5; i++) {
                    double k = now * Math.cos(i * .28);
                    ring(p.add(0, now * Math.sin(i * .28), 0), X, Z, k - .25, k, c, al);
                }
            }
        } else if (x.kind() == 2) { // breakthrough
            double w = (.5 + r * .18) * Math.sin(Math.PI * a);
            beam(p, p.add(0, 80, 0), w, c, 90);
            beam(p, p.add(0, 80, 0), w * .35, 0xFFFFFF, 170);
            for (int i = 0; i < 3 + r / 2; i++) {
                double k = (a * 2 + i * .17) % 1;
                ring(p.add(0, k * 12, 0), X, Z, 1 + r * .25, 1.15 + r * .25, c, (int) (200 * (1 - k) * (1 - a)));
            }
            ring(p.add(0, .2, 0), X, Z, a * (6 + r * 2), a * (7 + r * 2), c, al);
        } else if (x.kind() == 3) { // destroy star
            Vec3 star = p.add(0, 45, 0);
            if (a < .75f) {
                sphere(star, 9, 0xFF6611, 90);
                sphere(star, 10.5, 0xFFCC55, 30);
                ring(star, X, Z, 13, 14.5, c, 120);
                Entity owner = Minecraft.getInstance().level.getEntity(x.owner());
                if (a > .3f && owner != null) bolt(owner.position().add(0, 1.5, 0), star, rnd, 2, .5, 0xFFE680, 220);
            } else {
                float k = (a - .75f) * 4;
                int fade = (int) (230 * (1 - k));
                for (int i = 0; i < 70; i++) {
                    Vec3 n = randomDir(rnd);
                    box(star.add(n.scale(k * 35)), Z, .7, .7, .7, 0xFF9933, fade);
                    if (i < 14) beam(star, p.add(n.x * 20 * k, 0, n.z * 20 * k), .6 * (1 - k), 0xFFCC66, fade);
                }
                ring(star, X, Z, k * 40, k * 45, 0xFFFFFF, fade);
                ring(p.add(0, .5, 0), X, Z, k * 20, k * 24, c, fade);
            }
        } else { // meditate
            ring(p.add(0, a * 2.2, 0), X, Z, .7 + r * .05, .76 + r * .05, c, al / 2);
        }
    }

    static void heavenEye(float k) {
        if (k < 40) return;
        Vec3 f = fwd(cutYaw), s = side(f), c = cutPos.add(f.scale(40)).add(0, 26, 0);
        double o = Math.min(1, (k - 40) / 60), W = 17, H = .2 + 8 * o;
        int gold = 0xFFCC44;
        for (int i = 0; i < 32; i++) {
            double x0 = -1 + i / 16.0, x1 = -1 + (i + 1) / 16.0, y0 = H * (1 - x0 * x0), y1 = H * (1 - x1 * x1);
            Vec3 m0 = c.add(s.scale(x0 * W)), m1 = c.add(s.scale(x1 * W));
            quad(m0.add(0, y0, 0), m1.add(0, y1, 0), m1.add(0, -y1, 0), m0.add(0, -y0, 0), 0x7755BB, 35);
            beam(m0.add(0, y0, 0), m1.add(0, y1, 0), .35, gold, 230);
            beam(m0.add(0, -y0, 0), m1.add(0, -y1, 0), .35, gold, 230);
        }
        for (int i = 0; i < 48; i++) { // iris with a dark slit pupil
            double p = i * Math.PI / 24, q = (i + 1) * Math.PI / 24;
            quad(c.add(s.scale(Math.cos(p) * .9 * o)).add(0, Math.sin(p) * 5 * o, 0), on(c, s, UP, 6 * o, p),
                    on(c, s, UP, 6 * o, q), c.add(s.scale(Math.cos(q) * .9 * o)).add(0, Math.sin(q) * 5 * o, 0), 0xFF4411, 190);
        }
        ring(c, s, UP, 6 * o, 6.5 * o, gold, 255);
        if (k > 70) {
            for (int i = 0; i < 16; i++) {
                double ang = k * .01 + i * Math.PI / 8;
                beam(on(c, s, UP, 19, ang), on(c, s, UP, 19 + 9 * o, ang), .25, 0xAA66FF, 120);
            }
        }
        if (k > 130 && k < 230) {
            Random rnd = new Random((int) (k / 2));
            double w = .2 + (k - 130) / 100 * 1.4;
            Vec3 target = cutPos.add(0, 1, 0);
            beam(c, target, w * (.8 + .2 * rnd.nextDouble()), 0x7733FF, 80);
            bolt(c, target, rnd, 4, w * .35, 0xFFFFFF, 230);
            for (int i = 0; i < 6; i++) {
                bolt(c, target.add((rnd.nextDouble() - .5) * 28, -1, (rnd.nextDouble() - .5) * 28), rnd, 6, .2, 0xCC99FF, 200);
            }
            ring(target, X, Z, 2 + w * 2, 2.5 + w * 2, 0xBB88FF, 200);
        }
    }

    @SubscribeEvent
    public static void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick(), t = time + pt;
        cam = e.getCamera().getPosition();
        mat = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        vc = buffers.getBuffer(RenderType.lightning());
        for (Player p : mc.level.players()) {
            int[] s = STATE.get(p.getId());
            if (s == null || s[0] == 0 || p.isInvisible() || p.isSpectator()) continue;
            aura(p.getPosition(pt), fwd(p.yBodyRot), t, s[0], s[1] == 1, p == mc.player && mc.options.getCameraType().isFirstPerson());
        }
        for (Fx f : FX) effect(f, t);
        if (cut >= 0) heavenEye(cut + pt);
        buffers.endBatch(RenderType.lightning());
    }
}
