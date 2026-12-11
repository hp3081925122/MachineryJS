package com.hp.machineryjs;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.blueprint.PatternCell;
import com.hp.machineryjs.blueprint.ValidationError;
import com.hp.machineryjs.port.PortRole;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;

/**
 * MachineryJS 调试与测试指令：
 * - /machineryjs list：列出所有已加载的多方块定义
 * - /machineryjs check：校验准星指向的控制器并输出详细错误与已绑定仓室
 * - /machineryjs build：创造/OP 权限一键按蓝图在准星控制器处搭建测试结构
 */
public final class MachineryCommands {
    private MachineryCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("machineryjs")
                .then(Commands.literal("list").executes(ctx -> executeList(ctx.getSource())))
                .then(Commands.literal("check").executes(ctx -> executeCheck(ctx.getSource())))
                .then(Commands.literal("build")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> executeBuild(ctx.getSource()))));
    }

    private static int executeList(CommandSourceStack source) {
        var all = MultiblockRegistry.getAllServerDefinitions();
        source.sendSuccess(() -> Component.translatable("machineryjs.cmd.list_header", all.size()), false);
        for (MultiblockDefinition def : all) {
            source.sendSuccess(() -> Component.literal(" - " + def.getId() + " (" + def.getControllerBlockId() + ")"), false);
        }
        return all.size();
    }

    private static int executeCheck(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        ControllerBlockEntity controller = findLookedController(player);
        if (controller == null) {
            source.sendFailure(Component.translatable("machineryjs.cmd.no_controller"));
            return 0;
        }
        controller.forceValidateNow();
        source.sendSuccess(() -> Component.translatable(
                "machineryjs.cmd.check_result",
                controller.getMachineId().toString(),
                controller.getStatus().name()
        ), false);
        if (controller.isFormed()) {
            if (controller.getDefinition() != null && controller.getDefinition().getRepeatableLayer() != null) {
                source.sendSuccess(() -> Component.literal("  repeatCount: " + controller.getRepeatCount()), false);
            }
            if (controller.getProxiedCount() > 0) {
                source.sendSuccess(() -> Component.literal("  proxiedBlocks: " + controller.getProxiedCount()), false);
            }
            for (PortRole role : PortRole.values()) {
                int count = controller.getBoundPortPositions(role).size();
                if (count > 0) {
                    source.sendSuccess(() -> Component.literal("  " + role.getSerializedName() + ": " + count), false);
                }
            }
        } else {
            for (ValidationError err : controller.getLastErrors()) {
                source.sendFailure(err.toDisplayLine());
            }
        }
        return 1;
    }

    private static int executeBuild(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        ControllerBlockEntity controller = findLookedController(player);
        if (controller == null) {
            source.sendFailure(Component.translatable("machineryjs.cmd.no_controller"));
            return 0;
        }
        MultiblockDefinition def = controller.getDefinition();
        if (def == null) {
            source.sendFailure(Component.translatable("machineryjs.cmd.no_definition"));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos ctrlPos = controller.getBlockPos();
        Direction facing = controller.getFacing();
        int placed = 0;
        for (PatternCell cell : def.getCells()) {
            if (cell.controllerCell() || cell.matcher().isAny()) {
                continue;
            }
            BlockPos target = cell.toWorldPos(ctrlPos, facing);
            if (cell.matcher().isAir()) {
                level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                placed++;
                continue;
            }
            List<BlockState> candidates = cell.matcher().getDisplayStates();
            if (!candidates.isEmpty()) {
                level.setBlockAndUpdate(target, candidates.get(0));
                placed++;
            }
        }
        controller.forceValidateNow();
        int finalPlaced = placed;
        source.sendSuccess(() -> Component.translatable("machineryjs.cmd.built", finalPlaced, controller.getStatus().name()), false);
        return 1;
    }

    private static ControllerBlockEntity findLookedController(ServerPlayer player) {
        HitResult hit = player.pick(8.0, 0.0F, false);
        if (hit instanceof BlockHitResult bhr && player.level().getBlockEntity(bhr.getBlockPos()) instanceof ControllerBlockEntity c) {
            return c;
        }
        return null;
    }
}
