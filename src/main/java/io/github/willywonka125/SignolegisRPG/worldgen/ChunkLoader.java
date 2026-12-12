package io.github.willywonka125.SignolegisRPG.worldgen;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Loads (generating if needed) a chunk without blocking the main thread, then runs a callback on
 * the main thread.
 *
 * <p>On Paper this uses {@code World.getChunkAtAsync}, found by reflection so the jar still builds
 * against Spigot. On Spigot it adds a plugin chunk ticket, which makes the server load the chunk on
 * its worker threads, and checks once a tick until it's in. Either way the callback gets
 * {@code true} once the chunk is loaded, or {@code false} if it took longer than
 * {@link #TIMEOUT_TICKS}. The callback runs exactly once. Call from the main thread.
 */
public final class ChunkLoader {

    /** 30 seconds. */
    public static final int TIMEOUT_TICKS = 600;

    private static final Method GET_CHUNK_AT_ASYNC = findPaperMethod();

    private ChunkLoader() {}

    private static Method findPaperMethod() {
        try {
            return World.class.getMethod("getChunkAtAsync", int.class, int.class);
        } catch (NoSuchMethodException | SecurityException e) {
            return null; // Spigot
        }
    }

    /** "Paper (getChunkAtAsync)" or "Spigot (chunk tickets)", for the startup log. */
    public static String mode() {
        return GET_CHUNK_AT_ASYNC != null ? "Paper (getChunkAtAsync)" : "Spigot (chunk tickets)";
    }

    public static void load(Plugin owner, World w, int cx, int cz, Consumer<Boolean> done) {
        if (w.isChunkLoaded(cx, cz)) {
            done.accept(true);
            return;
        }
        if (GET_CHUNK_AT_ASYNC != null && loadPaper(owner, w, cx, cz, done)) return;
        loadWithTicket(owner, w, cx, cz, done);
    }

    /** Returns false if the Paper call itself failed, so the caller falls back to tickets. */
    private static boolean loadPaper(Plugin owner, World w, int cx, int cz, Consumer<Boolean> done) {
        CompletableFuture<?> future;
        try {
            future = (CompletableFuture<?>) GET_CHUNK_AT_ASYNC.invoke(w, cx, cz);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return false;
        }
        boolean[] fired = {false};
        Consumer<Boolean> once = ok -> {
            if (fired[0]) return;
            fired[0] = true;
            done.accept(ok);
        };
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(owner, () -> once.accept(false), TIMEOUT_TICKS);
        future.whenComplete((chunk, error) -> onMain(owner, () -> {
            timeout.cancel();
            once.accept(error == null && chunk != null && w.isChunkLoaded(cx, cz));
        }));
        return true;
    }

    private static void loadWithTicket(Plugin owner, World w, int cx, int cz, Consumer<Boolean> done) {
        // Leave a ticket alone if something else of ours (a background survey) already holds it.
        boolean hadTicket = w.getPluginChunkTickets(cx, cz).contains(owner);
        if (!hadTicket) w.addPluginChunkTicket(cx, cz, owner);
        int[] waited = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(owner, () -> {
            boolean loaded = w.isChunkLoaded(cx, cz);
            if (!loaded && ++waited[0] < TIMEOUT_TICKS) return;
            task[0].cancel();
            try {
                done.accept(loaded);
            } finally {
                if (!hadTicket) w.removePluginChunkTicket(cx, cz, owner);
            }
        }, 1L, 1L);
    }

    private static void onMain(Plugin owner, Runnable r) {
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(owner, r);
    }
}
