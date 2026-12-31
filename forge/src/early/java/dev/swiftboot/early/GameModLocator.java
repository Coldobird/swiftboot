package dev.swiftboot.early;

import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileModLocator;

/** Forge doesn't load jars with early services as mods, so this passes it the nested game jar. */
public final class GameModLocator extends AbstractJarFileModLocator {
    private static final String NESTED_MOD = "/META-INF/jarjar/swiftboot-game.jar";

    @Override
    public Stream<Path> scanCandidates() {
        if (Startup.isDisabled()) {
            return Stream.empty();
        }
        try {
            return Stream.of(open(Path.of(GameModLocator.class.getResource(NESTED_MOD).toURI())));
        } catch (Exception error) {
            Log.problem("Could not load the game patches", error);
            return Stream.empty();
        }
    }

    // same way Forge opens Jar-in-Jar files
    private static Path open(Path nested) throws IOException, URISyntaxException {
        URI address = new URI("jij:" + nested.toAbsolutePath().toUri().getRawSchemeSpecificPart()).normalize();
        return FileSystems.newFileSystem(address, Map.of("packagePath", nested)).getPath("/");
    }

    @Override
    public String name() {
        return "swiftboot";
    }

    @Override
    public void initArguments(Map<String, ?> arguments) {
    }
}
