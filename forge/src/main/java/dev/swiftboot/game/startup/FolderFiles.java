package dev.swiftboot.game.startup;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class FolderFiles extends SimpleFileVisitor<Path> {
    private final Path folder;
    private final List<String> names = new ArrayList<>();
    private boolean linked;

    private FolderFiles(Path folder) {
        this.folder = folder;
    }

    /** Null if it isn't a plain folder. */
    @SuppressWarnings("unchecked")
    public static List<Path> below(Path root) {
        Object folderOf = System.getProperties().get("swiftboot.folderOf");
        Object folder = folderOf == null ? null : ((Function<Object, Object>) folderOf).apply(new Object[] {root});
        if (folder == null) {
            return null;
        }
        FolderFiles files = new FolderFiles((Path) folder);
        try {
            Files.walkFileTree(files.folder, files);
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return files.linked ? null : files.names.stream().map(root::resolve).toList();
    }

    @Override
    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
        if (attributes.isSymbolicLink() || attributes.isOther()) {
            linked = true;
            return FileVisitResult.TERMINATE;
        }
        names.add(folder.relativize(file).toString().replace(folder.getFileSystem().getSeparator(), "/"));
        return FileVisitResult.CONTINUE;
    }
}
