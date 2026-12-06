package dev.blackchannel.logic;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import java.util.function.Predicate;

/** A server-controlled participant. The embedded connection never opens a listening socket. */
final class DuelPlayer extends ServerPlayer {
    static final String NAME = "Rook_BC";
    final LocalConnection local;
    DuelBrain brain;

    DuelPlayer(MinecraftServer server, UUID id) {
        super(server, server.overworld(), new GameProfile(id, NAME));
        local = new LocalConnection();
    }

    static final class LocalConnection extends Connection {
        final EmbeddedChannel transport;
        LocalConnection() {
            super(PacketFlow.SERVERBOUND);
            transport = new EmbeddedChannel(this);
            setProtocol(ConnectionProtocol.PLAY);
        }
        @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 0); }
        @Override public boolean isMemoryConnection() { return true; }
        @Override public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
            if (listener != null) listener.onSuccess();
        }
    }

    @Override public void tick() {
        super.tick();
        // A real client's game packet listener drives doTick. Our connection has no client tick.
        if (!isRemoved()) doTick();
    }

    void halt() {
        zza = 0;
        xxa = 0;
        setJumping(false);
        setSprinting(false);
    }

    void face(Vec3 point) {
        Vec3 d = point.subtract(getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        setYRot(yaw);
        setYHeadRot(yaw);
        setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    boolean equip(Predicate<ItemStack> wanted) {
        var inv = getInventory();
        if (wanted.test(getMainHandItem())) return true;
        for (int i = 0; i < 36; i++) {
            if (!wanted.test(inv.getItem(i))) continue;
            if (i < 9) inv.selected = i;
            else {
                ItemStack old = getMainHandItem();
                setItemInHand(InteractionHand.MAIN_HAND, inv.getItem(i));
                inv.setItem(i, old);
            }
            inv.setChanged();
            return true;
        }
        return false;
    }
}
