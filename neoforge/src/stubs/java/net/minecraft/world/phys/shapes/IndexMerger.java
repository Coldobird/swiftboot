package net.minecraft.world.phys.shapes;

/** Compile-only copy of a package-private vanilla interface. Not packaged. */
public interface IndexMerger {
    boolean forMergedIndexes(IndexConsumer consumer);

    int size();

    interface IndexConsumer {
        boolean merge(int first, int second, int result);
    }
}
