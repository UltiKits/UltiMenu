package com.ultikits.plugins.menu.paper;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Console steps for tests that need a joined player and an economy on a disposable Paper server. */
final class MenuPaperProbeSession {
    private final JavaPlugin plugin;
    private MenuPaperProbeClient client;
    private double balance;
    private boolean depositsAccepted;
    private boolean unloadAfterCharge;

    MenuPaperProbeSession(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    String run(String[] arguments) throws ReflectiveOperationException, InterruptedException {
        return switch (arguments[0]) {
            case "economy" -> economy(!arguments[1].equals("refuse"));
            case "balance" -> "balance=" + balance;
            case "join" -> {
                Bukkit.setWhitelist(false);
                client = new MenuPaperProbeClient();
                yield "joining";
            }
            case "permit" -> {
                player().addAttachment(plugin, "ultikits.menu.use", true);
                player().updateCommands();
                yield "permitted";
            }
            case "status" -> client.status() + " online=" + (Bukkit.getPlayerExact(MenuPaperProbeClient.NAME) != null);
            case "chat" -> "chat=" + client.chat();
            case "offers" -> "offers=" + client.offers(arguments[1]);
            case "command" -> {
                client.command(String.join(" ", Arrays.copyOfRange(arguments, 1, arguments.length)));
                yield "sent";
            }
            case "perform" -> "performed=" + player().performCommand(
                    String.join(" ", Arrays.copyOfRange(arguments, 1, arguments.length)));
            case "click" -> {
                client.click(arguments.length > 1 ? Integer.parseInt(arguments[1]) : 4);
                yield "sent";
            }
            case "unload-after-charge" -> {
                unloadAfterCharge = true;
                yield "armed";
            }
            default -> throw new IllegalArgumentException(arguments[0]);
        };
    }

    private static Player player() {
        return Bukkit.getPlayerExact(MenuPaperProbeClient.NAME);
    }

    private String economy(boolean acceptDeposits) {
        Bukkit.getServicesManager().unregisterAll(plugin);
        balance = 100;
        depositsAccepted = acceptDeposits;
        var economy = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(), new Class<?>[]{Economy.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getName" -> "Menu Paper probe account";
                    case "isEnabled" -> true;
                    case "getBalance" -> balanceOf((OfflinePlayer) arguments[0]);
                    case "has" -> balanceOf((OfflinePlayer) arguments[0]) >= (double) arguments[1];
                    case "withdrawPlayer" -> change((OfflinePlayer) arguments[0], -(double) arguments[1], true);
                    case "depositPlayer" -> change((OfflinePlayer) arguments[0], (double) arguments[1], depositsAccepted);
                    case "format" -> arguments[0] + " test coins";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        Bukkit.getServicesManager().register(Economy.class, economy, plugin, ServicePriority.Normal);
        return "balance=" + balance;
    }

    private double balanceOf(OfflinePlayer account) {
        if (!MenuPaperProbeClient.NAME.equals(account.getName())) {
            throw new IllegalArgumentException("Unexpected account " + account.getName());
        }
        return balance;
    }

    private EconomyResponse change(OfflinePlayer account, double amount, boolean accepted) {
        balanceOf(account);
        balance += accepted ? amount : 0;
        plugin.getLogger().info("Account change=" + amount + " accepted=" + accepted + " tick=" + Bukkit.getCurrentTick());
        if (amount < 0 && unloadAfterCharge) {
            // Server stop disables plugins while players are still online. Bukkit's scheduler runs before the
            // player tasks of the next tick, so the module is gone before the button commands are due.
            Bukkit.getScheduler().runTask(plugin, () -> {
                Bukkit.getPluginManager().disablePlugin(Bukkit.getPluginManager().getPlugin("UltiTools"));
                plugin.getLogger().info("Unloaded with the player online=" + (player() != null));
            });
        }
        return new EconomyResponse(Math.abs(amount), balance, accepted ? EconomyResponse.ResponseType.SUCCESS
                : EconomyResponse.ResponseType.FAILURE, accepted ? null : "refused by the probe");
    }
}
