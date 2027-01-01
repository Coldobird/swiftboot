package dev.swiftboot.game.menu;

import dev.swiftboot.game.GameLog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.EditServerScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shows the title screen while models and textures are still loading. Anything that could need those, like joining a
 * world, waits.
 */
public final class EarlyMenu {
    private static final Logger LOGGER = LoggerFactory.getLogger("swiftboot");
    private static final Set<Class<? extends Screen>> ALLOWED_SCREENS = Set.of(TitleScreen.class, AccessibilityOnboardingScreen.class, SelectWorldScreen.class,
        SafetyScreen.class, JoinMultiplayerScreen.class, DirectJoinServerScreen.class, EditServerScreen.class);
    // while the mouse is moving, a step that could cause a stutter is delayed by at most this
    private static final long MAX_STEP_DELAY = 2_000_000_000L;
    private static final long MOUSE_IDLE = 200_000_000L;
    // short steps share a frame, some listeners queue hundreds
    private static final long STEPS_PER_FRAME = 8_000_000L;
    private static final long LOADING_SCREEN_FRAME = 50_000_000L;
    // "below normal" on Windows
    public static final int LOW_PRIORITY = 3;

    // the initial load or its repeat; null before, after, and if the feature is off
    private static EarlyMenu current;
    // still waits for its list of listeners
    private static EarlyMenu starting;
    private static boolean created;
    // a mod asked for another reload during the first one, usually because its listener was registered too late
    private static boolean repeatNext;
    // until then, screens that open belong to the start of the game
    private static boolean playerActed;
    // last screen or request that was blocked because the game was reloading
    private static Runnable blockedRequest;
    private static int requestNumber;

    // true while a crash could be the early menu's fault
    private final Consumer<Boolean> crashMarker;
    private final long startTime = System.nanoTime();
    private final CompletableFuture<Void> menuReady = new CompletableFuture<>();
    // queued render thread work, only touched from that thread
    private final Queue<Runnable> steps = new ArrayDeque<>();
    // callbacks from other mods that expect everything to be loaded
    private final List<Runnable> postponed = new ArrayList<>();
    private final Set<PackResources> keptOpen = new HashSet<>();
    private Runnable finishReload = () -> { };
    private final LoadingScreenCallbacks callbacks = new LoadingScreenCallbacks(this::endLoadingScreen);
    private final MenuMods menuMods = new MenuMods();
    // the second reload of the start, with everything from the first one already loaded
    private final boolean isRepeat;
    private ReloadInstance all;
    private CompletableFuture<?> allLoaded;
    // something needs everything loaded now, stop waiting for the menu
    private volatile boolean runNow;
    // the player can't do anything until everything is loaded, so background work runs at full priority
    private volatile boolean playerWaits;
    private volatile boolean allPrepared;
    private boolean isSplit;
    private boolean running;
    private boolean waiting;
    private boolean loaded;
    private Throwable failure;
    private boolean recovering;
    // the reload after a failure succeeded
    private boolean recovered;
    private boolean closed;
    private boolean crashed;
    private double mouseX;
    private double mouseY;
    private long lastMove;
    private long lastStep;
    // 0 while the loading screen shows
    private long lastFrame;
    private long longestPause;

    private EarlyMenu(Consumer<Boolean> crashMarker, boolean isRepeat) {
        this.crashMarker = crashMarker;
        this.isRepeat = isRepeat;
        if (isRepeat) {
            menuReady.complete(null);
        }
    }

    @SuppressWarnings("unchecked")
    private static Consumer<Boolean> findCrashMarker() {
        return (Consumer<Boolean>) System.getProperties().get("swiftboot.earlyMenuRisk");
    }

    /** Returns null if resources should load normally. */
    public static EarlyMenu create(List<PreparableReloadListener> listeners) {
        if (current != null && current.isRepeat && !current.isSplit) {
            return current;
        }
        Consumer<Boolean> crashMarker = findCrashMarker();
        if (created || crashMarker == null) {
            return null;
        }
        created = true;
        return hasFonts(listeners) ? new EarlyMenu(crashMarker, false) : null;
    }

    // the game's own resources, not a world's data
    private static boolean hasFonts(List<PreparableReloadListener> listeners) {
        return listeners.stream().anyMatch(FontManager.class::isInstance);
    }

    /** True while a reload that was requested during the start has to wait, so the menu can stay open. */
    public static boolean holdReload() {
        return current != null && !current.isRepeat && !current.recovering && current.menuReady.isDone() && !current.menuReady.isCompletedExceptionally();
    }

    public static boolean canRepeat() {
        return repeatNext && current == null && Minecraft.getInstance().level == null && Minecraft.getInstance().getOverlay() == null;
    }

    public static void repeat(Supplier<CompletableFuture<Void>> reload) {
        repeatNext = false;
        // create and beforeLoadingScreen recognize the reload by this
        EarlyMenu menu = new EarlyMenu(findCrashMarker(), true);
        current = menu;
        try {
            reload.get().thenRun(() -> {
                if (current == null) {
                    // it was abandoned, otherwise finishLoading does this
                    runBlockedRequest();
                }
            });
        } finally {
            if (menu.all == null) {
                menu.abandon();
            }
        }
    }

    private void abandon() {
        runNow = true;
        current = null;
        stopWaitingForListeners();
        while (!steps.isEmpty()) {
            game().swiftboot$runTask(steps.remove());
        }
        crashMarker.accept(false);
    }

    /** For launches that go straight into a world or server, there is no menu to show. */
    public static void disable() {
        created = true;
    }

    public ReloadInstance start(Supplier<ReloadInstance> loading) {
        crashMarker.accept(true);
        starting = this;
        ReloadInstance reload = null;
        try {
            reload = loading.get();
        } finally {
            // Moonlight generates its textures first and starts the actual reload after that
            if (reload == null || reload instanceof SimpleReloadInstance) {
                stopWaitingForListeners();
            }
        }
        if (isRepeat) {
            // mods can wrap it, beforeLoadingScreen gets the final one
            return reload;
        }
        all = reload;
        if (!isSplit && starting != this) {
            crashMarker.accept(false);
            return all;
        }
        return wrapReload();
    }

    private void stopWaitingForListeners() {
        if (starting == this) {
            starting = null;
        }
    }

    public static boolean isStarting() {
        return starting != null;
    }

    /** Called once the listener order is final. Any earlier and Fabric API couldn't recognize and sort them. */
    public static List<PreparableReloadListener> splitIfStarting(List<PreparableReloadListener> listeners) {
        return starting == null || !hasFonts(listeners) ? listeners : starting.split(listeners);
    }

    // listeners up to the fonts no longer wait for everyone else to prepare
    private List<PreparableReloadListener> split(List<PreparableReloadListener> listeners) {
        isSplit = true;
        stopWaitingForListeners();
        List<PreparableReloadListener> split = new ArrayList<>();
        CompletableFuture<?> previous = MenuListener.gameCreated();
        boolean forMenu = !isRepeat;
        for (PreparableReloadListener listener : listeners) {
            if (forMenu || !isRepeat && (MenuResources.isNeeded(listener) || menuMods.isNeeded(listener))) {
                MenuListener early = new MenuListener(listener, previous);
                previous = early.finished();
                split.add(early);
                forMenu &= !(listener instanceof FontManager);
            } else {
                menuMods.addDeferred(listener);
                split.add(new DeferredListener(listener, () -> allPrepared = true, this::deferredExecutor, this::lowPriorityExecutor));
            }
        }
        previous.whenComplete((done, error) -> {
            if (menuReady.isDone()) {
                // something else already failed
                return;
            }
            if (error == null) {
                LOGGER.info("Menu ready after {} ms of resource loading", (System.nanoTime() - startTime) / 1_000_000);
                menuReady.complete(null);
            } else {
                menuReady.completeExceptionally(error);
            }
        });
        return split;
    }

    // the ReloadInstance the loading screen waits for
    private ReloadInstance wrapReload() {
        allLoaded = all.done();
        current = this;
        allLoaded.whenComplete((done, error) -> {
            if (error == null) {
                // only does something if a mod never passed on the listeners
                menuReady.complete(null);
            } else {
                // no menu yet, let the loading screen handle it
                menuReady.completeExceptionally(error);
            }
            Minecraft.getInstance().execute(this::onLoaded);
        });
        return new MenuReload(all, menuReady);
    }

    // Render thread work that would delay the menu is held back until it shows, then runs in steps between frames. Work
    // from the preparation runs right away, a worker could be waiting for it.
    private Executor deferredExecutor(Executor executor) {
        return step -> executor.execute(() -> {
            // after a failure everything runs right away, so nothing old is applied over the second attempt
            if (runNow || recovering || menuReady.isCompletedExceptionally() || !allPrepared && !menuReady.isDone()) {
                step.run();
            } else {
                steps.add(step);
            }
        });
    }

    // Background work for later listeners uses every core. At low priority it gives way to the menu, first while that loads
    // and then while the player uses it.
    private Executor lowPriorityExecutor(Executor executor) {
        return task -> executor.execute(() -> {
            if (runNow || playerWaits) {
                task.run();
            } else {
                runAtLowPriority(task);
            }
        });
    }

    public static void runAtLowPriority(Runnable task) {
        Thread worker = Thread.currentThread();
        int priority = worker.getPriority();
        if (priority <= LOW_PRIORITY) {
            task.run();
            return;
        }
        worker.setPriority(LOW_PRIORITY);
        try {
            task.run();
        } finally {
            worker.setPriority(priority);
        }
    }

    /** Runs queued steps between frames, unless the mouse is moving. */
    public static void beforeFrame(double mouseX, double mouseY) {
        if (current != null) {
            current.runNextSteps(mouseX, mouseY);
        }
    }

    /** Delays a callback that other mods treat as the end of loading. False if loading is already done. */
    public static boolean postpone(Runnable work) {
        if (current == null || current.loaded) {
            return false;
        }
        current.postponed.add(work);
        return true;
    }

    /** The menu's listeners finish while others still read the resource packs, in vanilla all of them are done by then. */
    public static boolean postponeClose(PackResources pack) {
        if (current == null || current.isRepeat || current.loaded || !Minecraft.getInstance().isSameThread()) {
            return false;
        }
        // mods can close a pack once per file they read
        if (current.keptOpen.add(pack)) {
            LOGGER.debug("Resource pack {} stays open until loading is done", pack.packId());
            postpone(pack::close);
        }
        return true;
    }

    /** Like {@link #postpone}, but if loading fails, the reload that follows does this instead. */
    public static boolean postponeFinish(Runnable work) {
        if (current == null) {
            return false;
        }
        if (current.loaded || current.menuReady.isCompletedExceptionally()) {
            current.recovered = current.recovering || current.menuReady.isCompletedExceptionally();
            return false;
        }
        current.finishReload = work;
        return true;
    }

    // what a player notices as a freeze
    private void measurePause() {
        long now = System.nanoTime();
        boolean visible = Minecraft.getInstance().getOverlay() == null;
        if (visible && lastFrame != 0) {
            longestPause = Math.max(longestPause, now - lastFrame);
        }
        lastFrame = visible ? now : 0;
    }

    private void runNextSteps(double x, double y) {
        long now = System.nanoTime();
        measurePause();
        if (x != mouseX || y != mouseY) {
            mouseX = x;
            mouseY = y;
            lastMove = now;
        }
        if (running || !canRunStep()) {
            return;
        }
        if (now - lastMove < MOUSE_IDLE && now - lastStep < MAX_STEP_DELAY) {
            return;
        }
        do {
            running = true;
            try {
                StepFrames.run(game(), this::runStep);
            } finally {
                running = false;
            }
            runTasksUntilStep();
        } while (!isDone() && canRunStep() && System.nanoTime() - now < STEPS_PER_FRAME);
        lastStep = System.nanoTime();
    }

    private boolean canRunStep() {
        return hasStep() && !isExiting() && Minecraft.getInstance().getOverlay() == null;
    }

    // finishing the load is the last step
    private boolean hasStep() {
        return loaded || !steps.isEmpty();
    }

    // the next step is often already waiting as a task
    private void runTasksUntilStep() {
        boolean ranTask = true;
        while (ranTask && !hasStep() && !isExiting()) {
            ranTask = Minecraft.getInstance().pollTask();
        }
    }

    private void runStep() {
        if (steps.isEmpty()) {
            finishLoading();
        } else {
            game().swiftboot$runTask(steps.remove());
        }
    }

    /** False if the screen can't open yet. */
    public static boolean beforeScreen(Screen screen) {
        if (current == null || !current.menuReady.isDone()) {
            return true;
        }
        if (isAllowed(screen)) {
            if (!current.recovering) {
                blockedRequest = null;
            }
            return true;
        }
        Runnable request = () -> Minecraft.getInstance().setScreen(screen);
        return screen == null ? finishFor("the game", request) : finishFor(screen.getClass().getName(), request, EarlyMenu::waitWithoutMenu);
    }

    /** Mods can replace the title screen with their own. False if it has to open later. */
    public static boolean beforeReplacedScreen(Screen screen) {
        return current == null || !current.menuReady.isDone() || isAllowed(screen)
            // after a failure the mod has to build its screen again
            || finishFor(screen.getClass().getName(), () -> Minecraft.getInstance().setScreen(new TitleScreen()), EarlyMenu::waitWithoutMenu);
    }

    // The first screens a pack shows are allowed too, they are menus or notices. If they do need something, it finishes
    // loading when they ask for it.
    private static boolean isAllowed(Screen screen) {
        if (screen == null) {
            // becomes the title screen
            return Minecraft.getInstance().level == null;
        }
        if (ALLOWED_SCREENS.contains(screen.getClass()) || OptionScreens.contains(screen)) {
            return true;
        }
        return (screen instanceof TitleScreen || !playerActed) && (current.isRepeat || !current.menuMods.isLoading(screen));
    }

    public static void playerActed() {
        if (current != null && current.menuReady.isDone() && Minecraft.getInstance().getOverlay() == null) {
            playerActed = true;
        }
    }

    /** The game's own callback for the end of the loading screen, which opens the menu. */
    public static Consumer<Optional<Throwable>> wrapGameCallback(Consumer<Optional<Throwable>> callback) {
        return current == null ? callback : current.callbacks.wrapGame(callback);
    }

    /** False if the loading screen shouldn't show, because the menu stays open. */
    public static boolean beforeLoadingScreen(Overlay overlay) {
        if (current == null || current.running || current.recovering || current.menuReady.isCompletedExceptionally()) {
            return true;
        }
        if (!current.isRepeat) {
            current.callbacks.wrapAll(overlay);
            return true;
        }
        if (current.all != null) {
            return true;
        }
        ReloadInstance reload = current.callbacks.take(overlay);
        if (reload == null) {
            // some mod's own loading screen, repeat gives up
            return true;
        }
        EarlyMenu menu = current;
        menu.all = reload;
        menu.allLoaded = reload.done();
        menu.allLoaded.whenComplete((done, error) -> Minecraft.getInstance().execute(menu::onLoaded));
        return false;
    }

    private void endLoadingScreen(Optional<Throwable> error) {
        if (error.isPresent()) {
            game().swiftboot$resourcesFailed(error.get());
        } else {
            finishReload.run();
        }
    }

    /**
     * Shows the loading screen until all resources are loaded. If it returns false, the request runs once the game is
     * ready. Only the latest request is kept.
     */
    public static boolean finishFor(String reason, Runnable request) {
        return finishFor(reason, request, EarlyMenu::waitWithLoadingScreen);
    }

    /** Like {@link #finishFor}. Without any worlds, the world list asks for this before it has its widgets, so no menu is drawn. */
    public static boolean finishForNewWorld(Runnable request) {
        return finishFor("a new world", request, EarlyMenu::waitWithoutMenu);
    }

    private static boolean finishFor(String reason, Runnable request, Consumer<EarlyMenu> wait) {
        if (current == null) {
            return true;
        }
        int number = requestNumber;
        blockedRequest = null;
        boolean ready = finishAll(reason, wait);
        if (number != requestNumber) {
            return false;
        }
        if (ready) {
            return true;
        }
        if (current != null && !current.isExiting()) {
            blockedRequest = request;
            requestNumber++;
        }
        return false;
    }

    /**
     * Some menus render items, and there are no models until loading is done. During a repeat ModernFix can't load the
     * old ones either, their resource packs are closed.
     */
    public static boolean isLoading() {
        return current != null;
    }

    public static boolean isMenuOpen() {
        EarlyMenu menu = current;
        return menu != null && menu.menuReady.isDone();
    }

    /** False for everything that belongs to loading itself, mods keep some of what they get there. */
    public static boolean isMenuRunning() {
        return current != null && current.menuReady.isDone() && Minecraft.getInstance().isSameThread() && (!current.running || StepFrames.isDrawing());
    }

    /** True while the loading screen is back because something needs all resources. */
    public static boolean isWaiting() {
        return current != null && current.waiting;
    }

    /** Keeps the crash marker for the next launch and stops loading, the game is about to exit. */
    public static void crashed() {
        if (current != null) {
            current.crashed = true;
        }
    }

    public static void closed() {
        if (current != null && !current.crashed) {
            current.closed = true;
            current.crashMarker.accept(false);
        }
    }

    /**
     * Shows the loading screen until another reload can start. False if it has to wait: loading failed and the game is
     * reloading without the broken resource packs, or this is called from a step of loading itself.
     */
    public static boolean finishForReload() {
        if (current != null && current.running) {
            return false;
        }
        return finishAll("a reload", EarlyMenu::waitWithLoadingScreen);
    }

    private static boolean finishAll(String reason, Consumer<EarlyMenu> wait) {
        boolean ready = finish(reason, wait);
        if (ready && Minecraft.getInstance().isSameThread() && canRepeat() && game().swiftboot$startWaitingReload()) {
            return finish(reason, wait);
        }
        return ready;
    }

    /** For things a mod's menu uses while drawing, when no other frame can start. */
    public static void finishWhileDrawing(String reason) {
        if (current != null && current.isRepeat) {
            return;
        }
        if (current != null && Minecraft.getInstance().isSameThread()) {
            StepFrames.abortFrame();
        }
        // the loading screen also draws the menu while it fades out
        if (current != null && current.menuReady.isDone() && !current.waiting) {
            finish(reason, menu -> {
                menu.runQueuedSteps(Long.MAX_VALUE);
                Minecraft.getInstance().managedBlock(() -> menu.isExiting() || menu.allLoaded.isDone());
            });
        }
    }

    private static boolean finish(String reason, Consumer<EarlyMenu> wait) {
        EarlyMenu menu = current;
        if (menu == null || !Minecraft.getInstance().isSameThread()) {
            return true;
        }
        if (menu.isExiting()) {
            return false;
        }
        if (menu.all == null) {
            // the repeat is just being requested
            return true;
        }
        if (menu.running) {
            return menu.loaded && menu.failure == null;
        }
        if (menu.isRecovering()) {
            return false;
        }
        long start = System.nanoTime();
        menu.running = true;
        menu.playerWaits = true;
        try {
            wait.accept(menu);
            if (menu.isExiting()) {
                return false;
            }
            menu.onLoaded();
            while (!menu.isDone() && !menu.isRecovering() && !menu.isExiting()) {
                menu.runStep();
            }
        } finally {
            menu.running = false;
        }
        GameLog.info("Finished loading resources in " + (System.nanoTime() - start) / 1_000_000 + " ms for " + reason);
        return !menu.isExiting() && (menu.failure == null || menu.recovered);
    }

    // mods queue tasks that open their own screen if the menu is still showing
    private void waitWithoutMenu() {
        Minecraft minecraft = Minecraft.getInstance();
        Screen menu = minecraft.screen;
        Screen blank = new BlankScreen();
        minecraft.screen = blank;
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        try {
            waitWithLoadingScreen();
        } finally {
            if (minecraft.screen == blank) {
                minecraft.screen = menu;
                int newWidth = minecraft.getWindow().getGuiScaledWidth();
                int newHeight = minecraft.getWindow().getGuiScaledHeight();
                if (menu != null && (newWidth != width || newHeight != height)) {
                    menu.resize(minecraft, newWidth, newHeight);
                }
            }
        }
    }

    // without new frames Windows would call the game unresponsive
    private void waitWithLoadingScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        Overlay previous = minecraft.getOverlay();
        // never done, the loop below decides
        minecraft.setOverlay(new LoadingOverlay(minecraft, new MenuReload(all, new CompletableFuture<>()), error -> { }, false));
        waiting = true;
        try {
            while (!allLoaded.isDone() && !isExiting()) {
                long nextFrame = System.nanoTime() + LOADING_SCREEN_FRAME;
                game().swiftboot$runFrame();
                if (isExiting()) {
                    break;
                }
                runQueuedSteps(nextFrame);
                minecraft.managedBlock(() -> isExiting() || allLoaded.isDone() || System.nanoTime() - nextFrame >= 0);
            }
        } finally {
            waiting = false;
            minecraft.setOverlay(previous);
        }
    }

    // once the queue is empty, new steps no longer have to wait in it
    private void runQueuedSteps(long end) {
        while (!isExiting() && !steps.isEmpty() && System.nanoTime() < end) {
            runStep();
        }
        runNow |= steps.isEmpty();
    }

    private boolean isDone() {
        return current != this;
    }

    // after a crash the game still draws one more frame
    private boolean isExiting() {
        return closed || crashed;
    }

    // loading screen is back for the second attempt
    private boolean isRecovering() {
        return recovering && !recovered && Minecraft.getInstance().getOverlay() != null;
    }

    private void onLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        stopWaitingForListeners();
        LOGGER.info(allLoaded.isCompletedExceptionally() ? "Resource loading failed" : "All resources loaded");
        allLoaded.whenComplete((done, error) -> failure = error);
        // if there is no menu yet, the loading screen starts the second attempt
        recovering = menuReady.isCompletedExceptionally();
        while (recovering && !isExiting() && !steps.isEmpty()) {
            runStep();
        }
    }

    private void finishLoading() {
        runNow = true;
        if (failure == null) {
            try {
                callbacks.finish(Optional.empty());
            } catch (Throwable error) {
                // vanilla treats this as a failed reload too
                failure = error;
            }
        }
        if (failure != null && !recovering) {
            recovering = true;
            // The rest waits until the game has recovered. Vanilla skips the second attempt if a reload is already
            // waiting, so that one comes after it.
            game().swiftboot$withoutWaitingReload(() -> callbacks.finish(Optional.of(failure)));
            return;
        }
        if (failure != null && !recovered) {
            current = null;
            StartProgress.failed();
            return;
        }
        postponed.forEach(Runnable::run);
        measurePause();
        GameLog.info("Longest pause of the menu while loading: " + longestPause / 1_000_000 + " ms");
        repeatNext = !isRepeat && game().swiftboot$isReloadWaiting();
        current = null;
        crashMarker.accept(false);
        LOGGER.info("Finished loading");
        if (isRepeat) {
            // Without a loading screen nothing sets up the open screen again. FancyMenu and others only notice when the game
            // does that itself, so this does the same as for a new window size.
            Minecraft.getInstance().resizeDisplay();
        }
        StartProgress.loaded();
        // the repeat runs it otherwise
        if (!isExiting() && !repeatNext) {
            runBlockedRequest();
        }
    }

    private static void runBlockedRequest() {
        Runnable request = blockedRequest;
        blockedRequest = null;
        if (request != null) {
            request.run();
        }
    }

    private static MenuGame game() {
        return (MenuGame) Minecraft.getInstance();
    }
}
