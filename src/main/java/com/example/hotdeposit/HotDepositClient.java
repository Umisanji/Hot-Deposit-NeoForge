package com.example.hotdeposit;

import com.example.hotdeposit.network.HotDepositRequestPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public class HotDepositClient {
    public static KeyMapping depositKey;

    public static BlockPos currentContainerPos = null;
    public static boolean currentContainerDisabled = false;

    @EventBusSubscriber(modid = HotDepositMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static class ModEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            depositKey = new KeyMapping(
                    "key.hot_deposit.deposit",
                    GLFW.GLFW_KEY_G,
                    "category.hot_deposit"
            );
            event.register(depositKey);
        }
    }

    @EventBusSubscriber(modid = HotDepositMod.MODID, value = Dist.CLIENT)
    public static class GameEvents {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null && mc.screen == null) {
                while (depositKey != null && depositKey.consumeClick()) {
                    PacketDistributor.sendToServer(new HotDepositRequestPayload());
                }
            }
        }
    }

    public static void handleSyncBlacklist(com.example.hotdeposit.network.SyncBlacklistPayload payload, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            currentContainerPos = payload.pos();
            currentContainerDisabled = payload.disabled();

            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
                screen.init(mc, screen.width, screen.height);
            }
        });
    }
}
