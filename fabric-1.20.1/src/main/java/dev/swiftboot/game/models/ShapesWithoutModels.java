package dev.swiftboot.game.models;

/** The block state each thread is building the shapes of without asking its model. */
public final class ShapesWithoutModels {
    private static final ThreadLocal<Object> STATE = new ThreadLocal<>();

    private ShapesWithoutModels() {
    }

    public static void begin(Object state) {
        STATE.set(state);
    }

    public static void end() {
        STATE.remove();
    }

    public static boolean isBuilding(Object state) {
        return STATE.get() == state;
    }
}
