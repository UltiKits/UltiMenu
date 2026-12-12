package com.ultikits.plugins.menu.paper;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Single-player fixture for the refund-disconnect checklist row on disposable Paper servers. */
final class MenuPaperProbeRefund implements Listener {
    private final JavaPlugin plugin;
    private Player player;
    private Economy economy;
    private int clickTick;
    private int chargeTick = -1;

    MenuPaperProbeRefund(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void clicked(InventoryClickEvent event) {
        if (player != null || event.getRawSlot() != 4 || !(event.getWhoClicked() instanceof Player viewer)
                || !PlainTextComponentSerializer.plainText().serialize(event.getView().title()).equals("Refund probe")) {
            return;
        }
        economy = Bukkit.getServicesManager().load(Economy.class);
        if (economy == null || economy.getBalance(viewer) != 100) {
            plugin.getLogger().warning("Refund probe requires a starting balance of 100");
            return;
        }
        player = viewer;
        clickTick = Bukkit.getCurrentTick();
    }

    // The GUI can process the click on the next UI tick. Wait until the charge and enqueue have finished.
    @EventHandler
    public void tickEnded(ServerTickEndEvent event) {
        if (player == null) {
            return;
        }
        int tick = Bukkit.getCurrentTick();
        if (economy.getBalance(player) == 85) {
            chargeTick = tick;
            plugin.getLogger().info("Refund probe balance=85 chargeTick=" + tick);
            // An independent entity task distinguishes retirement from a later offline dispatch.
            player.getScheduler().run(plugin,
                    task -> plugin.getLogger().warning("Refund probe entity task ran"),
                    () -> plugin.getLogger().info("Refund probe retiredTick=" + Bukkit.getCurrentTick()));
            player.kick(Component.text("Refund probe"));
            if (player != null) {
                plugin.getLogger().warning("Refund probe missed same-tick removal");
                player = null;
            }
        } else if (tick > clickTick) {
            plugin.getLogger().warning("Refund probe missed the charge");
            player = null;
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        if (event.getPlayer() != player) {
            return;
        }
        var id = player.getUniqueId();
        player = null;
        int tick = Bukkit.getCurrentTick();
        plugin.getLogger().info("Refund probe quitTick=" + tick);
        if (tick == chargeTick) {
            var provider = economy;
            Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.getLogger().info(
                    "Refund probe final balance=" + provider.getBalance(Bukkit.getOfflinePlayer(id))), 20L);
        }
    }
}
