package com.roadkill;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.BooleanValue HIT_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue RAGDOLL;
    public static final ForgeConfigSpec.BooleanValue FORCE_KNOCKDOWNS;
    public static final ForgeConfigSpec.DoubleValue RAGDOLL_BASE;
    public static final ForgeConfigSpec.DoubleValue RAGDOLL_PER_KMH;
    public static final ForgeConfigSpec.DoubleValue RAGDOLL_MAX;
    public static final ForgeConfigSpec.DoubleValue MIN_KMH;
    public static final ForgeConfigSpec.DoubleValue DAMAGE_PER_KMH;
    public static final ForgeConfigSpec.DoubleValue MAX_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue KNOCKBACK_PER_KMH;
    public static final ForgeConfigSpec.DoubleValue MAX_KNOCKBACK;
    public static final ForgeConfigSpec.DoubleValue LIFT_BASE;
    public static final ForgeConfigSpec.DoubleValue LIFT_PER_KMH;
    public static final ForgeConfigSpec.DoubleValue MAX_LIFT;
    public static final ForgeConfigSpec.IntValue HIT_COOLDOWN;

    /** One slider of the in-game settings screen. */
    public static final class Setting {
        public final String label;
        public final ForgeConfigSpec.DoubleValue value;
        public final double def, min, max;

        Setting(String label, ForgeConfigSpec.DoubleValue value, double def, double min, double max) {
            this.label = label;
            this.value = value;
            this.def = def;
            this.min = min;
            this.max = max;
        }
    }

    public static final List<Setting> SETTINGS = new ArrayList<>();

    private static ForgeConfigSpec.DoubleValue num(ForgeConfigSpec.Builder b, String label, String comment,
                                                   String key, double def, double min, double max) {
        ForgeConfigSpec.DoubleValue v = b.comment(comment).defineInRange(key, def, min, max);
        SETTINGS.add(new Setting(label, v, def, min, max));
        return v;
    }

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ENABLED = b.comment("Turn the whole addon on/off").define("enabled", true);
        HIT_PLAYERS = b.comment("Vehicles also hit players (not only mobs)").define("hitPlayers", false);
        RAGDOLL = b.comment("A hit mob falls into a ragdoll at once (Visceral knockdown), even if it survives")
                .define("ragdollOnHit", true);
        FORCE_KNOCKDOWNS = b.comment("Ragdoll works even when Visceral's 'Half ragdoll on hits' is switched off "
                + "(only for hits by vehicles, Visceral's own file is not changed)")
                .define("forceVisceralKnockdowns", true);
        MIN_KMH = num(b, "Мин. скорость (км/ч)", "Below this speed (km/h) a vehicle does not hurt anyone",
                "minSpeedKmh", 12.0, 0.0, 200.0);
        DAMAGE_PER_KMH = num(b, "Урон за 1 км/ч", "Damage (HP, 2 HP = 1 heart) per km/h. 0.4: 50 km/h = 20 HP",
                "damagePerKmh", 0.4, 0.0, 5.0);
        MAX_DAMAGE = num(b, "Макс. урон (HP)", "Damage limit", "maxDamage", 500.0, 1.0, 1000.0);
        KNOCKBACK_PER_KMH = num(b, "Отброс за 1 км/ч", "Horizontal launch speed (blocks per tick) per km/h",
                "knockbackPerKmh", 0.025, 0.0, 0.2);
        MAX_KNOCKBACK = num(b, "Макс. отброс", "Horizontal launch limit", "maxKnockback", 4.0, 0.0, 10.0);
        LIFT_BASE = num(b, "Подброс вверх", "Upward launch speed at any speed", "liftBase", 0.25, 0.0, 2.0);
        LIFT_PER_KMH = num(b, "Подброс за 1 км/ч", "Extra upward launch per km/h", "liftPerKmh", 0.004, 0.0, 0.05);
        MAX_LIFT = num(b, "Макс. подброс", "Upward launch limit", "maxLift", 0.9, 0.0, 3.0);
        RAGDOLL_BASE = num(b, "Рэгдол: базово (тики)", "How long a hit mob stays in ragdoll (ticks), at any speed",
                "ragdollBaseTicks", 40.0, 0.0, 400.0);
        RAGDOLL_PER_KMH = num(b, "Рэгдол: +тиков за 1 км/ч", "Extra ragdoll ticks per km/h",
                "ragdollTicksPerKmh", 0.6, 0.0, 10.0);
        RAGDOLL_MAX = num(b, "Рэгдол: максимум (тики)", "Longest ragdoll time (ticks)",
                "ragdollMaxTicks", 200.0, 10.0, 1200.0);
        HIT_COOLDOWN = b.comment("Ticks before the same mob can be hit again")
                .defineInRange("hitCooldownTicks", 8, 1, 200);
        SPEC = b.build();
    }

    private Config() {}
}
