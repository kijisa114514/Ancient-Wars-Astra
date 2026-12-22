package com.dsh.awr.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 前进哨所的结构生成（第一版：纯代码，不依赖数据包）。
 *
 * <p>为什么先写代码生成：需求文档里「结构生成」暂时照搬 AW2 作占位，但我们需要一个
 * <b>可复现、可断言</b>的最小样例来跑通「结构 → 据点 → 领地」这条链。代码生成的好处是
 * 尺寸/坐标完全确定，日志可以逐格核对；等 datapack 结构管线接上后再替换。</p>
 *
 * <p>布局（以中心点为原点，半宽 {@code half}，默认 5 即 11×11）：</p>
 * <pre>
 *   ┌───────────┐
 *   │ 塔        │   外墙高 3，顶部隔格放垛口
 *   │   内部空  │   -Z 方向正中开 3 宽城门
 *   │        塔 │   四角 3×3 塔楼，高 6，顶部插火把
 *   └───────────┘
 * </pre>
 */
public final class OutpostBuilder {

    public static final int HALF = 5;
    public static final int WALL_HEIGHT = 3;
    public static final int TOWER_HEIGHT = 6;

    public static int build(ServerLevel level, BlockPos center) {
        return build(level, center, HALF);
    }

    /** 返回实际放置的方块数，方便命令里打印。 */
    public static int build(ServerLevel level, BlockPos center, int half) {
        int placed = 0;
        BlockState floor = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState wall = Blocks.STONE_BRICK_WALL.defaultBlockState();
        BlockState battlement = Blocks.STONE_BRICK_SLAB.defaultBlockState();
        BlockState tower = Blocks.POLISHED_ANDESITE.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // 地基 + 清空内部
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos base = center.offset(dx, -1, dz);
                level.setBlock(base, floor, 2);
                placed++;
                for (int dy = 1; dy <= WALL_HEIGHT + 3; dy++) {
                    level.setBlock(base.above(dy), air, 2);
                }
            }
        }

        // 外墙
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                boolean edge = Math.abs(dx) == half || Math.abs(dz) == half;
                if (!edge) {
                    continue;
                }
                boolean gate = dz == -half && Math.abs(dx) <= 1;
                for (int dy = 0; dy < WALL_HEIGHT; dy++) {
                    if (gate && dy < 2) {
                        continue;
                    }
                    level.setBlock(center.offset(dx, dy, dz), wall, 2);
                    placed++;
                }
                if (!gate && ((dx + dz) & 1) == 0) {
                    level.setBlock(center.offset(dx, WALL_HEIGHT, dz), battlement, 2);
                    placed++;
                }
            }
        }

        // 四角塔楼
        int[][] corners = {{-half, -half}, {-half, half}, {half, -half}, {half, half}};
        for (int[] corner : corners) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy < TOWER_HEIGHT; dy++) {
                        level.setBlock(center.offset(corner[0] + dx, dy, corner[1] + dz), tower, 2);
                        placed++;
                    }
                }
            }
            level.setBlock(center.offset(corner[0], TOWER_HEIGHT, corner[1]),
                    Blocks.TORCH.defaultBlockState(), 2);
            placed++;
        }

        return placed;
    }

    private OutpostBuilder() {
    }
}
