package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/** FML doesn't load jars with early services as mods, so this passes it the nested game jar. */
public final class GameModLocator implements IModFileCandidateLocator {
    private static final String NESTED_MOD = "/META-INF/jarjar/swiftboot-game.jar";

    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        if (Startup.isDisabled()) {
            return;
        }
        try {
            pipeline.addJarContent(JarContents.of(gameJar()), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
        } catch (Exception error) {
            Log.problem("Could not load the game patches", error);
        }
    }

    // as a file of its own, because mods like Roxy 0.5 call toFile() on the path of every mod
    private static Path gameJar() throws Exception {
        try (InputStream nested = GameModLocator.class.getResourceAsStream(NESTED_MOD)) {
            return Startup.begin().extractGameJar(nested.readAllBytes());
        } catch (IOException error) {
            Log.problem("Could not extract the game patches", error);
            return Path.of(GameModLocator.class.getResource(NESTED_MOD).toURI());
        }
    }

    @Override
    public String toString() {
        return "swiftboot";
    }
}
