package com.ultikits.plugins.menu.paper;

import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.abstracts.gui.declarative.core.BuildContext;
import com.ultikits.ultitools.abstracts.gui.declarative.engine.DeclarativeGui;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.Container;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemDisplay;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.item.ItemRenderer;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.UiService;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public final class MenuPaperProbe extends JavaPlugin {
    private final MenuPaperProbeSession session = new MenuPaperProbeSession(this);

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(new MenuPaperProbeRefund(this, MenuPaperProbeClient::channelOpen), this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register(Commands.literal("menuprobebrig").executes(call -> 1).build(), List.of("menuprobealias"));
            event.registrar().register(Commands.literal("MenuProbeUpper").executes(call -> 1).build());
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] arguments) {
        try {
            sender.sendMessage(arguments.length == 0 ? probe() : session.run(arguments));
            return true;
        } catch (ReflectiveOperationException | InterruptedException | RuntimeException | LinkageError | AssertionError failure) {
            getLogger().log(Level.SEVERE, "Menu dependency and item probe failed", failure);
            sender.sendMessage("Menu dependency and item probe failed: " + failure);
            return true;
        }
    }

    private String probe() throws ReflectiveOperationException {
        var framework = (UltiTools) getServer().getPluginManager().getPlugin("UltiTools");
        var module = framework.getPluginManager().getPluginList().stream()
                .filter(candidate -> "UltiTools-Menu".equals(candidate.getPluginName())).findFirst().orElseThrow();
        var loader = module.getClass().getClassLoader();
        var guiType = loader.loadClass("com.ultikits.plugins.menu.gui.CustomMenuGui");
        var actionsType = loader.loadClass("com.ultikits.plugins.menu.gui.MenuActions");
        var menuType = loader.loadClass("com.ultikits.plugins.menu.model.MenuDefinition");
        var serviceType = loader.loadClass("com.ultikits.plugins.menu.services.MenuService");
        var beans = module.getBeanRegistry();
        var received = new ArrayList<String>();
        var id = UUID.randomUUID();
        Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getName" -> "MenuProbe";
                    case "getUniqueId" -> id;
                    case "locale" -> Locale.US;
                    case "isOnline" -> true;
                    case "sendMessage" -> {
                        received.add(PlainTextComponentSerializer.plainText().serialize((Component) arguments[0]));
                        yield null;
                    }
                    default -> {
                        if (!method.isDefault()) {
                            throw new UnsupportedOperationException(method.getName());
                        }
                        yield InvocationHandler.invokeDefault(proxy, method, arguments);
                    }
                });

        var expansion = new PlaceholderExpansion() {
            @Override
            public String getIdentifier() { return "ultimenuprobe"; }

            @Override
            public String getAuthor() { return "UltiMenu tests"; }

            @Override
            public String getVersion() { return "1.0.0"; }

            @Override
            public String onRequest(OfflinePlayer viewer, String parameter) {
                return "value".equals(parameter) ? "PAPI:" + viewer.getName() : null;
            }
        };
        if (!expansion.register()) {
            throw new IllegalStateException("Could not register the test PlaceholderAPI expansion");
        }
        var balance = new AtomicInteger(100);
        var withdrawals = new AtomicInteger();
        Economy economy = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(),
                new Class<?>[]{Economy.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getName" -> "Menu Paper probe economy";
                    case "has" -> balance.get() >= (double) arguments[1];
                    case "withdrawPlayer" -> {
                        withdrawals.incrementAndGet();
                        double amount = (double) arguments[1];
                        yield new EconomyResponse(amount, balance.addAndGet(-(int) amount),
                                EconomyResponse.ResponseType.SUCCESS, null);
                    }
                    case "format" -> arguments[0] + " test coins";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var services = getServer().getServicesManager();
        try {
            services.register(Economy.class, economy, this, ServicePriority.Normal);
            var placeholder = actionsType.getDeclaredMethod("parsePlaceholders", Player.class, String.class);
            placeholder.setAccessible(true);
            Object rendered = placeholder.invoke(null, player, "{player} %ultimenuprobe_value%");

            var constructor = guiType.getDeclaredConstructor(UiService.class, Scheduler.class, Messages.class,
                    PluginLogger.class, Player.class, menuType, serviceType, int.class);
            constructor.setAccessible(true);
            var service = beans.getBean(serviceType);
            var menu = serviceType.getMethod("getMenu", String.class).invoke(service, "fixture");
            var gui = (DeclarativeGui) constructor.newInstance(beans.getBean(UiService.class), beans.getBean(Scheduler.class),
                    beans.getBean(Messages.class), new PluginLogger(getName(), getLogger()), player, menu, service, 200);
            verifyIcons(gui, player, beans.getBean(ItemRenderer.class));
            var actions = guiType.getDeclaredField("actions");
            actions.setAccessible(true);
            var charge = actionsType.getDeclaredMethod("charge", Player.class, double.class);
            charge.setAccessible(true);
            boolean charged = charge.invoke(actions.get(gui), player, 15.0) == null;
            return rendered + " | charged=" + charged + " | withdrawals=" + withdrawals.get()
                    + " | balance=" + balance.get() + " | " + String.join("; ", received) + " | icons=verified";
        } finally {
            services.unregisterAll(this);
            expansion.unregister();
        }
    }

    private static void verifyIcons(DeclarativeGui gui, Player player, ItemRenderer items) {
        var tree = (Container) gui.build(BuildContext.root(player, "probe", 1));
        var rendered = tree.getChildren().stream().map(ItemDisplay.class::cast)
                .collect(java.util.stream.Collectors.toMap(ItemDisplay::getSlot, icon -> items.render(icon.getIcon(), Locale.US)));
        var meta = rendered.get(4).getItemMeta();
        var name = meta.customName();
        var lore = meta.lore();
        var plain = PlainTextComponentSerializer.plainText();
        require(plain.serialize(name).equals("Trade PAPI:MenuProbe") && name.color() == NamedTextColor.GREEN
                && name.decoration(TextDecoration.ITALIC) == TextDecoration.State.FALSE, "custom name");
        require(lore.stream().map(plain::serialize).toList().equals(List.of("Plain", "Italic", "No color", "Before after", "hex")), "lore content");
        require(lore.subList(0, 3).stream().map(line -> line.decoration(TextDecoration.ITALIC)).toList()
                .equals(List.of(TextDecoration.State.FALSE, TextDecoration.State.TRUE, TextDecoration.State.TRUE)), "lore italics");
        require(lore.get(3).decoration(TextDecoration.ITALIC) == TextDecoration.State.TRUE
                && lore.get(3).children().getLast().decoration(TextDecoration.ITALIC) == TextDecoration.State.FALSE, "mixed lore styles");
        require(lore.get(4).color().value() == 0x123456, "legacy hex color");
        require(meta.getCustomModelDataComponent().getFloats().equals(List.of(17.0f)), "custom model data");
        require(!rendered.get(5).hasItemMeta(), "unmodified vanilla icon");
    }

    private static void require(boolean condition, String check) {
        if (!condition) {
            throw new AssertionError("Unexpected rendered " + check);
        }
    }
}
