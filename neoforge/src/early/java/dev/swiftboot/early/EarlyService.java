package dev.swiftboot.early;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;
import java.util.List;
import java.util.Set;

/** Created by ModLauncher before mod scanning and called again once all mods are found. */
public final class EarlyService implements ITransformationService {
    private static final String MODERNFIX_LAZY_MODELS = "modernfix.config.mixin.perf.dynamic_resources";

    public EarlyService() {
        if (Startup.isDisabled()) {
            return;
        }
        if (System.getProperty(MODERNFIX_LAZY_MODELS) == null && !Boolean.getBoolean("swiftboot.eagerModels")) {
            System.setProperty(MODERNFIX_LAZY_MODELS, "true");
        }
        Startup.begin();
    }

    @Override
    public String name() {
        return "swiftboot";
    }

    @Override
    public void initialize(IEnvironment environment) {
        if (Startup.isDisabled()) {
            return;
        }
        environment.getProperty(IEnvironment.Keys.LAUNCHTARGET.get()).ifPresent(ClassLoading::launchTarget);
        environment.getProperty(IEnvironment.Keys.GAMEDIR.get())
            .ifPresent(game -> Warmup.start("config files", new ConfigWarmup(game.resolve("config"))));
        Warmup.start("hardware details", () -> new HardwareWarmup().run());
    }

    @Override
    public void onLoad(IEnvironment environment, Set<String> otherServices) {
    }

    @Override
    public List<Resource> completeScan(IModuleLayerManager layerManager) {
        if (!Startup.isDisabled()) {
            Startup.begin().discoveryFinished();
        }
        return List.of();
    }

    @Override
    public List<? extends ITransformer<?>> transformers() {
        return List.of();
    }
}
