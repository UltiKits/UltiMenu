package com.ultikits.plugins.menu;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

public final class MenuTestLog extends Handler implements AutoCloseable {
    private static final String PREFIX = "[UltiTools-Menu] ";
    private final JavaPlugin framework = (JavaPlugin) Bukkit.getPluginManager().getPlugin("UltiTools");
    private final List<LogRecord> records = new ArrayList<>();

    public MenuTestLog() {
        framework.getLogger().addHandler(this);
    }

    public static void language(String forced, String fallback) {
        var framework = (JavaPlugin) Bukkit.getPluginManager().getPlugin("UltiTools");
        framework.getConfig().set("language", forced);
        framework.getConfig().set("fallback-language", fallback);
    }

    @Override
    public void publish(LogRecord record) {
        if (record.getMessage().startsWith(PREFIX)) {
            records.add(record);
        }
    }

    public List<String> messages(Level level) {
        return records.stream().filter(record -> record.getLevel().equals(level))
                .map(record -> record.getMessage().substring(PREFIX.length())).toList();
    }

    public List<Throwable> thrown(Level level) {
        return records.stream().filter(record -> record.getLevel().equals(level) && record.getThrown() != null)
                .map(LogRecord::getThrown).toList();
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
        framework.getLogger().removeHandler(this);
    }
}
