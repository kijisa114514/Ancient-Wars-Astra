package com.dsh.awr;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * AWR 的可调参数。
 *
 * <p>数值原则（吸取 AW2 重制版的教训）：</p>
 * <ul>
 *   <li><b>工人不产能量</b>。工人只提供「劳动倍率」，影响的是<b>每个动作花多少时间</b>，
 *       而不是往工坊里灌能量。AW2 重制版把「工人站桩」当成能量来源（每次 +1600、每动作 -100），
 *       结果一个农夫永远吃不空能量池，吞吐直接飙到 0.8 动作/tick —— 这是它产能失控的根。</li>
 *   <li><b>能源必须来自基础设施</b>（风车/水车/畜力，后续实现）。没有基础设施的工坊只能靠
 *       {@link #WORKSITE_AMBIENT_ENERGY} 这个极慢的环境补给，基本等于停摆。</li>
 *   <li><b>吞吐有硬上限</b>：{@link #WORKSITE_MAX_ACTIONS_PER_SECOND} 是全局天花板，任何倍率都不能突破它。</li>
 * </ul>
 */
public final class AwrConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue WORKSITE_MAX_ACTIONS_PER_SECOND;
    public static final ModConfigSpec.IntValue WORKSITE_AMBIENT_ENERGY;
    public static final ModConfigSpec.IntValue WORKSITE_CAPACITY;
    public static final ModConfigSpec.IntValue WORKSITE_ACTION_COST;
    public static final ModConfigSpec.IntValue TERRITORY_MAX_RADIUS;
    public static final ModConfigSpec.IntValue WORKSITE_ACTION_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue WORKSITE_SCAN_RADIUS;
    public static final ModConfigSpec.IntValue WORKSITE_MIN_ACTION_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue WORKSITE_MAX_WORKERS;
    public static final ModConfigSpec.IntValue WORKER_HIRE_GOLD;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("工作方块（Work site）参数").push("worksites");
        WORKSITE_MAX_ACTIONS_PER_SECOND = b
                .comment("吞吐硬上限：每秒最多执行多少个动作（20 tick 一次算 1/s）。默认 2，即最快每 10 tick 一个动作。")
                .defineInRange("maxActionsPerSecond", 2, 1, 20);
        WORKSITE_AMBIENT_ENERGY = b
                .comment("没有基础设施时，工坊每秒自行积累的能量。默认 2，对应容量 1000 / 成本 100 时约 50 秒一个动作。")
                .defineInRange("ambientEnergyPerSecond", 2, 0, 1000);
        WORKSITE_CAPACITY = b
                .comment("工坊能量池容量。")
                .defineInRange("capacity", 1000, 100, 100000);
        WORKSITE_ACTION_COST = b
                .comment("每个动作消耗的能量。")
                .defineInRange("actionCost", 100, 1, 10000);
        WORKSITE_ACTION_INTERVAL_TICKS = b
                .comment("工作方块的基准间隔（tick），对应「1 个工人」的节奏。默认 60 = 3 秒一个动作。",
                        "实际间隔 = 基准 / 在岗工人数，再被 minActionIntervalTicks 兜底。")
                .defineInRange("actionIntervalTicks", 60, 20, 1200);
        WORKSITE_MIN_ACTION_INTERVAL_TICKS = b
                .comment("再怎么加人也快不过这个间隔（tick）。默认 10 = 每秒 2 个动作，",
                        "防止工人堆成一坨把吞吐刷到 AW2 那种失控水平。")
                .defineInRange("minActionIntervalTicks", 10, 1, 200);
        WORKSITE_MAX_WORKERS = b
                .comment("同一个工作方块最多能站几个工人。默认 4（4 人 = 0.75 秒一个动作）。")
                .defineInRange("maxWorkersPerSite", 4, 1, 16);
        WORKSITE_SCAN_RADIUS = b
                .comment("工作方块的扫描半径（水平，单位：方块）。农田/畜牧场都以方块为中心找目标。默认 5。")
                .defineInRange("scanRadius", 5, 1, 16);
        b.pop();

        b.comment("工作 NPC 招募参数").push("workers");
        WORKER_HIRE_GOLD = b
                .comment("招募一个工人需要的金锭数量（另需 1 把铁镐 + 1 份食物包）。")
                .defineInRange("hireGoldIngots", 2, 0, 64);
        b.pop();

        b.comment("领地参数").push("territory");
        TERRITORY_MAX_RADIUS = b
                .comment("领地半径上限（单位：区块）。默认 8，即 17×17 区块。")
                .defineInRange("maxRadiusChunks", 8, 1, 32);
        b.pop();

        SPEC = b.build();
    }

    private AwrConfig() {
    }
}
