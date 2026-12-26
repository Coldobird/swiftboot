package net.irisshaders.iris.shaderpack.materialmap;

public final class WorldRenderingSettings {
    public static final WorldRenderingSettings INSTANCE = new WorldRenderingSettings();
    private boolean separateAo;

    public void setSeparateAo(boolean separate) {
        separateAo = separate;
    }
}
