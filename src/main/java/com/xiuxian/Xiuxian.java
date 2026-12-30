package com.xiuxian;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;
import java.util.function.Supplier;

@Mod(Xiuxian.ID)
public class Xiuxian {
    public static final String ID = "xiuxian";
    public static final int MAX = 13;
    public static final String[] NAMES = {"ปุถุชน", "ทะเลแห่งความทุกข์", "น้ำพุแห่งชีวิต", "สะพานวิญญาณ", "ผานิพพาน",
            "พระราชวังเต๋า", "สี่สุดขั้ว", "แปลงมังกร", "เซียนเทียม", "นักบุญ", "ราชานักบุญ", "มหาปราชญ์",
            "กึ่งจักรพรรดิ", "จักรพรรดิผู้ยิ่งใหญ่"};
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public record Msg(int type, int a, int b, int c, double x, double y, double z) {
        static void write(Msg m, FriendlyByteBuf f) {
            f.writeInt(m.type); f.writeInt(m.a); f.writeInt(m.b); f.writeInt(m.c);
            f.writeDouble(m.x); f.writeDouble(m.y); f.writeDouble(m.z);
        }
        static Msg read(FriendlyByteBuf f) {
            return new Msg(f.readInt(), f.readInt(), f.readInt(), f.readInt(), f.readDouble(), f.readDouble(), f.readDouble());
        }
        static void handle(Msg m, Supplier<NetworkEvent.Context> s) {
            NetworkEvent.Context ctx = s.get();
            ctx.enqueueWork(() -> {
                ServerPlayer p = ctx.getSender();
                if (p != null) action(p, m.type);
                else DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.receive(m));
            });
            ctx.setPacketHandled(true);
        }
    }

    public Xiuxian() {
        NET.registerMessage(0, Msg.class, Msg::write, Msg::read, Msg::handle);
        MinecraftForge.EVENT_BUS.register(this);
    }

    static CompoundTag data(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    static int need(int r) { return 100 * (r + 1); }

    static void say(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    static void title(ServerPlayer p, String s) { p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(s))); }

    static void sound(ServerPlayer p, SoundEvent s, float pitch) {
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 2f, pitch);
    }

    static void sync(ServerPlayer p) {
        CompoundTag d = data(p);
        NET.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new Msg(10, p.getId(), d.getInt("xxRealm"), d.getBoolean("xxBody") ? 1 : 0, d.getInt("xxQi"), 0, 0));
    }

    static void send(ServerPlayer p, Vec3 v, Msg m) {
        NET.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(v.x, v.y, v.z, 160, p.level().dimension())), m);
    }

    static void fx(ServerPlayer p, int kind, int realm, Vec3 v) {
        send(p, v, new Msg(11, kind, realm, p.getId(), v.x, v.y, v.z));
    }

    static void addQi(ServerPlayer p, int amount) {
        CompoundTag d = data(p);
        int r = d.getInt("xxRealm");
        if (r < MAX) d.putInt("xxQi", Math.min(need(r), d.getInt("xxQi") + amount));
    }

    static void action(ServerPlayer p, int type) {
        CompoundTag d = data(p);
        int r = d.getInt("xxRealm");
        if (d.getInt("xxCut") > 0) return;
        long now = p.level().getGameTime();
        ServerLevel level = p.serverLevel();
        if (type == 0) {
            breakthrough(p, d, r);
        } else if (type == 1 && r > 0 && now >= d.getLong("xxCd")) {
            d.putLong("xxCd", now + 60);
            skill(p, r);
        } else if (type == 3 && r > 0 && now >= d.getLong("xxPunch")) {
            d.putLong("xxPunch", now + 6);
            fx(p, 0, r, p.getEyePosition().add(p.getLookAngle().scale(2.5)));
        } else if (type == 2 || type == 4 || type == 5) {
            if (r < MAX) { say(p, "ต้องบรรลุจักรพรรดิก่อน"); return; }
            if (type == 2) {
                d.putBoolean("xxBody", !d.getBoolean("xxBody"));
                fx(p, 2, r, p.position());
                sound(p, SoundEvents.ENDER_DRAGON_GROWL, 0.6f);
            } else if (type == 4 && d.getInt("xxStar") == 0) {
                Vec3 v = p.pick(96, 1f, false).getLocation();
                d.putDouble("sx", v.x); d.putDouble("sy", v.y); d.putDouble("sz", v.z);
                d.putInt("xxStar", 60);
                fx(p, 3, r, v);
                title(p, "§6ทำลายดวงดาว!");
            } else if (type == 5) {
                int mode = (d.getInt("xxHeaven") + 1) % 3;
                d.putInt("xxHeaven", mode);
                long day = level.getDayTime() / 24000 * 24000 + 24000;
                level.setDayTime(day + (mode == 1 ? 18000 : 1000));
                level.setWeatherParameters(mode == 2 ? 0 : 6000, mode == 2 ? 2400 : 0, mode == 2, mode == 2);
                for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40), e -> e instanceof Enemy)) {
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 6));
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 4));
                    m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
                    m.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 1));
                }
                fx(p, 1, r, p.position());
                title(p, "§6บัญชาเก้าสวรรค์");
            }
        }
        sync(p);
    }

    static void breakthrough(ServerPlayer p, CompoundTag d, int r) {
        if (r >= MAX) return;
        if (d.getInt("xxQi") < need(r)) { say(p, "ปราณยังไม่พอ " + d.getInt("xxQi") + "/" + need(r)); return; }
        d.putInt("xxQi", 0);
        if (r == MAX - 1) {
            d.putInt("xxCut", 260);
            d.putLong("xxTime", p.serverLevel().getDayTime());
            p.serverLevel().setDayTime(p.serverLevel().getDayTime() / 24000 * 24000 + 18000);
            p.serverLevel().setWeatherParameters(0, 600, true, true);
            send(p, p.position(), new Msg(12, p.getId(), 0, Math.round(p.getYRot()), p.getX(), p.getY(), p.getZ()));
            sound(p, SoundEvents.ENDER_DRAGON_GROWL, 0.5f);
        } else {
            d.putInt("xxRealm", r + 1);
            fx(p, 2, r + 1, p.position());
            title(p, "§bทะลวงสู่ " + NAMES[r + 1]);
            sound(p, SoundEvents.PLAYER_LEVELUP, 0.7f);
            p.setHealth(p.getMaxHealth());
        }
    }

    static void cutscene(ServerPlayer p, CompoundTag d, int left) {
        int t = 260 - left;
        ServerLevel level = p.serverLevel();
        d.putInt("xxCut", left - 1);
        effect(p, MobEffects.MOVEMENT_SLOWDOWN, 10);
        if (t >= 132 && t < 228 && t % 12 == 0) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(p.position());
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }
        if (t == 228) {
            d.putInt("xxRealm", MAX);
            fx(p, 2, MAX, p.position());
            fx(p, 1, MAX, p.position());
            title(p, "§6§lจักรพรรดิผู้ยิ่งใหญ่");
            sound(p, SoundEvents.GENERIC_EXPLODE, 0.5f);
            p.setHealth(p.getMaxHealth());
            sync(p);
        }
        if (left == 1) {
            level.setDayTime(d.getLong("xxTime") + 260);
            level.setWeatherParameters(6000, 0, false, false);
        }
    }

    static void skill(ServerPlayer p, int r) {
        double range = 3 + r * 1.3;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range),
                e -> e != p && !(e instanceof AbstractVillager))) {
            if (t.distanceTo(p) > range) continue;
            t.hurt(p.damageSources().playerAttack(p), 4 + r * r);
            t.knockback(r * 0.25, p.getX() - t.getX(), p.getZ() - t.getZ());
        }
        fx(p, 1, r, p.position());
        sound(p, SoundEvents.GENERIC_EXPLODE, 1.4f - r * 0.06f);
    }

    static void effect(ServerPlayer p, MobEffect e, int amp) {
        p.addEffect(new MobEffectInstance(e, 60, amp, false, false));
    }

    static void stat(ServerPlayer p, Attribute a, int n, double v) {
        AttributeInstance i = p.getAttribute(a);
        if (i == null) return;
        UUID id = new UUID(0x7869757869616EL, n);
        AttributeModifier old = i.getModifier(id);
        if (old != null && old.getAmount() == v) return;
        i.removeModifier(id);
        if (v != 0) i.addPermanentModifier(new AttributeModifier(id, "xiuxian", v, AttributeModifier.Operation.ADDITION));
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        CompoundTag d = data(p);
        int cut = d.getInt("xxCut");
        if (cut > 0) cutscene(p, d, cut);
        int star = d.getInt("xxStar");
        if (star > 0) {
            d.putInt("xxStar", star - 1);
            if (star == 1) {
                Vec3 v = new Vec3(d.getDouble("sx"), d.getDouble("sy"), d.getDouble("sz"));
                p.serverLevel().explode(p, v.x, v.y, v.z, 14f, Level.ExplosionInteraction.TNT);
                for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class,
                        new net.minecraft.world.phys.AABB(v, v).inflate(24), x -> x != p && x instanceof Enemy)) {
                    t.hurt(p.damageSources().playerAttack(p), 2000f);
                }
            }
        }
        if (p.tickCount % 20 != 0) return;
        int r = d.getInt("xxRealm");
        boolean still = p.isShiftKeyDown() && p.distanceToSqr(d.getDouble("px"), d.getDouble("py"), d.getDouble("pz")) < 0.05;
        d.putDouble("px", p.getX()); d.putDouble("py", p.getY()); d.putDouble("pz", p.getZ());
        if (still && r < MAX) {
            addQi(p, 10 + r * 6);
            fx(p, 4, r, p.position());
        }
        boolean body = d.getBoolean("xxBody") && r >= MAX;
        stat(p, Attributes.MAX_HEALTH, 1, r * 8 + (r >= MAX ? 80 : 0));
        stat(p, Attributes.ATTACK_DAMAGE, 2, r * r * 0.8 + (body ? 150 : 0));
        stat(p, Attributes.ARMOR, 3, Math.min(30, r * 2));
        stat(p, Attributes.MOVEMENT_SPEED, 4, r * 0.004);
        if (r >= 2) effect(p, MobEffects.REGENERATION, Math.min(r / 4, 3));
        if (r >= 4) effect(p, MobEffects.WATER_BREATHING, 0);
        if (r >= 6) effect(p, MobEffects.FIRE_RESISTANCE, 0);
        if (r >= 9) effect(p, MobEffects.DAMAGE_RESISTANCE, r >= MAX ? 3 : 1);
        if (!p.isCreative() && !p.isSpectator()) {
            if (r >= 7 && !p.getAbilities().mayfly) {
                p.getAbilities().mayfly = true;
                d.putBoolean("xxFly", true);
                p.onUpdateAbilities();
            } else if (r < 7 && d.getBoolean("xxFly")) {
                p.getAbilities().mayfly = false;
                p.getAbilities().flying = false;
                d.putBoolean("xxFly", false);
                p.onUpdateAbilities();
            }
        }
        sync(p);
    }

    @SubscribeEvent
    public void punch(AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getTarget() instanceof LivingEntity t)) return;
        int r = data(p).getInt("xxRealm");
        if (r == 0) return;
        fx(p, 0, r, t.position().add(0, t.getBbHeight() / 2, 0));
        if (r >= 5) {
            for (LivingEntity o : p.level().getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(r * 0.4),
                    x -> x != p && x != t && x instanceof Enemy)) {
                o.hurt(p.damageSources().playerAttack(p), r * r * 0.4f);
            }
        }
    }

    @SubscribeEvent
    public void protect(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && (data(p).getInt("xxCut") > 0 || e.getSource().getEntity() == p)) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void kill(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && e.getEntity() != p) {
            addQi(p, (int) e.getEntity().getMaxHealth() * 2);
        }
    }

    @SubscribeEvent
    public void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("xiuxian").requires(s -> s.hasPermission(2))
                .then(Commands.literal("realm").then(Commands.argument("n", IntegerArgumentType.integer(0, MAX)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    CompoundTag d = data(p);
                    d.putInt("xxRealm", IntegerArgumentType.getInteger(c, "n"));
                    d.putInt("xxQi", 0);
                    d.putBoolean("xxBody", false);
                    sync(p);
                    return 1;
                })))
                .then(Commands.literal("fill").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    addQi(p, 100000);
                    sync(p);
                    return 1;
                })));
    }
}
