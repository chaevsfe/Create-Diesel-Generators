package com.jesz.createdieselgenerators.packets;

import com.jesz.createdieselgenerators.content.entity_filter.ReverseLootTable;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class CDGPackets {

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(EntityFilterScreenPacket.TYPE, EntityFilterScreenPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EntityFilterScreenPacket.TYPE,
            (payload, context) -> context.player().level().getServer().execute(() -> payload.handle(context.player())));

        PayloadTypeRegistry.clientboundPlay().register(MobDropsPacket.TYPE, MobDropsPacket.STREAM_CODEC);
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            if (ServerPlayNetworking.canSend(player, MobDropsPacket.TYPE))
                ServerPlayNetworking.send(player, new MobDropsPacket(ReverseLootTable.getLoaded()));
        });
    }
}
