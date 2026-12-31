package dev.swiftboot.early;

import net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper;

/** First code of ours that runs. FML calls it right before opening the early window. */
public final class EarlyBootstrap implements GraphicsBootstrapper {
    @Override
    public String name() {
        return "swiftboot";
    }

    @Override
    public void bootstrap(String[] arguments) {
        if (!Startup.isDisabled()) {
            Startup.begin(arguments);
        }
    }
}
