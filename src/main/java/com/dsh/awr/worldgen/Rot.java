package com.dsh.awr.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/** AW2 {@code BlockTools.rotateInArea / rotateFacing} 的 1.21 等价实现。 */
public final class Rot {
    private Rot() {
    }

    /** 与 1.12 {@code BlockTools.rotateInArea} 逐行一致。 */
    public static BlockPos rotateInArea(BlockPos pos, int xSize, int zSize, int turns) {
        int xSize1 = xSize;
        int zSize1 = zSize;
        int x = pos.getX();
        int z = pos.getZ();
        int x1 = x;
        int z1 = z;
        int positiveTurns = turns > 0 ? turns : 4 + turns;
        for (int i = 0; i < positiveTurns; i++) {
            x = zSize - 1 - z1;
            z = x1;
            x1 = x;
            z1 = z;
            xSize = zSize1;
            zSize = xSize1;
            xSize1 = xSize;
            zSize1 = zSize;
        }
        return new BlockPos(x, pos.getY(), z);
    }

    /** 1.12 {@code EnumFacing.HORIZONTALS} 的 turns 计算：(horizontalIndex + 2) % 4。 */
    public static int turnsForFace(Direction face) {
        return (face.get2DDataValue() + 2) % 4;
    }

    public static Rotation rotationForTurns(int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** 原版 {@code WorldStructureGenerator.getStepNumber}。 */
    public static int stepNumber(int x, int z, int minX, int maxX, int minZ, int maxZ) {
        int steps = 0;
        if (x < minX - 1) {
            steps += (minX - 1) - x;
        } else if (x > maxX + 1) {
            steps += x - (maxX + 1);
        }
        if (z < minZ - 1) {
            steps += (minZ - 1) - z;
        } else if (z > maxZ + 1) {
            steps += z - (maxZ + 1);
        }
        return steps;
    }
}
