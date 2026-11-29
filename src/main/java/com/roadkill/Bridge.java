package com.roadkill;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;

/** Access to Immersive Vehicles (mts) and Visceral by reflection, so no extra libraries are needed to build. */
public final class Bridge {
    private static boolean tried;
    private static Class<?> builderClass;
    private static Field fEntity, fCollision;
    private static Method mBoxes;
    private static Method mHint;
    private static Object bodyHint;
    private static Method mFling, mLaunch, mDowned;
    /** Visceral's "Half ragdoll on hits" option (VisceralConfig.COMMON.knockdowns) and the cache field of Forge config values */
    private static ForgeConfigSpec.BooleanValue kdOption;
    private static Field fCached;

    private static synchronized void init() {
        if (tried) return;
        tried = true;
        try {
            builderClass = Class.forName("mcinterface1201.BuilderEntityExisting");
            fEntity = builderClass.getDeclaredField("entity");
            fEntity.setAccessible(true);
            fCollision = builderClass.getDeclaredField("collisionBoxes");
            fCollision.setAccessible(true);
            Class<?> coll = Class.forName("mcinterface1201.WrapperAABBCollective");
            mBoxes = coll.getMethod("getBoxes");
        } catch (Throwable t) {
            builderClass = null;
            Roadkill.LOGGER.info("Immersive Vehicles not found, nothing to do: {}", t.toString());
        }
        try {
            Class<?> kd = Class.forName("dev.tomer.visceral.hit.Knockdowns");
            mFling = kd.getMethod("fling", LivingEntity.class, int.class, Vec3.class);
            mLaunch = kd.getMethod("launch", LivingEntity.class, int.class, Vec3.class);
            mDowned = kd.getMethod("isDowned", Entity.class);
            try {
                Class<?> cfg = Class.forName("dev.tomer.visceral.config.VisceralConfig");
                Object common = cfg.getField("COMMON").get(null);
                kdOption = (ForgeConfigSpec.BooleanValue) common.getClass().getField("knockdowns").get(common);
                fCached = ForgeConfigSpec.ConfigValue.class.getDeclaredField("cachedValue");
                fCached.setAccessible(true);
            } catch (Throwable t) {
                kdOption = null;
                Roadkill.LOGGER.info("Cannot reach Visceral's knockdown option, it must be enabled by hand: {}",
                        t.toString());
            }
        } catch (Throwable t) {
            mFling = null;
            Roadkill.LOGGER.info("Visceral knockdowns not available: {}", t.toString());
        }
        try {
            Class<?> hits = Class.forName("dev.tomer.visceral.hit.ServerHitEvents");
            Class<?> part = Class.forName("dev.tomer.visceral.hit.PartHint");
            for (Object o : part.getEnumConstants()) {
                if (((Enum<?>) o).name().equals("BODY")) bodyHint = o;
            }
            mHint = hits.getMethod("hint", LivingEntity.class, part);
        } catch (Throwable t) {
            mHint = null;
            Roadkill.LOGGER.info("Visceral hint not available: {}", t.toString());
        }
    }

    /** true for any Immersive Vehicles entity (vehicle, bullet, ...) - checked more closely later */
    public static boolean isBuilder(Entity e) {
        init();
        return builderClass != null && builderClass.isInstance(e);
    }

    /** true when the builder really holds a vehicle (set a moment after the entity joins the world) */
    public static boolean isVehicle(Entity builder) {
        init();
        if (builderClass == null) return false;
        try {
            Object ent = fEntity.get(builder);
            return ent != null && ent.getClass().getName().contains("EntityVehicle");
        } catch (Throwable t) {
            return false;
        }
    }

    /** world space collision boxes of the vehicle */
    public static List<AABB> boxes(Entity builder) {
        init();
        List<AABB> out = new ArrayList<>();
        try {
            Object coll = fCollision.get(builder);
            if (coll != null) {
                Object set = mBoxes.invoke(coll);
                if (set instanceof Collection<?> c) {
                    for (Object o : c) {
                        if (o instanceof AABB a) out.add(a);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (out.isEmpty()) out.add(builder.getBoundingBox());
        return out;
    }

    /** Visceral: the next damage hits the whole body, so the ragdoll falls like a run over body. */
    public static void bodyHint(LivingEntity e) {
        init();
        if (mHint == null || bodyHint == null) return;
        try {
            mHint.invoke(null, e, bodyHint);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Visceral: the (living) mob goes limp as a ragdoll and is thrown with the given velocity.
     * A mob that is already down is simply thrown again. Returns true when Visceral took over.
     */
    public static boolean ragdoll(LivingEntity e, int ticks, Vec3 velocity) {
        init();
        if (mFling == null) return false;
        boolean forced = false;
        try {
            if ((Boolean) mDowned.invoke(null, e)) {
                mLaunch.invoke(null, e, ticks, velocity);
                return true;
            }
            // Visceral only allows this when "Half ragdoll on hits" is on. Pretend it is on just for this call
            // (only the in-memory value, the config file is not touched).
            if (Config.FORCE_KNOCKDOWNS.get() && kdOption != null && fCached != null && !kdOption.get()) {
                fCached.set(kdOption, Boolean.TRUE);
                forced = true;
            }
            return (Boolean) mFling.invoke(null, e, ticks, velocity);
        } catch (Throwable t) {
            Roadkill.LOGGER.warn("Visceral ragdoll failed: {}", t.toString());
            return false;
        } finally {
            if (forced) {
                try {
                    fCached.set(kdOption, null);   // back to the real value from the config
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private Bridge() {}
}
