package dev.swiftboot.early;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class OwnJar {
    private OwnJar() {
    }

    static Path path() {
        String location = OwnJar.class.getProtectionDomain().getCodeSource().getLocation().toString();
        // SecureJarHandler returns "union:/C:/.../swiftboot.jar%23123!/"
        String path = URLDecoder.decode(location.replace("+", "%2B"), StandardCharsets.UTF_8);
        int jarEnd = path.toLowerCase(Locale.ROOT).indexOf(".jar");
        if (jarEnd < 0) {
            throw new IllegalStateException("cannot locate own jar in " + location);
        }
        path = path.substring(path.indexOf(":/") + 1, jarEnd + 4);
        while (path.startsWith("//")) {
            path = path.substring(1);
        }
        Path jar = Path.of(path.matches("/[A-Za-z]:/.*") ? path.substring(1) : path);
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("cannot locate own jar in " + location);
        }
        return jar;
    }
}
