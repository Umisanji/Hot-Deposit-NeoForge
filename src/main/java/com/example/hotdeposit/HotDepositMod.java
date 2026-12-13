package com.example.hotdeposit;

import com.example.hotdeposit.network.HotDepositRequestPayload;
import com.example.hotdeposit.network.SyncBlacklistPayload;
import com.example.hotdeposit.network.ToggleBlacklistPayload;
import com.example.hotdeposit.network.HotDepositPackets;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Mod(HotDepositMod.MODID)
public class HotDepositMod {
    public static final String MODID = "hot_deposit";

    // Configuration Spec
    public static final ModConfigSpec CONFIG_SPEC;
    public static final HotDepositConfig CONFIG;

    static {
        var pair = new ModConfigSpec.Builder().configure(HotDepositConfig::new);
        CONFIG = pair.getLeft();
        CONFIG_SPEC = pair.getRight();
    }

    // Register Attachment Types
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);

    public static final Supplier<AttachmentType<Boolean>> QUICK_DEPOSIT_DISABLED =
            ATTACHMENT_TYPES.register("quick_deposit_disabled",
                    () -> AttachmentType.builder(() -> false)
                            .serialize(Codec.BOOL)
                            .build()
            );

    // Keep track of which block position a player is opening
    private static final Map<UUID, BlockPos> pendingContainerOpens = new HashMap<>();

    public HotDepositMod(IEventBus modEventBus, ModContainer container) {
        // Register configuration file
        container.registerConfig(ModConfig.Type.COMMON, CONFIG_SPEC);

        // Register attachment types
        ATTACHMENT_TYPES.register(modEventBus);

        // Register payload handlers event on the mod bus
        modEventBus.addListener(this::registerPayloads);

        // Register gameplay events on the NeoForge event bus
        NeoForge.EVENT_BUS.register(this);
    }

    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("1");

        // Client -> Server
        registrar.playToServer(
                HotDepositRequestPayload.TYPE,
                HotDepositRequestPayload.STREAM_CODEC,
                HotDepositPackets::handleHotDepositRequest
        );

        // Client -> Server
        registrar.playToServer(
                ToggleBlacklistPayload.TYPE,
                ToggleBlacklistPayload.STREAM_CODEC,
                HotDepositPackets::handleToggleBlacklist
        );

        // Server -> Client
        registrar.playToClient(
                SyncBlacklistPayload.TYPE,
                SyncBlacklistPayload.STREAM_CODEC,
                net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT ?
                HotDepositClient::handleSyncBlacklist : (payload, context) -> {}
        );
    }

    // Gameplay event handlers
    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ServerPlayer player) {
            BlockPos pos = event.getPos();
            BlockEntity be = event.getLevel().getBlockEntity(pos);
            if (be != null) {
                // If it exposes item capability, record it
                IItemHandler handler = event.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
                if (handler != null) {
                    pendingContainerOpens.put(player.getUUID(), pos);
                }
            }
        }
    }

    @SubscribeEvent
    public void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BlockPos pos = getContainerPos(player, event.getContainer());
            if (pos != null) {
                boolean disabled = isContainerDisabled(player.level(), pos);
                // Sync to client
                PacketDistributor.sendToPlayer(player, new SyncBlacklistPayload(pos, disabled));
            }
        }
    }

    @SubscribeEvent
    public void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Cleanup just in case
            pendingContainerOpens.remove(player.getUUID());
        }
    }

    // Helper to find the container's block position
    public static BlockPos getContainerPos(ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        // 1. Try to find the block entity directly from container slots
        for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            if (slot.container instanceof BlockEntity be) {
                return be.getBlockPos();
            }
        }

        // 2. Try looking target raycast (especially useful for double chests which wrap block entities in DoubleInventory)
        net.minecraft.world.phys.HitResult hit = player.pick(8.0D, 0.0F, false);
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BlockPos pos = ((net.minecraft.world.phys.BlockHitResult) hit).getBlockPos();
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be != null) {
                // Confirm it exposes item handler capability
                if (player.level().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP) != null) {
                    return pos;
                }
            }
        }

        // 3. Fallback to right click event registry
        return pendingContainerOpens.get(player.getUUID());
    }

    // Check if double chest or single chest is disabled
    public static boolean isContainerDisabled(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return false;

        try {
            if (be.getData(QUICK_DEPOSIT_DISABLED.get())) {
                return true;
            }
        } catch (Exception e) {
            // Defensive coding: if attachment check fails, default to enabled
        }

        BlockState state = level.getBlockState(pos);
        BlockPos otherPos = getOtherHalfOfDoubleChest(level, pos, state);
        if (otherPos != null) {
            BlockEntity otherBe = level.getBlockEntity(otherPos);
            if (otherBe != null) {
                try {
                    if (otherBe.getData(QUICK_DEPOSIT_DISABLED.get())) {
                        return true;
                    }
                } catch (Exception e) {
                    // Defensive coding
                }
            }
        }
        return false;
    }

    public static BlockPos getOtherHalfOfDoubleChest(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ChestBlock) {
            if (state.hasProperty(ChestBlock.TYPE) && state.hasProperty(ChestBlock.FACING)) {
                ChestType type = state.getValue(ChestBlock.TYPE);
                if (type != ChestType.SINGLE) {
                    Direction facing = state.getValue(ChestBlock.FACING);
                    Direction dir = (type == ChestType.LEFT) ? facing.getClockWise() : facing.getCounterClockWise();
                    return pos.relative(dir);
                }
            }
        }
        return null;
    }

    // Perform the quick deposit server side
    public static void performHotDeposit(ServerPlayer player) {
        try {
            Level level = player.level();
            BlockPos playerPos = player.blockPosition();
            Inventory playerInv = player.getInventory();

            boolean depositedAny = false;
            int totalItemsDeposited = 0;
            Set<BlockPos> processedPositions = new HashSet<>();

            // Scan radius from config
            int radius = CONFIG.scanRadius.get();
            BlockPos minPos = playerPos.offset(-radius, -radius, -radius);
            BlockPos maxPos = playerPos.offset(radius, radius, radius);

            for (BlockPos pos : BlockPos.betweenClosed(minPos, maxPos)) {
                BlockPos targetPos = pos.immutable();

                if (processedPositions.contains(targetPos)) {
                    continue;
                }

                BlockEntity be = level.getBlockEntity(targetPos);
                if (be == null) {
                    continue;
                }

                // Check if disabled
                if (isContainerDisabled(level, targetPos)) {
                    continue;
                }

                // Get IItemHandler capability
                IItemHandler containerHandler = level.getCapability(Capabilities.ItemHandler.BLOCK, targetPos, Direction.UP);
                if (containerHandler == null) {
                    continue;
                }

                // Mark this chest and its other half (if any) as processed
                processedPositions.add(targetPos);
                BlockState state = level.getBlockState(targetPos);
                BlockPos otherHalf = getOtherHalfOfDoubleChest(level, targetPos, state);
                if (otherHalf != null) {
                    processedPositions.add(otherHalf.immutable());
                }

                // Determine slots to scan in player inventory (excluding hotbar unless configured)
                int startSlot = CONFIG.includeHotbar.get() ? 0 : 9;
                boolean containerDeposited = false;

                for (int i = startSlot; i < 36; i++) {
                    ItemStack playerStack = playerInv.getItem(i);
                    if (playerStack.isEmpty()) {
                        continue;
                    }

                    // Check if container already contains this item type
                    boolean hasMatchingItem = false;
                    for (int slot = 0; slot < containerHandler.getSlots(); slot++) {
                        ItemStack containerStack = containerHandler.getStackInSlot(slot);
                        if (!containerStack.isEmpty() && ItemStack.isSameItemSameComponents(playerStack, containerStack)) {
                            hasMatchingItem = true;
                            break;
                        }
                    }

                    if (hasMatchingItem) {
                        int originalCount = playerStack.getCount();
                        // Insert into container
                        ItemStack remainder = ItemHandlerHelper.insertItem(containerHandler, playerStack, false);
                        int depositedCount = originalCount - remainder.getCount();

                        if (depositedCount > 0) {
                            playerInv.setItem(i, remainder);
                            depositedAny = true;
                            containerDeposited = true;
                            totalItemsDeposited += depositedCount;
                        }
                    }
                }

                // Spawn particles if items were deposited in this container
                if (containerDeposited && CONFIG.spawnParticles.get() && level instanceof ServerLevel serverLevel) {
                    Vec3 start = player.position().add(0, 1.0, 0); // player chest height
                    Vec3 end = Vec3.atCenterOf(targetPos);
                    spawnParticleLine(serverLevel, start, end);
                }
            }

            if (depositedAny) {
                // Play crunchy item bundle sound + pickup pop sound if enabled
                if (CONFIG.playSound.get()) {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.BLOCKS, 0.8f, 1.2f);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.0f);
                }

                if (CONFIG.showActionBarMessage.get()) {
                    player.displayClientMessage(
                            Component.translatable("message.hot_deposit.success", totalItemsDeposited),
                            true
                    );
                }
            } else {
                if (CONFIG.showActionBarMessage.get()) {
                    player.displayClientMessage(
                            Component.translatable("message.hot_deposit.no_items"),
                            true
                    );
                }
            }

            player.containerMenu.broadcastChanges();
        } catch (Exception e) {
            player.displayClientMessage(Component.literal("§c[HotDeposit Error] " + e.toString()), false);
            e.printStackTrace();
        }
    }

    // Helper to spawn a dense trail of happy villager particles from player to container
    public static void spawnParticleLine(ServerLevel level, Vec3 start, Vec3 end) {
        double distance = start.distanceTo(end);
        int steps = (int) (distance * 2.5); // 2.5 particles per block for dense line
        for (int i = 0; i <= steps; i++) {
            double ratio = (double) i / steps;
            double x = start.x + (end.x - start.x) * ratio;
            double y = start.y + (end.y - start.y) * ratio;
            double z = start.z + (end.z - start.z) * ratio;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
