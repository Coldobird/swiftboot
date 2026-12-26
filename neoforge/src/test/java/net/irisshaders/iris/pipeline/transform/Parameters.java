package net.irisshaders.iris.pipeline.transform;

public final class Parameters {
    public enum Patch { COMPOSITE, VANILLA }

    public final Patch patch;
    private final boolean lines;

    public Parameters(Patch patch, boolean lines) {
        this.patch = patch;
        this.lines = lines;
    }
}
