package dev.swiftboot.game.reload;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Zip entries sorted by name, for listing a folder without scanning the whole zip. */
public final class ZipListing {
    private final ZipFile zip;
    private final Entry[] byName;

    private record Entry(String name, int position, ZipEntry entry) {
    }

    public ZipListing(ZipFile zip) {
        this.zip = zip;
        List<Entry> entries = new ArrayList<>(zip.size());
        for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
            ZipEntry entry = all.nextElement();
            entries.add(new Entry(entry.getName(), entries.size(), entry));
        }
        byName = entries.toArray(Entry[]::new);
        Arrays.sort(byName, Comparator.comparing(Entry::name));
    }

    public boolean isOf(ZipFile file) {
        return zip == file;
    }

    /** Entries with this prefix, in zip order. */
    public Enumeration<ZipEntry> startingWith(String prefix) {
        List<Entry> found = new ArrayList<>();
        for (int i = firstNotBefore(prefix); i < byName.length && byName[i].name.startsWith(prefix); i++) {
            found.add(byName[i]);
        }
        found.sort(Comparator.comparingInt(Entry::position));
        return Collections.enumeration(found.stream().map(Entry::entry).toList());
    }

    private int firstNotBefore(String name) {
        int low = 0;
        int high = byName.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (byName[middle].name.compareTo(name) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }
}
