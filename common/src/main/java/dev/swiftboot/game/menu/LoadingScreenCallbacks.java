package dev.swiftboot.game.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods wrap the callback of the loading screen to learn when everything is loaded. When the menu opens early only the
 * game's own part runs, the wrapped callback follows at the real end.
 */
final class LoadingScreenCallbacks {
    private static final Logger LOGGER = LoggerFactory.getLogger("swiftboot");

    // the part of the game that is left for the real end
    private final Consumer<Optional<Throwable>> end;
    private Consumer<Optional<Throwable>> game;
    private Consumer<Optional<Throwable>> gameCallback;
    private Consumer<Optional<Throwable>> wrapped;
    private boolean finished;

    LoadingScreenCallbacks(Consumer<Optional<Throwable>> end) {
        this.end = end;
    }

    Consumer<Optional<Throwable>> wrapGame(Consumer<Optional<Throwable>> callback) {
        game = callback;
        gameCallback = error -> (wrapped == null ? game : end).accept(error);
        return gameCallback;
    }

    /** Loaders and mods have their own loading screens, some keep the callback in their own field. */
    void wrapAll(Overlay overlay) {
        if (game == null || wrapped != null || finished) {
            return;
        }
        for (Class<?> type = overlay.getClass(); type != Overlay.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == Consumer.class && !Modifier.isStatic(field.getModifiers())) {
                    wrap(overlay, field);
                }
            }
        }
    }

    /** Takes the callback and the reload out of a loading screen that won't show. Null if it has no such fields. */
    @SuppressWarnings("unchecked")
    ReloadInstance take(Overlay overlay) {
        Consumer<Optional<Throwable>> callback = null;
        ReloadInstance reload = null;
        for (Class<?> type = overlay.getClass(); type != Overlay.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    if (callback == null && field.getType() == Consumer.class && isCompletion(field)) {
                        field.setAccessible(true);
                        callback = (Consumer<Optional<Throwable>>) field.get(overlay);
                    } else if (reload == null && field.getType() == ReloadInstance.class) {
                        field.setAccessible(true);
                        reload = (ReloadInstance) field.get(overlay);
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LOGGER.warn("Can't read {}", overlay.getClass().getName(), e);
                }
            }
        }
        if (callback == null || reload == null) {
            return null;
        }
        wrapped = callback;
        return reload;
    }

    @SuppressWarnings("unchecked")
    private void wrap(Overlay overlay, Field field) {
        try {
            field.setAccessible(true);
            if (field.get(overlay) instanceof Consumer<?> callback && (callback == gameCallback || isCompletion(field))) {
                field.set(overlay, (Consumer<Optional<Throwable>>) error -> loadingScreenDone((Consumer<Optional<Throwable>>) callback, error));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Can't split the callback of {}", overlay.getClass().getName(), e);
        }
    }

    private static boolean isCompletion(Field field) {
        return field.getGenericType() instanceof ParameterizedType consumer
            && consumer.getActualTypeArguments()[0] instanceof ParameterizedType argument
            && argument.getRawType() == Optional.class && argument.getActualTypeArguments()[0] == Throwable.class;
    }

    private void loadingScreenDone(Consumer<Optional<Throwable>> callback, Optional<Throwable> error) {
        if (finished || wrapped != null || error.isPresent()) {
            callback.accept(error);
        } else {
            wrapped = callback;
            game.accept(error);
        }
    }

    void finish(Optional<Throwable> error) {
        finished = true;
        (wrapped == null ? end : wrapped).accept(error);
    }
}
