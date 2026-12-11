package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Countryside sites whose chunk generated but that couldn't be built (ground too steep or wet,
 * or next to a cave mouth), one id per line. Thread-safe.
 */
public final class SiteStore {
    private final File file;
    private final Logger log;
    private final Set<Long> failed = ConcurrentHashMap.newKeySet();
    private volatile boolean dirty;

    public SiteStore(File file, Logger log) {
        this.file = file;
        this.log = log;
        if (!file.exists()) return;
        try {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) failed.add(Long.parseLong(line));
            }
        } catch (IOException | RuntimeException e) {
            log.log(Level.WARNING, "Could not read " + file, e);
        }
    }

    public void markFailed(long siteId) {
        if (failed.add(siteId)) dirty = true;
    }

    public boolean failed(long siteId) {
        return failed.contains(siteId);
    }

    public synchronized void saveIfDirty() {
        if (!dirty) return;
        dirty = false;
        List<String> lines = new ArrayList<>(failed.size() + 1);
        lines.add("# Countryside sites that could not be built (ids)");
        for (long id : failed) lines.add(Long.toString(id));
        try {
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            dirty = true;
            log.log(Level.WARNING, "Could not save " + file, e);
        }
    }
}
