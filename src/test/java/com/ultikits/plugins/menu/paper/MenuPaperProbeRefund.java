package com.ultikits.plugins.menu.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/** Single-player fixture for the refund-disconnect checklist row on disposable Paper servers. */
final class MenuPaperProbeRefund implements Listener {
    private final JavaPlugin plugin;
    private Player player;
    private Economy economy;
    private Economy observer;
    private int chargeTick = -1;

    MenuPaperProbeRefund(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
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
        chargeTick = -1;
        // Paper processes a kick during connection handling, before the tick-end event.
        // Observe the actual withdrawal so the kick is requested while that phase is still ahead.
        var provider = economy;
        observer = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(), new Class<?>[]{Economy.class},
                (proxy, method, args) -> {
                    Object result;
                    try {
                        result = method.invoke(provider, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                    if (method.getName().equals("withdrawPlayer") && args[0] == viewer && chargeTick == -1
                            && (double) args[1] == 15 && ((EconomyResponse) result).transactionSuccess()) {
                        charged(viewer, provider.getBalance(viewer));
                    }
                    return result;
                });
        var current = observer;
        Bukkit.getServicesManager().register(Economy.class, current, plugin, ServicePriority.Highest);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (observer == current) {
                plugin.getLogger().warning("Refund probe timed out waiting for the charge or quit");
                clear();
            }
        }, 5L);
    }

    private void charged(Player viewer, double balance) {
        chargeTick = Bukkit.getCurrentTick();
        plugin.getLogger().info("Refund probe balance=" + balance + " chargeTick=" + chargeTick);
        viewer.getScheduler().run(plugin,
                task -> plugin.getLogger().warning("Refund probe entity task ran"),
                () -> plugin.getLogger().info("Refund probe retiredTick=" + Bukkit.getCurrentTick()));
        viewer.kick(Component.text("Refund probe"));
    }

    private void clear() {
        Bukkit.getServicesManager().unregister(Economy.class, observer);
        observer = null;
        player = null;
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        if (event.getPlayer() != player) {
            return;
        }
        var id = player.getUniqueId();
        clear();
        int tick = Bukkit.getCurrentTick();
        plugin.getLogger().info("Refund probe quitTick=" + tick);
        if (tick == chargeTick) {
            var provider = economy;
            Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.getLogger().info(
                    "Refund probe final balance=" + provider.getBalance(Bukkit.getOfflinePlayer(id))), 20L);
        }
    }
}
