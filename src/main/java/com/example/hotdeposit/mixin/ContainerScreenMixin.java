package com.example.hotdeposit.mixin;

import com.example.hotdeposit.HotDepositClient;
import com.example.hotdeposit.network.ToggleBlacklistPayload;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin extends Screen {

    @Shadow protected int imageWidth;
    @Shadow protected int imageHeight;
    @Shadow protected int leftPos;
    @Shadow protected int topPos;

    protected ContainerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void hotdeposit$addToggleButton(CallbackInfo ci) {
        if (HotDepositClient.currentContainerPos != null) {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;

            int lowestContainerY = 0;
            int highestPlayerY = 999;
            boolean foundPlayerSlot = false;
            boolean foundContainerSlot = false;

            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (screen.getMenu() != null && mc.player != null) {
                for (net.minecraft.world.inventory.Slot slot : screen.getMenu().slots) {
                    if (slot.container == mc.player.getInventory()) {
                        if (slot.y < highestPlayerY) {
                            highestPlayerY = slot.y;
                        }
                        foundPlayerSlot = true;
                    } else {
                        if (slot.y > lowestContainerY) {
                            lowestContainerY = slot.y;
                        }
                        foundContainerSlot = true;
                    }
                }
            }

            if (!foundPlayerSlot || !foundContainerSlot) {
                lowestContainerY = 70 - 16;
                highestPlayerY = 84;
            }

            int buttonWidth = 12;
            int buttonHeight = 12;
            int x = this.leftPos + this.imageWidth - buttonWidth - 8;
            int y = this.topPos + (lowestContainerY + 16 + highestPlayerY) / 2 - (buttonHeight / 2);

            Component label = Component.translatable(HotDepositClient.currentContainerDisabled ? "gui.hot_deposit.icon.disabled" : "gui.hot_deposit.icon.enabled");
            Button button = Button.builder(label, b -> {
                // Toggle client state
                HotDepositClient.currentContainerDisabled = !HotDepositClient.currentContainerDisabled;

                // Update label and tooltip
                b.setMessage(Component.translatable(HotDepositClient.currentContainerDisabled ? "gui.hot_deposit.icon.disabled" : "gui.hot_deposit.icon.enabled"));
                b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(
                        HotDepositClient.currentContainerDisabled ? "gui.hot_deposit.tooltip.disabled" : "gui.hot_deposit.tooltip.enabled"
                )));

                // Show feedback message on the action bar
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.translatable(
                            HotDepositClient.currentContainerDisabled ? "gui.hot_deposit.status.disabled" : "gui.hot_deposit.status.enabled"
                    ), true);
                }

                // Send toggle packet to server
                PacketDistributor.sendToServer(new ToggleBlacklistPayload(HotDepositClient.currentContainerPos));
            }).bounds(x, y, buttonWidth, buttonHeight).build();

            // Set initial tooltip
            button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(
                    HotDepositClient.currentContainerDisabled ? "gui.hot_deposit.tooltip.disabled" : "gui.hot_deposit.tooltip.enabled"
            )));

            this.addRenderableWidget(button);
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void hotdeposit$onClose(CallbackInfo ci) {
        // Reset client variables when closing the screen
        HotDepositClient.currentContainerPos = null;
        HotDepositClient.currentContainerDisabled = false;
    }
}
