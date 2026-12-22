package com.dsh.awr.client;

import com.dsh.awr.AwrMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 离线验收辅助：JVM 参数 {@code -Dawr.autotest=true} 时，进入世界后按固定脚本
 * 传送 / 生成攻城器 / 调好视角，便于用截图核对模型尺寸。
 *
 * <p>默认关闭，不影响正常游戏。</p>
 */
@EventBusSubscriber(modid = AwrMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class AutoTest {
    private static final boolean ENABLED = Boolean.getBoolean("awr.autotest");
    private static final String[] COMMANDS = {
            "gamemode creative",
            "time set day",
            "weather clear",
            "kill @e[type=awr:siege_engine]",
            "kill @e[type=awr:faction_unit]",
            "tp @s -25 82 30 0 0",
            "awr siege cannon",
            "tp @s -29 82 30 0 0",
            "awr siege ballista",
            "tp @s -21 82 30 0 0",
            "awr siege catapult",
            "tp @s -25 86 40 180 25",
            "awr combat status"
    };

    private static int ticks;
    private static int index;
    private static boolean done;

    private AutoTest() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || done) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        if (ticks < 120 || ticks % 20 != 0) {
            return;
        }
        if (index >= COMMANDS.length) {
            done = true;
            AwrMod.LOGGER.info("[AWR-AUTOTEST] DONE all {} commands", COMMANDS.length);
            return;
        }
        String command = COMMANDS[index];
        index++;
        mc.player.connection.sendUnsignedCommand(command);
        AwrMod.LOGGER.info("[AWR-AUTOTEST] {}/{} {}", index, COMMANDS.length, command);
    }
}
