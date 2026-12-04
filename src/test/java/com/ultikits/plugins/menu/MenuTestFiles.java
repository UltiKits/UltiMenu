package com.ultikits.plugins.menu;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class MenuTestFiles {
    private MenuTestFiles() {
    }

    public static Path emptyMenus(PluginMain plugin) throws IOException {
        var directory = Files.createDirectories(Path.of(plugin.getResourceFolderPath(), "menus"));
        try (var files = Files.list(directory)) {
            for (var file : files.toList()) {
                Files.delete(file);
            }
        }
        return directory;
    }
}
