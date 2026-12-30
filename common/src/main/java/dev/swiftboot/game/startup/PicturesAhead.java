package dev.swiftboot.game.startup;

import java.util.Iterator;
import java.util.List;

/** Goes over FancyMenu's pictures and has the next ones loading already. */
public final class PicturesAhead<T> implements Iterator<T> {
    // decoded pictures are large, so a slideshow with hundreds of them must not load all at once
    private static final int AHEAD = 8;

    private final List<T> pictures;
    private int started;
    private int next;

    public PicturesAhead(List<T> pictures) {
        this.pictures = pictures;
    }

    @Override
    public boolean hasNext() {
        return next < pictures.size();
    }

    @Override
    public T next() {
        while (started < Math.min(next + AHEAD, pictures.size())) {
            start(pictures.get(started++));
        }
        return pictures.get(next++);
    }

    private void start(T picture) {
        try {
            // ResourceSupplier.get() starts a thread that loads the picture, FancyMenu calls it again before it waits
            picture.getClass().getMethod("get").invoke(picture);
        } catch (ReflectiveOperationException e) {
            // FancyMenu starts this one itself when it gets there
        }
    }
}
