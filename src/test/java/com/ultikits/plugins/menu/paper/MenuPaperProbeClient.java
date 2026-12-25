package com.ultikits.plugins.menu.paper;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * A player for disposable Paper servers. It joins through the server's own in-memory channel, so login,
 * the command tree, clicks and disconnects take the paths a network client takes, without an account.
 * Server classes are not on the test class path, hence the reflection.
 */
final class MenuPaperProbeClient {
    static final String NAME = "MenuProbeClient";
    private static final String NET = "net.minecraft.network.";
    private static final String PROTOCOL = NET + "protocol.";

    private final Object server = call(Bukkit.getServer(), "getServer");
    private final Object connection;
    private volatile String state = "LOGIN";
    private volatile String screen = "";
    private volatile int container;
    private volatile int containerState;
    private volatile List<String> rootCommands = List.of();
    private final List<String> chat = new CopyOnWriteArrayList<>();

    MenuPaperProbeClient() throws ReflectiveOperationException, InterruptedException {
        var listener = call(server, "getConnection");
        connection = callStatic(NET + "Connection", "connectToLocalServer", call(listener, "startMemoryChannel"));
        await("The in-memory connection did not become active", () -> active(connection) ? connection : null);
        // This client is a server-side class, so Paper's limit on packets from players would end longer sessions.
        declared(connection, "allPacketCounts").set(connection, null);
        // Login events and plugins expect an IP address, which an in-memory channel does not have.
        var accepted = await("The server did not accept the in-memory connection", () -> accepted(listener));
        declared(accepted, "address").set(accepted, new InetSocketAddress(InetAddress.getLoopbackAddress(), 1));
        call(connection, "initiateServerboundPlayConnection", "localhost", 0,
                listener(PROTOCOL + "login.ClientLoginPacketListener"));
        send("login.ServerboundHelloPacket", NAME, UUID.nameUUIDFromBytes(NAME.getBytes()));
    }

    /** The network thread sets the address last. Until then packets are queued, and nothing flushes that queue here. */
    private static boolean active(Object connection) {
        return field(connection, "address") != null && (boolean) call(connection, "isConnected");
    }

    private static Object accepted(Object listener) {
        return Stream.of("pendingConnections", "connections")
                .flatMap(name -> Stream.of(((Collection<?>) field(listener, name)).toArray()))
                .filter(candidate -> (boolean) call(candidate, "isMemoryConnection") && active(candidate))
                .findFirst().orElse(null);
    }

    private static Object await(String failure, Supplier<Object> source) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            var value = source.get();
            if (value != null) {
                return value;
            }
            Thread.sleep(1);
        }
        throw new IllegalStateException(failure);
    }

    /** Runs a command the way a client does when its player presses Enter, and forgets the last screen. */
    void command(String command) {
        screen = "";
        send("game.ServerboundChatCommandPacket", command);
    }

    /** Right-clicks a slot of the open screen. */
    void click(int slot) {
        Object pickup = Stream.of(type("net.minecraft.world.inventory.ContainerInput").getEnumConstants())
                .filter(input -> input.toString().equals("PICKUP")).findFirst().orElseThrow();
        send("game.ServerboundContainerClickPacket", container, containerState, (short) slot, (byte) 1, pickup,
                create("it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap"), constant(NET + "HashedStack", "EMPTY"));
    }

    /** {@link Player#isConnected()} stays true until the removal; this is the state of the network channel. */
    static boolean channelOpen(Player player) {
        return (boolean) call(field(field(call(player, "getHandle"), "connection"), "connection"), "isConnected");
    }

    String status() {
        return "state=" + state + " screen=" + screen;
    }

    /** The chat received since the last call. */
    String chat() {
        var lines = List.copyOf(chat);
        chat.removeAll(lines);
        return String.join("\n", lines);
    }

    /** Whether the command tree last sent to this client offers {@code /label}. */
    boolean offers(String label) {
        return rootCommands.contains(label);
    }

    private Object listener(String type) {
        InvocationHandler handler = (proxy, method, arguments) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> type;
                };
            }
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, arguments);
            }
            receive(method.getName(), arguments == null || arguments.length == 0 ? null : arguments[0]);
            return method.getReturnType() == boolean.class ? true : null;
        };
        return Proxy.newProxyInstance(server.getClass().getClassLoader(), new Class<?>[]{type(type)}, handler);
    }

    private void receive(String handler, Object packet) {
        switch (handler) {
            case "handleLoginFinished" -> {
                state = "CONFIGURATION";
                call(connection, "setupInboundProtocol",
                        constant(PROTOCOL + "configuration.ConfigurationProtocols", "CLIENTBOUND"),
                        listener(PROTOCOL + "configuration.ClientConfigurationPacketListener"));
                call(connection, "send", constant(PROTOCOL + "login.ServerboundLoginAcknowledgedPacket", "INSTANCE"));
                call(connection, "setupOutboundProtocol",
                        constant(PROTOCOL + "configuration.ConfigurationProtocols", "SERVERBOUND"));
            }
            case "handleSelectKnownPacks" -> send("configuration.ServerboundSelectKnownPacks", call(packet, "knownPacks"));
            case "handleConfigurationFinished" -> {
                var protocols = PROTOCOL + "game.GameProtocols";
                var buffers = callStatic(NET + "RegistryFriendlyByteBuf", "decorator", call(server, "registryAccess"));
                call(connection, "setupInboundProtocol", call(constant(protocols, "CLIENTBOUND_TEMPLATE"), "bind", buffers),
                        listener(PROTOCOL + "game.ClientGamePacketListener"));
                call(connection, "send", constant(PROTOCOL + "configuration.ServerboundFinishConfigurationPacket", "INSTANCE"));
                call(connection, "setupOutboundProtocol", call(constant(protocols, "SERVERBOUND_TEMPLATE"), "bind", buffers,
                        Proxy.newProxyInstance(server.getClass().getClassLoader(), new Class<?>[]{type(protocols + "$Context")},
                                (proxy, method, arguments) -> false)));
                state = "PLAY";
            }
            case "handleKeepAlive" -> send("common.ServerboundKeepAlivePacket", call(packet, "getId"));
            case "handleCommands" -> rootCommands = roots(packet);
            case "handleOpenScreen" -> {
                container = (int) call(packet, "getContainerId");
                screen = (String) call(call(packet, "getTitle"), "getString");
            }
            case "handleContainerContent" -> containerState = (int) call(packet, "stateId");
            case "handleContainerClose" -> screen = "";
            case "handleSystemChat" -> chat.add((String) call(call(packet, "content"), "getString"));
            case "handleDisguisedChat" -> chat.add((String) call(call(packet, "message"), "getString"));
            case "handleDisconnect" -> state = "DISCONNECTED: " + call(call(packet, "reason"), "getString");
            default -> { }
        }
    }

    private static List<String> roots(Object packet) {
        var entries = (List<?>) field(packet, "entries");
        var labels = new ArrayList<String>();
        for (int child : (int[]) call(entries.get((int) field(packet, "rootIndex")), "children")) {
            labels.add((String) call(call(entries.get(child), "stub"), "id"));
        }
        return List.copyOf(labels);
    }

    private void send(String packet, Object... arguments) {
        call(connection, "send", create(PROTOCOL + packet, arguments));
    }

    private static Class<?> type(String name) {
        try {
            return Class.forName(name, true, Bukkit.getServer().getClass().getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static Object create(String type, Object... arguments) {
        try {
            for (var constructor : type(type).getConstructors()) {
                if (constructor.getParameterCount() == arguments.length) {
                    return constructor.newInstance(arguments);
                }
            }
            throw new NoSuchMethodException(type);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static Object constant(String type, String name) {
        try {
            return type(type).getField(name).get(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static Object field(Object target, String name) {
        try {
            return declared(target, name).get(target);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static Field declared(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new IllegalStateException(target.getClass() + " has no field " + name);
    }

    private static Object callStatic(String type, String name, Object... arguments) {
        return invoke(type(type), null, name, arguments);
    }

    private static Object call(Object target, String name, Object... arguments) {
        return invoke(target.getClass(), target, name, arguments);
    }

    private static Object invoke(Class<?> type, Object target, String name, Object... arguments) {
        try {
            for (Method method : type.getMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == arguments.length) {
                    method.setAccessible(true);
                    return method.invoke(target, arguments);
                }
            }
            throw new NoSuchMethodException(type.getName() + "#" + name);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException(name, failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
