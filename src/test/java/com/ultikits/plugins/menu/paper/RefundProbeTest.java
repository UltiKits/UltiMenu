package com.ultikits.plugins.menu.paper;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.SimpleServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RefundProbeTest {
    @Test
    void kickFollowsDebitBeforeConnectionProcessingAndQuitCanArriveLater() {
        var plugin = mock(JavaPlugin.class);
        var logger = mock(Logger.class);
        when(plugin.getLogger()).thenReturn(logger);
        var player = mock(Player.class);
        var entity = mock(EntityScheduler.class);
        when(player.getScheduler()).thenReturn(entity);
        Predicate<Player> channelOpen = mock();
        when(channelOpen.test(player)).thenReturn(true, false);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        var view = mock(InventoryView.class);
        when(view.title()).thenReturn(Component.text("Refund probe"));
        var click = mock(InventoryClickEvent.class);
        when(click.getView()).thenReturn(view);
        when(click.getRawSlot()).thenReturn(4);
        when(click.getWhoClicked()).thenReturn(player);
        var economy = mock(Economy.class);
        when(economy.getBalance(player)).thenReturn(100.0);
        var debit = new EconomyResponse(15, 85, EconomyResponse.ResponseType.SUCCESS, null);
        when(economy.withdrawPlayer(player, 15)).thenReturn(debit);
        var services = new SimpleServicesManager();
        var scheduler = mock(BukkitScheduler.class);
        var server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getServicesManager).thenReturn(services);
            bukkit.when(Bukkit::getServer).thenReturn(server);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(Bukkit::getCurrentTick).thenReturn(42);
            services.register(Economy.class, economy, plugin, ServicePriority.Normal);
            var probe = new MenuPaperProbeRefund(plugin, channelOpen);
            probe.clicked(click);
            assertThat(services.load(Economy.class).withdrawPlayer(player, 15)).isSameAs(debit);
            var order = inOrder(economy, player, channelOpen);
            order.verify(economy).withdrawPlayer(player, 15);
            order.verify(player).kick(Component.text("Refund probe"));
            order.verify(channelOpen, times(2)).test(player);

            // Paper processes the disconnect after the kick returns, before tick end.
            var quit = mock(PlayerQuitEvent.class);
            when(quit.getPlayer()).thenReturn(player);
            probe.quit(quit);
            verify(logger).info("Refund probe quitTick=42");
            verify(scheduler).runTaskLater(eq(plugin), any(Runnable.class), eq(20L));
            assertThat(services.load(Economy.class)).isSameAs(economy);
        }
    }
}
