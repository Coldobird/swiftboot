package dev.swiftboot.game.timer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/** Shows the time since Java started in the top right corner. */
public final class StartTimer {
    private static final long MENU_MILLIS = 15_000;
    private static final int MARGIN = 6;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF3F3F3F;
    // The font isn't loaded yet on the loading screen. 3x5 pixels per character, a row is an octal digit.
    private static final int[] DIGITS = {075557, 026227, 071747, 071717, 055711, 074717, 074757, 071111, 075757, 075717};
    private static final int COLON = 002020;
    private static final int ROWS = 5;
    private static final int COLUMNS = 3;
    private static final int PIXEL = 2;

    @SuppressWarnings("unchecked")
    private static final boolean ON = ((Predicate<String>) System.getProperties().get("swiftboot.isSettingOn")).test("showStartTimer");
    private static final long START = ManagementFactory.getRuntimeMXBean().getStartTime();
    // 0 until the menu shows
    private static long total;

    private StartTimer() {
    }

    public static void stop() {
        if (total == 0) {
            total = System.currentTimeMillis() - START;
        }
    }

    public static void drawLoading() {
        if (!ON || total != 0 || isShownInWindow()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        GuiGraphics graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
        // the loader's loading screen replaces the projection of the GUI, and vanilla draws the GUI far away
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, graphics.guiWidth(), graphics.guiHeight(), 0, -1000, 22_000), VertexSorting.ORTHOGRAPHIC_Z);
        String time = format(System.currentTimeMillis() - START);
        int left = graphics.guiWidth() - MARGIN - (time.length() * (COLUMNS + 1) - 1) * PIXEL;
        for (int i = 0; i < time.length(); i++) {
            int x = left + i * (COLUMNS + 1) * PIXEL;
            int shape = time.charAt(i) == ':' ? COLON : DIGITS[time.charAt(i) - '0'];
            drawShape(graphics, shape, x + 1, MARGIN + 1, SHADOW);
            drawShape(graphics, shape, x, MARGIN, WHITE);
        }
        graphics.flush();
        RenderSystem.setProjectionMatrix(projection, sorting);
    }

    // the loader's loading window also shows it, and usually stays until the menu
    private static boolean isShownInWindow() {
        return System.getProperties().get("swiftboot.windowTimerShown") instanceof Long shown && System.currentTimeMillis() - shown < 1000;
    }

    private static void drawShape(GuiGraphics graphics, int shape, int left, int top, int color) {
        for (int pixel = 0; pixel < ROWS * COLUMNS; pixel++) {
            if ((shape >> ROWS * COLUMNS - 1 - pixel & 1) != 0) {
                int x = left + pixel % COLUMNS * PIXEL;
                int y = top + pixel / COLUMNS * PIXEL;
                graphics.fill(RenderType.guiOverlay(), x, y, x + PIXEL, y + PIXEL, color);
            }
        }
    }

    public static void drawMenu(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (ON && total != 0 && minecraft.level == null && System.currentTimeMillis() < START + total + MENU_MILLIS) {
            String text = "Started in " + format(total);
            graphics.drawString(minecraft.font, text, graphics.guiWidth() - MARGIN - minecraft.font.width(text), MARGIN, WHITE);
        }
    }

    private static String format(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
