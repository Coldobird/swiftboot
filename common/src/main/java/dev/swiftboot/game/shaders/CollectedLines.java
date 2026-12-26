package dev.swiftboot.game.shaders;

/** The #version and #extension lines Oculus pulls out of a source during preprocessing. */
public interface CollectedLines {
    String swiftboot$get();

    void swiftboot$restore(String lines);
}
