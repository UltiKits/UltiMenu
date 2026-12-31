package com.ultikits.plugins.menu.gui;

import com.ultikits.plugins.menu.MenuAccess;
import com.ultikits.plugins.menu.model.MenuDefinition;
import com.ultikits.plugins.menu.services.MenuService;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/** A single dialog session owns its entire return path. */
final class ModernMenu {
    record Page(MenuDefinition menu, int index, Page parent, Text feedback, boolean error, int offset) {
        Page(MenuDefinition menu, int index, Page parent, Text feedback, boolean error) {
            this(menu, index, parent, feedback, error, 0);
        }
        Page at(int number) { return new Page(menu, number, parent, null, false); }

        Page enter(MenuDefinition next) {
            for (Page page = this; page != null; page = page.parent) {
                if (page.menu == next) return page.at(page.index);
            }
            return new Page(next, 0, at(index), null, false);
        }
    }

    record Action(String id, int index, String name) {
        static Action page(int number) { return new Action(null, number, ""); }
    }

    private final UiService ui;
    private final Messages messages;
    private final Player player;
    private final MenuService menus;
    private final MenuActions actions;
    private UiSession<Ack> session;
    private Page active;

    ModernMenu(UiService ui, Messages messages, Player player, MenuService menus, MenuActions actions) {
        this.ui = ui;
        this.messages = messages;
        this.player = player;
        this.menus = menus;
        this.actions = actions;
    }

    void show(MenuDefinition menu) {
        session = UiPage.of(new Page(menu, 0, null, null, false)).<Action>view(page -> {
            active = page;
            return new MenuView(messages, player, menus, page).layout();
        }).onAsync(this::select)
                .labels(UiPage.Labels.DEFAULT.withCancel(Text.of(messages.key("menu.panel.leave"))))
                .show(ui, player);
    }

    private boolean allowed(MenuDefinition menu) {
        if (menus.getMenu(menu.getFileName()) != menu) {
            messages.send(player, messages.key("menu.error.reloaded"));
            return false;
        }
        return MenuAccess.allowOpen(messages, player, menu);
    }

    private CompletionStage<Optional<Page>> select(Page page, Action action) {
        if (active != page || !session.isOpen() || !player.isOnline() || player.isDead() || !allowed(page.menu)) {
            return CompletableFuture.completedFuture(UiPage.end());
        }
        active = null; // consume this view before any provider or command callback can re-enter
        if (action.id == null) {
            if (action.index < -1)
                return CompletableFuture.completedFuture(UiPage.next(new Page(page.menu, page.index, page.parent,
                        page.feedback, page.error, -action.index - 2)));
            Page next = action.index < 0 ? page.parent : page.at(action.index);
            return CompletableFuture.completedFuture(next != null && allowed(next.menu) ? UiPage.next(next) : UiPage.end());
        }
        var button = page.menu.getButtons().get(action.id);
        long now = System.nanoTime();
        return actions.child(page.menu).click(button, session, now, now).thenApply(result -> {
            if (!session.isOpen() || result.status() == MenuActions.Status.CLOSED) return UiPage.end();
            if (result.status() == MenuActions.Status.IGNORED) return UiPage.next(page);
            boolean commands = result.status() != MenuActions.Status.NO_COMMANDS;
            boolean sent = !commands || result.status() == MenuActions.Status.SENT;
            boolean paid = button.getPrice() > 0;
            if (result.target() == null && button.isCloseOnClick() && result.status() != MenuActions.Status.REFUSED)
                return UiPage.end();
            Page next = result.target() == null ? page : page.enter(result.target());
            Text feedback = switch (result.status()) {
                case REFUSED -> {
                    if (!paid || result.reason().equals(Text.of(messages.key("menu.error.button_unavailable")))) yield result.reason();
                    yield Text.literal(messages.render(result.reason(), player).append(Component.space())
                            .append(messages.render(messages.key("menu.panel.uncharged"), player)));
                }
                case REFUNDED -> Text.of(messages.key("menu.economy.command_failed"));
                case UNCERTAIN -> Text.of(messages.key("menu.economy.refund_failed"));
                case UNSUCCESSFUL -> Text.of(paid ? messages.key("menu.panel.failed_paid") : messages.key("menu.panel.failed"));
                default -> {
                    if (!commands && !paid) yield null;
                    if (!paid) yield Text.of(messages.key("menu.panel.sent"), Arg.string("name", action.name));
                    Arg price = Arg.string("price", MenuView.price(button));
                    yield commands ? Text.of(messages.key("menu.panel.paid"), price, Arg.string("name", action.name))
                            : Text.of(messages.key("menu.economy.charged"), price);
                }
            };
            return UiPage.next(new Page(next.menu, next.index, next.parent, feedback, !sent));
        });
    }
}
