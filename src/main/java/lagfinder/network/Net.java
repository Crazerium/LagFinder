package lagfinder.network;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import io.netty.handler.codec.DecoderException;

import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import lagfinder.LagFinder;
import lagfinder.core.LocationKind;
import lagfinder.core.ReportEntry;
import lagfinder.core.ReportFiles;
import lagfinder.core.ScanFocus;
import lagfinder.core.ScanSide;
import lagfinder.server.ServerReports;
import lagfinder.server.ServerScanner;

/**
 * The mod's messages. The client asks the server to start, cancel or report on a tick scan and to teleport it; the
 * server answers with its state and, at the end of a scan, the report in parts. The channel is optional: a client
 * joins a server without the mod (and the other way round), it only can't scan it.
 */
public final class Net {

    /** The version of the messages. */
    public static final int PROTOCOL = 1;
    /** Bytes of a report per message: well under the limits of a packet. */
    public static final int PART_SIZE = 30000;
    private static final int MAX_CLASS_NAME = 256;
    private static final int MAX_MESSAGE = 256;

    private static final String NETWORK_VERSION = Integer.toString(PROTOCOL);
    private static final Predicate<String> ACCEPTED = NetworkRegistry.acceptMissingOr(NETWORK_VERSION);
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        ResourceLocation.fromNamespaceAndPath(LagFinder.MODID, "main"), () -> NETWORK_VERSION, ACCEPTED, ACCEPTED);

    /** What the client does with the server's messages; set on the client only. */
    public static Consumer<Status> onStatus = status -> {};
    public static Consumer<ReportPart> onReportPart = part -> {};
    public static Consumer<ArchiveCatalog> onArchiveCatalog = catalog -> {};
    public static Consumer<ReportPart> onArchivePart = part -> {};

    private Net() {}

    public sealed interface Request permits StartScan, CancelScan, Query, Teleport, ArchiveRequest {}

    private record Codec<T>(BiConsumer<FriendlyByteBuf, T> encode, Function<FriendlyByteBuf, T> decode) {}

    public static void register() {
        NetworkDirection toServer = NetworkDirection.PLAY_TO_SERVER;
        NetworkDirection toClient = NetworkDirection.PLAY_TO_CLIENT;
        register(0, StartScan.class, toServer, StartScan.CODEC, 7, StartScan::handle);
        register(1, CancelScan.class, toServer, CancelScan.CODEC, 0, CancelScan::handle);
        register(2, Query.class, toServer, Query.CODEC, 5, Query::handle);
        register(3, Teleport.class, toServer, Teleport.CODEC, 21 + 3 * MAX_CLASS_NAME, Teleport::handle);
        register(4, Status.class, toClient, Status.CODEC, 40 + 3 * MAX_MESSAGE, (status, context) -> {
            if (status.protocol == PROTOCOL && status.state >= Status.IDLE && status.state <= Status.QUEUED
                && Float.isFinite(status.progress) && status.progress >= 0 && status.progress <= 1
                && status.secondsLeft >= 0 && status.totalSeconds >= 0 && status.maxSeconds >= 0) {
                onStatus.accept(status);
            }
        });
        register(5, ReportPart.class, toClient, ReportPart.CODEC, 17 + PART_SIZE, (part, context) -> {
            if (part.valid()) {
                onReportPart.accept(part);
            }
        });
        register(6, ArchiveRequest.class, toServer, ArchiveRequest.CODEC, 6 + ReportFiles.MAX_NAME, ArchiveRequest::handle);
        register(7, ArchiveCatalog.class, toClient, ArchiveCatalog.CODEC,
            6 + ReportFiles.KEEP * (17 + ReportFiles.MAX_NAME), (catalog, context) -> {
                if (catalog.valid) {
                    onArchiveCatalog.accept(catalog);
                }
            });
        register(8, ArchivePart.class, toClient, ArchivePart.CODEC, 17 + PART_SIZE, (part, context) -> {
            if (part.part.valid()) {
                onArchivePart.accept(part.part);
            }
        });
    }

    private static <T> void register(int id, Class<T> type, NetworkDirection direction, Codec<T> codec, int limit,
        BiConsumer<T, NetworkEvent.Context> handler) {
        CHANNEL.messageBuilder(type, id, direction)
            .encoder((message, buf) -> codec.encode.accept(buf, message))
            .decoder(buf -> {
                if (buf.readableBytes() > limit) {
                    throw new DecoderException("Oversized LagFinder packet: " + type.getSimpleName());
                }
                T message = codec.decode.apply(buf);
                if (buf.isReadable()) {
                    throw new DecoderException("Trailing data in LagFinder packet: " + type.getSimpleName());
                }
                return message;
            })
            .consumerNetworkThread((message, supplier) -> {
                NetworkEvent.Context context = supplier.get();
                context.setPacketHandled(true);
                handler.accept(message, context);
            })
            .add();
    }

    public static boolean present(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    public static void sendToServer(Request message, Connection connection) {
        if (present(connection)) {
            CHANNEL.sendTo(message, connection, NetworkDirection.PLAY_TO_SERVER);
        }
    }

    public static void sendTo(Object message, ServerPlayer player) {
        if (player.connection != null && present(player.connection.connection)) {
            CHANNEL.sendTo(message, player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
        }
    }

    /** Asks for a tick scan of the given length, for what it is for. */
    public record StartScan(int seconds, ScanFocus focus, boolean light) implements Request {

        private static final Codec<StartScan> CODEC = new Codec<>((buf, message) -> {
            buf.writeVarInt(message.seconds);
            buf.writeByte(message.focus.ordinal());
            buf.writeBoolean(message.light);
        }, buf -> {
            int seconds = buf.readVarInt();
            int focus = buf.readUnsignedByte();
            if (seconds < 1 || focus >= ScanFocus.values().length) {
                throw new DecoderException("Invalid LagFinder scan request");
            }
            return new StartScan(seconds, ScanFocus.of(focus), buf.readBoolean());
        });

        private static void handle(StartScan message, NetworkEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            if (!ServerScanner.INSTANCE.enqueueRequest(
                () -> ServerScanner.INSTANCE.start(player, message.seconds, message.focus, message.light))) {
                return;
            }
            // Told at once that it arrived: the server's tick that takes it up may be long in coming.
            Status queued = new Status();
            queued.state = Status.QUEUED;
            CHANNEL.reply(queued, context);
        }
    }

    public record CancelScan() implements Request {

        private static final Codec<CancelScan> CODEC = new Codec<>((buf, message) -> {}, buf -> new CancelScan());

        private static void handle(CancelScan message, NetworkEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ServerScanner.INSTANCE.enqueueRequest(() -> ServerScanner.INSTANCE.cancel(player));
            }
        }
    }

    /** Asks for the server's state, sent when the window opens. */
    public record Query(int protocol) implements Request {

        private static final Codec<Query> CODEC = new Codec<>((buf, message) -> buf.writeVarInt(message.protocol), buf -> new Query(buf.readVarInt()));

        private static void handle(Query message, NetworkEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player != null && message.protocol == PROTOCOL) {
                ServerScanner.INSTANCE.enqueueRequest(() -> ServerScanner.INSTANCE.sendStatus(player, null));
            }
        }
    }

    /**
     * Teleports the player to a place in a dimension (an instance from a report). For an entity, to where the entity
     * is now, when it is still there: it has often walked off since the report was made.
     */
    public record Teleport(int dim, int x, int y, int z, int entityId, String entityClass) implements Request {

        private static final Codec<Teleport> CODEC = new Codec<>((buf, message) -> {
            buf.writeInt(message.dim);
            buf.writeInt(message.x);
            buf.writeInt(message.y);
            buf.writeInt(message.z);
            buf.writeInt(message.entityId);
            buf.writeUtf(message.entityClass, MAX_CLASS_NAME);
        },
            buf -> new Teleport(
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readUtf(MAX_CLASS_NAME)));

        public Teleport(int dim, int x, int y, int z) {
            this(dim, x, y, z, -1, "");
        }

        /** To the instance of a report: to the entity itself when it is one. */
        public static Teleport to(ReportEntry entry) {
            if (entry.kind == LocationKind.ENTITY) {
                String type = entry.detail == null ? "" : entry.detail;
                return new Teleport(
                    entry.dim,
                    entry.x,
                    entry.y,
                    entry.z,
                    entry.entityId,
                    type.length() > MAX_CLASS_NAME ? "" : type);
            }
            return new Teleport(entry.dim, entry.x, entry.y, entry.z);
        }

        private static void handle(Teleport message, NetworkEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ServerScanner.INSTANCE.enqueueRequest(() -> ServerScanner.INSTANCE.teleport(player, message));
            }
        }
    }

    /** The server's state for the player: whether it may scan, and the scan running. */
    public static final class Status {

        /**
         * QUEUED: the start of a scan reached the server, which takes it up on its next tick (sent at once from the
         * network thread: the tick may be long on a server that lags, which is what is being looked for).
         */
        public static final int IDLE = 0, RUNNING = 1, BUSY = 2, SENDING = 3, QUEUED = 4;

        private static final Codec<Status> CODEC = new Codec<>((buf, status) -> {
            buf.writeVarInt(status.protocol);
            buf.writeBoolean(status.allowed);
            buf.writeBoolean(status.teleportAllowed);
            buf.writeByte(status.state);
            buf.writeFloat(status.progress);
            buf.writeVarInt(status.secondsLeft);
            buf.writeUtf(status.message == null ? "" : status.message, MAX_MESSAGE);
            buf.writeVarInt(status.totalSeconds);
            buf.writeVarInt(status.maxSeconds);
            buf.writeBoolean(status.paused);
        }, buf -> {
            Status status = new Status();
            status.protocol = buf.readVarInt();
            status.allowed = buf.readBoolean();
            status.teleportAllowed = buf.readBoolean();
            status.state = buf.readByte();
            status.progress = buf.readFloat();
            status.secondsLeft = buf.readVarInt();
            status.message = buf.readUtf(MAX_MESSAGE);
            status.totalSeconds = buf.readVarInt();
            status.maxSeconds = buf.readVarInt();
            status.paused = buf.readBoolean();
            return status;
        });

        public int protocol = PROTOCOL;
        public boolean allowed;
        public boolean teleportAllowed;
        public int state;
        public float progress;
        public int secondsLeft;
        /** A translation key of something to tell the player, or empty. */
        public String message = "";
        /** How long the scan running lasts in all (s), as the server allows it; 0 when none runs. */
        public int totalSeconds;
        /** The longest scan the server allows (s). */
        public int maxSeconds;
        /** The scan running stands still: the single player game is paused. */
        public boolean paused;

    }

    /** A part of a finished report (gzipped), sent over several messages. */
    public static final class ReportPart {

        private static final Codec<ReportPart> CODEC = new Codec<>((buf, part) -> {
            buf.writeInt(part.id);
            buf.writeInt(part.index);
            buf.writeInt(part.total);
            buf.writeByteArray(part.data);
        }, buf -> {
            int id = buf.readInt();
            int index = buf.readInt();
            int total = buf.readInt();
            byte[] data = buf.readByteArray(PART_SIZE);
            return new ReportPart(id, index, total, data);
        });

        public final int id, index, total;
        public final byte[] data;

        public ReportPart(int id, int index, int total, byte[] data) {
            this.id = id;
            this.index = index;
            this.total = total;
            this.data = data;
        }

        public boolean valid() {
            return total > 0 && total <= (ReportFiles.MAX_BYTES + PART_SIZE - 1) / PART_SIZE
                && index >= 0
                && index < total
                && data != null
                && data.length > 0
                && data.length <= PART_SIZE;
        }
    }

    /** A report file's name in the archive: printable ASCII only, and no longer than a saved name may be. */
    private static String readName(FriendlyByteBuf buf) {
        int length = buf.readUnsignedByte();
        if (length > ReportFiles.MAX_NAME || length > buf.readableBytes()) {
            throw new IllegalArgumentException("Invalid archive filename length");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        for (byte value : bytes) {
            if (value < 32 || value > 126) {
                throw new IllegalArgumentException("Invalid archive filename");
            }
        }
        return new String(bytes, StandardCharsets.US_ASCII);
    }

    private static void writeName(FriendlyByteBuf buf, String name) {
        byte[] bytes = name.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > ReportFiles.MAX_NAME) {
            throw new IllegalArgumentException("Archive filename is too long");
        }
        buf.writeByte(bytes.length);
        buf.writeBytes(bytes);
    }

    /** Asks for the list of the server's saved reports, or for one of them. */
    public static final class ArchiveRequest implements Request {

        public static final int LIST = 0, OPEN = 1;
        private static final Codec<ArchiveRequest> CODEC = new Codec<>((buf, request) -> {
            buf.writeInt(request.id);
            buf.writeByte(request.action);
            writeName(buf, request.name);
        }, buf -> {
            int id = buf.readInt();
            int action = buf.readUnsignedByte();
            String name = readName(buf);
            return new ArchiveRequest(id, action, name);
        });

        public final int id, action;
        public final String name;

        public ArchiveRequest(int id, int action, String name) {
            this.id = id;
            this.action = action;
            this.name = name;
        }

        /** Whether it asks for something that can be: the list, or a file named as a saved report is. */
        public boolean valid() {
            return id > 0 && (action == LIST && name.isEmpty()
                || action == OPEN && ReportFiles.describe(name, 1) != null);
        }

        private static void handle(ArchiveRequest request, NetworkEvent.Context context) {
            ServerPlayer player = context.getSender();
            if (player == null || !request.valid()) {
                return;
            }
            if (!ServerReports.INSTANCE.enqueue(player, request)) {
                CHANNEL.reply(new ArchiveCatalog(request.id, ArchiveCatalog.BUSY, List.of()), context);
            }
        }
    }

    /** The server's answer: the list of its saved reports, or why it can't give it (or the file asked for). */
    public static final class ArchiveCatalog {

        public static final int OK = 0, DENIED = 1, FAILED = 2, BUSY = 3;
        private static final Codec<ArchiveCatalog> CODEC = new Codec<>((buf, catalog) -> {
            if (catalog.saved.size() > ReportFiles.KEEP) {
                throw new IllegalArgumentException("Archive catalog is too large");
            }
            buf.writeInt(catalog.id);
            buf.writeByte(catalog.status);
            buf.writeByte(catalog.saved.size());
            for (ReportFiles.Saved entry : catalog.saved) {
                writeName(buf, entry.name);
                buf.writeLong(entry.time);
                buf.writeLong(entry.size);
            }
        }, buf -> {
            int id = buf.readInt();
            int status = buf.readUnsignedByte();
            int count = buf.readUnsignedByte();
            ArchiveCatalog catalog = new ArchiveCatalog(id, status, new ArrayList<>());
            catalog.valid = false;
            if (id < 1 || status > BUSY || count > ReportFiles.KEEP || status != OK && count != 0) {
                return catalog;
            }
            for (int i = 0; i < count; i++) {
                String name = readName(buf);
                long time = buf.readLong();
                ReportFiles.Saved entry = ReportFiles.describe(name, buf.readLong(), time);
                if (entry == null || entry.side != ScanSide.SERVER) {
                    catalog.saved.clear();
                    return catalog;
                }
                catalog.saved.add(entry);
            }
            catalog.valid = true;
            return catalog;
        });

        public final int id, status;
        public final List<ReportFiles.Saved> saved = new ArrayList<>();
        public boolean valid = true;

        public ArchiveCatalog(int id, int status, List<ReportFiles.Saved> saved) {
            this.id = id;
            this.status = status;
            this.saved.addAll(saved);
        }
    }

    /** A part of a saved report the player asked the server for. */
    public static final class ArchivePart {

        private static final Codec<ArchivePart> CODEC = new Codec<>(
            (buf, part) -> ReportPart.CODEC.encode.accept(buf, part.part),
            buf -> new ArchivePart(ReportPart.CODEC.decode.apply(buf)));

        public final ReportPart part;

        public ArchivePart(ReportPart part) {
            this.part = part;
        }
    }
}
