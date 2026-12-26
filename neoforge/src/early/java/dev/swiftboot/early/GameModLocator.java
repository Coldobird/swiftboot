package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import java.net.URL;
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
        if (Boolean.getBoolean("swiftboot.disable")) {
            return;
        }
        try {
            URL nested = GameModLocator.class.getResource(NESTED_MOD);
            pipeline.addJarContent(JarContents.of(Path.of(nested.toURI())), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
        } catch (Exception error) {
            System.err.println("[Swiftboot] Could not load the game patches: " + error);
        }
    }

    @Override
    public String toString() {
        return "swiftboot";
    }
}
