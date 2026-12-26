package dev.swiftboot.game.network;

import java.util.List;
import java.util.Map;

/** Version and supporter lists of Xaero's maps. The main thread waits for them one after the other. */
public final class XaeroFiles {
    // class that makes the request (to check if the mod is installed) -> URL
    private static final Map<String, String> ADDRESSES = Map.of(
        "xaero/common/misc/Internet.class", "http://data.chocolateminecraft.com/Versions_4/Minimap.dat",
        "xaero/map/misc/Internet.class", "http://data.chocolateminecraft.com/Versions_4/WorldMap.dat",
        "xaero/lib/patreon/Patreon.class", "http://data.chocolateminecraft.com/Versions_4/Patreon2.dat");
    private static final EarlyDownloads DOWNLOADS = new EarlyDownloads(installedAddresses());

    private XaeroFiles() {
    }

    public static EarlyDownloads downloads() {
        return DOWNLOADS;
    }

    private static List<String> installedAddresses() {
        ClassLoader mods = XaeroFiles.class.getClassLoader();
        return ADDRESSES.entrySet().stream().filter(entry -> mods.getResource(entry.getKey()) != null).map(Map.Entry::getValue).toList();
    }
}
