package dev.swiftboot.early;

import java.io.InputStream;
import java.util.Iterator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class NameStream extends ZipInputStream {
    private final Iterator<String> names;

    NameStream(List<String> names) {
        super(InputStream.nullInputStream());
        this.names = names.iterator();
    }

    @Override
    public ZipEntry getNextEntry() {
        return names.hasNext() ? new ZipEntry(names.next()) : null;
    }
}
