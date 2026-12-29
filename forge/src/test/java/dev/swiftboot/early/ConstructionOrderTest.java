package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.IModInfo.Ordering;

public final class ConstructionOrderTest {
    private final ConstructionOrder order = new ConstructionOrder();
    private final Queue<Runnable> waiting = new ArrayDeque<>();
    private final List<String> constructed = new ArrayList<>();

    public static void main(String[] args) {
        new ConstructionOrderTest().dependenciesFirst();
        new ConstructionOrderTest().othersDoNotWait();
        new ConstructionOrderTest().jeiAfterMods();
        new ConstructionOrderTest().brokenDependency();
        System.out.println("OK: mods wait for what they require");
    }

    private void dependenciesFirst() {
        construct("library");
        construct("mod", dependency("library", true, Ordering.NONE));
        construct("addon", dependency("mod", true, Ordering.AFTER));
        construct("other");
        runAll();
        // a mod that had to wait is still constructed before those behind it
        check(constructed.equals(List.of("library", "mod", "addon", "other")), "order " + constructed);
    }

    private void othersDoNotWait() {
        construct("forge");
        construct("earlier");
        construct("mod", dependency("forge", true, Ordering.AFTER), dependency("earlier", false, Ordering.AFTER), dependency("earlier", true, Ordering.BEFORE),
            dependency("missing", true, Ordering.AFTER));
        check(waiting.size() == 3, "only " + waiting.size() + " of 3 mods can start");
        runAll();
        check(constructed.equals(List.of("forge", "earlier", "mod")), "order " + constructed);
    }

    // JEI loads the plugins of all mods, also of those added after it
    private void jeiAfterMods() {
        construct("library");
        construct("jei");
        construct("jeiaddon", dependency("jei", true, Ordering.AFTER));
        construct("secondaddon", dependency("jeiaddon", true, Ordering.AFTER));
        construct("mod", dependency("library", true, Ordering.AFTER), dependency("jei", false, Ordering.AFTER));
        runAll();
        check(constructed.equals(List.of("library", "mod", "jei", "jeiaddon", "secondaddon")), "order " + constructed);
    }

    private void brokenDependency() {
        order.apply(waiting::add, mod("broken")).execute(() -> {
            throw new IllegalStateException("broken");
        });
        construct("addon", dependency("broken", true, Ordering.AFTER));
        try {
            waiting.remove().run();
        } catch (IllegalStateException expected) {
            constructed.add("broken");
        }
        runAll();
        check(constructed.equals(List.of("broken", "addon")), "order " + constructed);
    }

    private void construct(String id, IModInfo.ModVersion... dependencies) {
        order.apply(waiting::add, mod(id, dependencies)).execute(() -> constructed.add(id));
    }

    private void runAll() {
        while (!waiting.isEmpty()) {
            waiting.remove().run();
        }
    }

    private static IModInfo mod(String id, IModInfo.ModVersion... dependencies) {
        return (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class}, (proxy, method, arguments) ->
            switch (method.getName()) {
                case "getModId" -> id;
                case "getDependencies" -> List.of(dependencies);
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    private static IModInfo.ModVersion dependency(String id, boolean mandatory, Ordering ordering) {
        return (IModInfo.ModVersion) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.ModVersion.class}, (proxy, method, arguments) ->
            switch (method.getName()) {
                case "getModId" -> id;
                case "isMandatory" -> mandatory;
                case "getOrdering" -> ordering;
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }
}
