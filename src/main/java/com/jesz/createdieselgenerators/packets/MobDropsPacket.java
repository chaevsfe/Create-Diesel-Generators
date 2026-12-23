package com.jesz.createdieselgenerators.packets;

import com.jesz.createdieselgenerators.CreateDieselGenerators;
import com.jesz.createdieselgenerators.content.entity_filter.ReverseLootTable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record MobDropsPacket(Map<Item, List<EntityType<?>>> drops) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<MobDropsPacket> TYPE =
        new CustomPacketPayload.Type<>(CreateDieselGenerators.rl("mob_drops"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MobDropsPacket> STREAM_CODEC = ByteBufCodecs.<RegistryFriendlyByteBuf, Item, List<EntityType<?>>, Map<Item, List<EntityType<?>>>>map(
        HashMap::new,
        ByteBufCodecs.registry(Registries.ITEM),
        ByteBufCodecs.registry(Registries.ENTITY_TYPE).apply(ByteBufCodecs.list())
    ).map(MobDropsPacket::new, MobDropsPacket::drops);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle() {
        ReverseLootTable.setSynced(drops);
    }
}
