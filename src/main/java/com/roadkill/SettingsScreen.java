package com.roadkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

/** Settings that work right in the game (no restart). In single player they apply at once. */
public final class SettingsScreen extends Screen {
    private static final int COL_W = 190;
    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Visceral Roadkill"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<BiFunction<Integer, Integer, AbstractWidget>> items = new ArrayList<>();
        items.add((x, y) -> toggle(x, y, "Аддон", Config.ENABLED));
        items.add((x, y) -> toggle(x, y, "Сбивать игроков", Config.HIT_PLAYERS));
        items.add((x, y) -> toggle(x, y, "Рэгдол при ударе", Config.RAGDOLL));
        items.add((x, y) -> toggle(x, y, "Рэгдол при выкл. в Visceral", Config.FORCE_KNOCKDOWNS));
        for (Config.Setting s : Config.SETTINGS) {
            items.add((x, y) -> new Slider(x, y, COL_W, s));
        }
        items.add((x, y) -> new IntSlider(x, y, COL_W, "Пауза между ударами (тики)", Config.HIT_COOLDOWN, 1, 40));

        int perCol = (items.size() + 1) / 2;
        for (int i = 0; i < items.size(); i++) {
            int col = i / perCol;
            int row = i % perCol;
            int x = 8 + col * (COL_W + 8);
            int y = 30 + row * 22;
            addRenderableWidget(items.get(i).apply(x, y));
        }

        int by = height - 28;
        addRenderableWidget(Button.builder(Component.literal("Сбросить всё"), b -> {
            for (Config.Setting s : Config.SETTINGS) s.value.set(s.def);
            Config.ENABLED.set(true);
            Config.HIT_PLAYERS.set(false);
            Config.RAGDOLL.set(true);
            Config.FORCE_KNOCKDOWNS.set(true);
            Config.HIT_COOLDOWN.set(8);
            rebuildWidgets();
        }).bounds(8, by, 120, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Готово"), b -> onClose())
                .bounds(8 + COL_W + 8, by, 120, 20).build());
    }

    private static Button toggle(int x, int y, String label, ForgeConfigSpec.BooleanValue v) {
        return Button.builder(text(label, v.get()), b -> {
            v.set(!v.get());
            b.setMessage(text(label, v.get()));
        }).bounds(x, y, COL_W, 20).build();
    }

    private static Component text(String label, boolean on) {
        return Component.literal(label + ": " + (on ? "вкл" : "выкл"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.drawCenteredString(font, "Visceral Roadkill", width / 2, 10, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public void onClose() {
        try {
            Config.SPEC.save();
        } catch (Throwable t) {
            Roadkill.LOGGER.warn("Could not save the config: {}", t.toString());
        }
        minecraft.setScreen(parent);
    }

    private static final class Slider extends AbstractSliderButton {
        private final Config.Setting s;

        Slider(int x, int y, int w, Config.Setting s) {
            super(x, y, w, 20, Component.empty(), (s.value.get() - s.min) / (s.max - s.min));
            this.s = s;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            double v = s.min + this.value * (s.max - s.min);
            setMessage(Component.literal(s.label + ": " + String.format(Locale.ROOT, "%.3f", v)));
        }

        @Override
        protected void applyValue() {
            s.value.set(s.min + this.value * (s.max - s.min));
        }
    }

    private static final class IntSlider extends AbstractSliderButton {
        private final String label;
        private final ForgeConfigSpec.IntValue v;
        private final int min, max;

        IntSlider(int x, int y, int w, String label, ForgeConfigSpec.IntValue v, int min, int max) {
            super(x, y, w, 20, Component.empty(), (double) (v.get() - min) / (max - min));
            this.label = label;
            this.v = v;
            this.min = min;
            this.max = max;
            updateMessage();
        }

        private int current() {
            return (int) Math.round(min + this.value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + current()));
        }

        @Override
        protected void applyValue() {
            v.set(current());
        }
    }
}
