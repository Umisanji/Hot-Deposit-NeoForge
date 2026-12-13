package com.example.hotdeposit.network;

import com.example.hotdeposit.HotDepositClient;
import com.example.hotdeposit.HotDepositMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class HotDepositPackets {

    public static void handleHotDepositRequest(HotDepositRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                HotDepositMod.performHotDeposit(player);
            }
        });
    }

    public static void handleToggleBlacklist(ToggleBlacklistPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                BlockPos pos = payload.pos();
                BlockEntity be = player.level().getBlockEntity(pos);
                if (be != null) {
                    boolean current = be.getData(HotDepositMod.QUICK_DEPOSIT_DISABLED.get());
                    boolean newValue = !current;
                    be.setData(HotDepositMod.QUICK_DEPOSIT_DISABLED.get(), newValue);
                    be.setChanged();

                    // Handle double chest halves sync
                    BlockState state = player.level().getBlockState(pos);
                    BlockPos otherHalfPos = HotDepositMod.getOtherHalfOfDoubleChest(player.level(), pos, state);
                    if (otherHalfPos != null) {
                        BlockEntity otherBe = player.level().getBlockEntity(otherHalfPos);
                        if (otherBe != null) {
                            otherBe.setData(HotDepositMod.QUICK_DEPOSIT_DISABLED.get(), newValue);
                            otherBe.setChanged();
                        }
                    }
                }
            }
        });
    }

}
