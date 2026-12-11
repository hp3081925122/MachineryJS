package com.hp.machineryjs.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 蓝图中的单个相对坐标格：以控制器为原点 (0,0,0)。
 * 局部坐标与脚本俯视切片完全一致（以控制器朝南 SOUTH 为基准）：
 * - relX = col - controllerCol（从左到右递增）
 * - relY = layer - controllerLayer（从底到顶递增）
 * - relZ = row - controllerRow（从上到下递增；数组末行位于控制器正面一侧，数组首行位于控制器背面一侧）
 */
public record PatternCell(
        int relX,
        int relY,
        int relZ,
        char symbol,
        boolean controllerCell,
        BlockMatcher matcher
) {
    /**
     * 将俯视局部偏移按控制器水平朝向做纯正交旋转（行列式恒为 +1，不发生镜像翻转）。
     */
    public static BlockPos toWorldOffset(int relX, int relY, int relZ, Direction facing) {
        return switch (facing) {
            case SOUTH -> new BlockPos(relX, relY, relZ);
            case WEST -> new BlockPos(-relZ, relY, relX);
            case NORTH -> new BlockPos(-relX, relY, -relZ);
            case EAST -> new BlockPos(relZ, relY, -relX);
            default -> new BlockPos(relX, relY, relZ);
        };
    }

    public BlockPos toWorldPos(BlockPos controllerPos, Direction facing) {
        return controllerPos.offset(toWorldOffset(relX, relY, relZ, facing));
    }
}
