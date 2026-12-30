package dev.swiftboot.game;

import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Changes config/swiftboot.properties. */
public class SettingsScreen extends Screen {
    private static final int WIDTH = 240;
    private static final int HEIGHT = 20;
    private static final int SPACING = 24;

    private final Screen parent;
    private final Predicate<String> isOn;
    private final BiConsumer<String, Boolean> change;

    @SuppressWarnings("unchecked")
    public SettingsScreen(Screen parent) {
        super(Component.literal("Swiftboot"));
        this.parent = parent;
        isOn = (Predicate<String>) System.getProperties().get("swiftboot.isSettingOn");
        change = (BiConsumer<String, Boolean>) System.getProperties().get("swiftboot.changeSetting");
    }

    @Override
    protected void init() {
        int top = height / 2 - 3 * SPACING;
        addText(title, top - SPACING);
        addSetting("showMenuEarly", "Show menu early", top,
            "Shows the main menu while textures and models are still loading. If you join a world right away, that takes a few seconds longer.");
        addSetting("skipRepeatedCodeChecks", "Skip repeated code checks", top + SPACING,
            "Java checks the code of every mod at each start. This skips the checks if the same mods have already started once.");
        addSetting("useWindowsDll", "Use Windows DLL", top + 2 * SPACING,
            "A small Windows file that helps Java read files and hand out memory faster. Without it, big modpacks take about 10 seconds longer to start. Turn it off if Minecraft crashes right after you start it.");
        addSetting("showStartTimer", "Show start timer", top + 3 * SPACING,
            "Shows how long the start has taken so far, and the total in the main menu.");
        addText(Component.literal("Changes apply the next time you start Minecraft."), top + 4 * SPACING);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds((width - WIDTH) / 2, top + 5 * SPACING + HEIGHT / 2, WIDTH, HEIGHT).build());
    }

    private void addText(Component text, int y) {
        addRenderableWidget(new StringWidget(0, y, width, HEIGHT, text, font));
    }

    private void addSetting(String name, String label, int y, String explanation) {
        addRenderableWidget(CycleButton.onOffBuilder(isOn.test(name))
            .withTooltip(on -> Tooltip.create(Component.literal(explanation)))
            .create((width - WIDTH) / 2, y, WIDTH, HEIGHT, Component.literal(label), (button, on) -> {
                change.accept(name, on);
                // stays the same if the file can't be written
                button.setValue(isOn.test(name));
            }));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
