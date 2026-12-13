package com.example.hotdeposit.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HotDepositRequestPayload() implements CustomPacketPayload {
    public static final Type<HotDepositRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("hot_deposit", "request"));
    public static final StreamCodec<FriendlyByteBuf, HotDepositRequestPayload> STREAM_CODEC = StreamCodec.unit(new HotDepositRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
