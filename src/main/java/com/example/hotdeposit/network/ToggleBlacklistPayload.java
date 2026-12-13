package com.example.hotdeposit.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ToggleBlacklistPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<ToggleBlacklistPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("hot_deposit", "toggle_blacklist"));
    public static final StreamCodec<FriendlyByteBuf, ToggleBlacklistPayload> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, ToggleBlacklistPayload::pos,
        ToggleBlacklistPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
