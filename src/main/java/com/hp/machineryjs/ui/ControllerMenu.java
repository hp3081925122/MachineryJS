package com.hp.machineryjs.ui;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * 多方块控制器菜单：
 * 按双端一致的 UiDefinition 绑定控制器自带槽位与玩家背包，定期向打开界面的玩家同步实时遥测快照。
 */
public class ControllerMenu extends AbstractContainerMenu {
    private static final int SYNC_INTERVAL_TICKS = 5;

    private final BlockPos controllerPos;
    private final @Nullable ControllerBlockEntity controller;
    private final Player viewingPlayer;
    private final UiDefinition uiDefinition;
    private final int controllerSlotCount;
    private final ResourceLocation machineId;
    private final Direction controllerFacing;

    private ControllerSyncState clientSyncState;
    private int syncTicker = 0;

    public static ControllerMenu fromNetwork(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        ControllerBlockEntity be = playerInventory.player.level().getBlockEntity(pos) instanceof ControllerBlockEntity c ? c : null;
        return new ControllerMenu(containerId, playerInventory, pos, be);
    }

    public ControllerMenu(int containerId, Inventory playerInventory, ControllerBlockEntity controller) {
        this(containerId, playerInventory, controller.getBlockPos(), controller);
    }

    private ControllerMenu(int containerId, Inventory playerInventory, BlockPos pos, @Nullable ControllerBlockEntity controller) {
        super(MachineryRegistries.CONTROLLER_MENU.get(), containerId);
        this.controllerPos = pos;
        this.controller = controller;
        this.viewingPlayer = playerInventory.player;
        this.clientSyncState = ControllerSyncState.empty(pos);

        int slots = controller != null ? controller.getControllerInventory().getSlots() : 0;
        this.controllerSlotCount = slots;
        this.controllerFacing = controller != null ? controller.getFacing() : Direction.SOUTH;

        UiDefinition resolvedUi = null;
        ResourceLocation resolvedMachineId = controller != null ? controller.getControllerBlockId() : ResourceLocation.withDefaultNamespace("air");

        if (controller != null) {
            if (playerInventory.player.level().isClientSide) {
                ClientMultiblockSnapshot snap = MultiblockRegistry.getClientByController(controller.getControllerBlockId());
                if (snap != null) {
                    resolvedUi = snap.uiDefinition();
                    resolvedMachineId = snap.id();
                }
            } else {
                MultiblockDefinition def = MultiblockRegistry.getServerByController(controller.getControllerBlockId());
                if (def != null) {
                    resolvedUi = def.getUiDefinition();
                    resolvedMachineId = def.getId();
                }
            }
        }
        this.machineId = resolvedMachineId;
        this.uiDefinition = resolvedUi != null ? resolvedUi : UiDefinition.createDefault(slots);

        // 先按固定索引 0..slots-1 绑定控制器自带槽位，保证双端槽位索引严格一致
        Map<Integer, int[]> slotCoords = new HashMap<>();
        int[] playerInvCoord = null;
        for (UiDefinition.WidgetSpec widget : this.uiDefinition.widgets()) {
            if (widget.type() == UiDefinition.WidgetType.CONTROLLER_SLOT) {
                slotCoords.put(widget.intParam1(), new int[]{widget.x() + 1, widget.y() + 1});
            } else if (widget.type() == UiDefinition.WidgetType.PLAYER_INVENTORY) {
                playerInvCoord = new int[]{widget.x(), widget.y()};
            }
        }

        if (controller != null && slots > 0) {
            for (int i = 0; i < slots; i++) {
                int[] xy = slotCoords.get(i);
                int sx = xy != null ? xy[0] : -1000;
                int sy = xy != null ? xy[1] : -1000;
                addSlot(new SlotItemHandler(controller.getControllerInventory(), i, sx, sy));
            }
        }

        // 若 UI 布局声明了玩家背包位置，按标准 3×9 + 快捷栏 9 格添加
        if (playerInvCoord != null) {
            int ix = playerInvCoord[0];
            int iy = playerInvCoord[1];
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInventory, col + row * 9 + 9, ix + col * 18, iy + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col, ix + col * 18, iy + 58));
            }
        }
    }

    public BlockPos getControllerPos() {
        return controllerPos;
    }

    public UiDefinition getUiDefinition() {
        return uiDefinition;
    }

    public ResourceLocation getMachineId() {
        return machineId;
    }

    public Direction getControllerFacing() {
        return controllerFacing;
    }

    public ControllerSyncState getClientSyncState() {
        return clientSyncState;
    }

    public void applyClientSyncState(ControllerSyncState state) {
        this.clientSyncState = state;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (controller != null && viewingPlayer instanceof ServerPlayer serverPlayer) {
            if ((syncTicker++ % SYNC_INTERVAL_TICKS) == 0) {
                controller.sendStateToPlayer(serverPlayer);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < controllerSlotCount) {
            if (!moveItemStackTo(stack, controllerSlotCount, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (controllerSlotCount > 0) {
            if (!moveItemStackTo(stack, 0, controllerSlotCount, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (controller == null || controller.isRemoved()) {
            return false;
        }
        return player.distanceToSqr(controllerPos.getCenter()) <= 64.0;
    }
}
