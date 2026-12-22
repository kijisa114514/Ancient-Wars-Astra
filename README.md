# AWR 1.21.1

面向 Minecraft Java 版 1.21.1 的 NeoForge 模组。围绕领地建设、生产物流、军团编制和攻城战展开。

## 构建

使用 JDK 21，项目自带 Gradle 8.12 Wrapper，目标 NeoForge 版本为 21.1.268。首次构建需要联网下载构建工具与依赖。

Windows PowerShell

```powershell
.\gradlew.bat jar
```

Linux 或 macOS

```sh
./gradlew jar
```

生成文件位于 `build/libs/awr-1.21-0.1.0.jar`。游戏关闭后将该文件放入对应实例的 `mods` 目录，同一实例只保留一个 AWR 版本。更新前请备份存档。

## 当前内容

- 领地核心、建筑虚影与施工、工坊、仓库和信使
- 亲卫、配装、军团令旗、骑兵、德鲁伊和入侵
- 攻城器械、云梯、舟桥、黄铜载具和步兵武器
- 飞机制造、机场整备、步话机轰炸和自动返航。炮击频道尚未开放。

## 验证范围

当前版本已在本地整合环境完成经营和大规模战斗的短时压测。远距离轰炸测试在跑道距目标 383 格、标定后玩家撤离的条件下完成两次出击。测试存档、自动修改世界的测试脚本和第三方整合包不随源码分发。

## 素材说明

部分模型、贴图和 NPC 皮肤源自 Ancient Warfare 2。见 [素材来源](src/main/resources/AW2-NOTICE.txt) 和 [相关许可](src/main/resources/AW2-LICENSE.txt)。
