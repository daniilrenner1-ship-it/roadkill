package com.roadkill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Roadkill.MODID)
public final class VehicleHits {
    /** all Immersive Vehicles entities currently loaded on the server */
    private static final Set<Entity> BUILDERS = new HashSet<>();
    private static final Map<Entity, Vec3> LAST = new HashMap<>();
    private static final Map<UUID, Long> HIT = new HashMap<>();
    private static final Set<Entity> LOGGED = new HashSet<>();

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide()) return;
        if (Bridge.isBuilder(e.getEntity())) BUILDERS.add(e.getEntity());
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent e) {
        BUILDERS.remove(e.getEntity());
        LAST.remove(e.getEntity());
        LOGGED.remove(e.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        BUILDERS.clear();
        LOGGED.clear();
        LAST.clear();
        HIT.clear();
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.side != LogicalSide.SERVER) return;
        if (!(e.level instanceof ServerLevel level)) return;
        if (!Config.ENABLED.get() || BUILDERS.isEmpty()) return;

        for (Entity v : new ArrayList<>(BUILDERS)) {
            if (v.level() != level || v.isRemoved()) continue;
            process(level, v);
        }
        if (level.getGameTime() % 200 == 0) {
            long now = level.getGameTime();
            HIT.values().removeIf(t -> now - t > 100);
        }
    }

    private static void process(ServerLevel level, Entity v) {
        Vec3 pos = v.position();
        Vec3 last = LAST.put(v, pos);
        if (last == null || !Bridge.isVehicle(v)) return;

        Vec3 motion = pos.subtract(last);
        double kmh = motion.length() * 20.0 * 3.6;
        if (kmh < Config.MIN_KMH.get()) return;

        List<AABB> boxes = Bridge.boxes(v);
        if (LOGGED.add(v)) {
            Roadkill.LOGGER.info("Roadkill: vehicle detected ({} boxes), speed {} km/h", boxes.size(), (int) kmh);
        }
        AABB all = boxes.get(0);
        for (AABB b : boxes) all = all.minmax(b);
        AABB search = all.inflate(1.0).expandTowards(motion);

        boolean hitPlayers = Config.HIT_PLAYERS.get();
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, search,
                x -> x.isAlive() && !(x instanceof ArmorStand) && !x.isSpectator()
                        && (hitPlayers || !(x instanceof Player)) && !isRider(x))) {
            AABB tb = t.getBoundingBox();
            for (AABB b : boxes) {
                // somebody standing on the roof is not run over
                if (t.getY() >= b.maxY - 0.2) continue;
                if (b.inflate(0.1).expandTowards(motion).intersects(tb)) {
                    hit(level, v, t, motion, kmh);
                    break;
                }
            }
        }
    }

    private static boolean isRider(LivingEntity t) {
        Entity veh = t.getVehicle();
        return veh != null && veh.getClass().getName().startsWith("mcinterface1201.");
    }

    private static ServerPlayer driver(ServerLevel level, Entity v) {
        ServerPlayer best = null;
        double bestDist = 64.0;
        for (ServerPlayer p : level.players()) {
            Entity veh = p.getVehicle();
            if (veh != null && veh.getClass().getName().contains("BuilderEntityLinkedSeat")) {
                double d = p.distanceToSqr(v);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
        }
        return best;
    }

    private static void hit(ServerLevel level, Entity v, LivingEntity t, Vec3 motion, double kmh) {
        long now = level.getGameTime();
        Long prev = HIT.get(t.getUUID());
        if (prev != null && now - prev < Config.HIT_COOLDOWN.get()) return;
        HIT.put(t.getUUID(), now);

        double damage = Math.min(Config.MAX_DAMAGE.get(), Config.DAMAGE_PER_KMH.get() * kmh);

        // direction: mostly where the vehicle goes, a little away from its centre
        Vec3 fwd = new Vec3(motion.x, 0, motion.z);
        fwd = fwd.lengthSqr() > 1.0E-6 ? fwd.normalize() : Vec3.ZERO;
        Vec3 away = new Vec3(t.getX() - v.getX(), 0, t.getZ() - v.getZ());
        away = away.lengthSqr() > 1.0E-6 ? away.normalize() : Vec3.ZERO;
        Vec3 dir = fwd.scale(0.8).add(away.scale(0.2));
        dir = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : fwd;

        double hs = Math.min(Config.MAX_KNOCKBACK.get(), Config.KNOCKBACK_PER_KMH.get() * kmh);
        double up = Math.min(Config.MAX_LIFT.get(), Config.LIFT_BASE.get() + Config.LIFT_PER_KMH.get() * kmh);
        Vec3 vel = new Vec3(dir.x * hs, up, dir.z * hs);

        // the launch speed is set BEFORE the damage, so that Visceral's ragdoll is thrown the same way
        t.invulnerableTime = 0;
        t.setOnGround(false);
        t.setDeltaMovement(vel);
        t.hurtMarked = true;

        Bridge.bodyHint(t);
        t.hurt(source(level, v, driver(level, v)), (float) damage);

        boolean ragdolled = false;
        if (t.isAlive()) {
            t.setDeltaMovement(vel);
            t.hurtMarked = true;
            if (Config.RAGDOLL.get()) {
                int ticks = (int) Math.min(Config.RAGDOLL_MAX.get(),
                        Config.RAGDOLL_BASE.get() + Config.RAGDOLL_PER_KMH.get() * kmh);
                // alive mobs go limp like a ragdoll right now (dead ones already become a ragdoll)
                ragdolled = Bridge.ragdoll(t, Math.max(ticks, 1), vel);
            }
        }
        Roadkill.LOGGER.info("Roadkill: hit {} at {} km/h, damage {}, alive={}, ragdoll={}",
                t.getType().getDescriptionId(), (int) kmh, (int) damage, t.isAlive(), ragdolled);
        level.playSound(null, t.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL,
                1.0f, 0.6f + level.random.nextFloat() * 0.2f);
    }

    private static DamageSource source(ServerLevel level, Entity vehicle, ServerPlayer driver) {
        Holder<DamageType> type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamageTypes.FLY_INTO_WALL);
        return new DamageSource(type, vehicle, driver);
    }

    private VehicleHits() {}
}
