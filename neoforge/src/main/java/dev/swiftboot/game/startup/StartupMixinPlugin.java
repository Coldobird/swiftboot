package dev.swiftboot.game.startup;

import dev.swiftboot.game.InstalledTargets;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.loading.LoadingModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Only applies patches that depend on another mod's exact code if that code hasn't changed. */
public final class StartupMixinPlugin extends InstalledTargets {
    private static final Logger LOGGER = LoggerFactory.getLogger("Swiftboot");
    private static final Map<String, KnownCode> KNOWN_CODE = Map.of(
        "AdAstraPipeMixin", new KnownCode("ad_astra", 1514941307, List.of(
            "earth/terrarium/adastra/common/blocks/pipes/PipeBlock.makeShape",
            "earth/terrarium/adastra/common/blocks/properties/PipeProperty.isNone")),
        "HeatPipeMixin", new KnownCode("sta", -490235895, List.of(
            "net/multyfora/sta/reactor/ReactorHeatPipeBlock.makeShape",
            "net/multyfora/sta/reactor/ReactorHeatPipeBlock.arm",
            "net/multyfora/sta/reactor/ReactorHeatPipeBlock$Side.connected")));

    private static final Map<String, String> REQUIRED_MODS = Map.of("MoreCullingShapesMixin", "moreculling");

    private record KnownCode(String mod, int fingerprint, List<String> methods) {
        boolean isPresent() {
            if (LoadingModList.get().getModFileById(mod) == null) {
                return false;
            }
            try {
                int actual = CodeFingerprint.of(StartupMixinPlugin.class.getClassLoader(), methods);
                if (actual != fingerprint) {
                    LOGGER.info("Not patching {}: its code has changed (hash {})", mod, actual);
                }
                return actual == fingerprint;
            } catch (Exception | LinkageError error) {
                LOGGER.info("Not patching {}: {}", mod, error.toString());
                return false;
            }
        }
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        String name = mixin.substring(mixin.lastIndexOf('.') + 1);
        String required = REQUIRED_MODS.get(name);
        if (required != null && LoadingModList.get().getModFileById(required) == null) {
            return false;
        }
        KnownCode code = KNOWN_CODE.get(name);
        return super.shouldApplyMixin(target, mixin) && (code == null || code.isPresent());
    }
}
