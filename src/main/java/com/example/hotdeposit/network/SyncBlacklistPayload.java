package com.example.hotdeposit.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SyncBlacklistPayload(BlockPos pos, boolean disabled) implements CustomPacketPayload {
    public static final Type<SyncBlacklistPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("hot_deposit", "sync_blacklist"));
    public static final StreamCodec<FriendlyByteBuf, SyncBlacklistPayload> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, SyncBlacklistPayload::pos,
        ByteBufCodecs.BOOL, SyncBlacklistPayload::disabled,
        SyncBlacklistPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
