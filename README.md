# Ancient Wars: Astra

**古代战争2：阿斯特拉**　·　Minecraft Java 1.21.1　·　NeoForge 21.1.268　·　模组版本 0.2.0

从四名亲卫和一座王国核心起步，建造农场与仓库，招募工人和士兵，再用铸造车间把领地的产出变成攻城器、坦克和双翼机。第一场入侵会在核心建立十个游戏日后到来。

本项目以 Ancient Warfare 2 为基础独立开发。历史工程名为 AWR，注册 ID 继续使用 `awr`。仓库包含模组源码、完整整合包及展示存档。

## 0.2.0 单模组

[下载 0.2.0 JAR](https://github.com/kijisa114514/Ancient-Wars-Astra/releases/download/v0.2.0/awr-1.21-0.2.0.jar) · [发布说明与校验值](https://github.com/kijisa114514/Ancient-Wars-Astra/releases/tag/v0.2.0)

本版更新了殖民地补给、工程技师、野外势力建筑、一次性守军、工程器部署与生产区布局。下方完整整合包仍为 0.1.0-1。已有整合包的玩家请备份存档，退出游戏，在 mods 中移走旧版 awr JAR 再放入新版，其他依赖保留。

## 建筑作者招募

欢迎民居、村镇、商铺、磨坊、港口、桥梁、宗教建筑、自然景观、地下遗迹和军事设施。可以只交建筑，不需要会编程。维护者可协助格式转换、选址和玩法接入。

[建筑创作者指南](docs/structures.md) · [下载果蔬摊示例](docs/structure-kit/orchard_stall.nbt) · [直接投稿](https://github.com/kijisa114514/Ancient-Wars-Astra/issues/new?template=structure.md) · [参与开发](CONTRIBUTING.md)

## 完整整合包

[下载 Ancient Wars: Astra 整合包](https://github.com/kijisa114514/Ancient-Wars-Astra/releases/download/pack-0.1.0-1/Ancient-Wars-Astra-1.21.1-pack.1.mrpack) · [安装说明与备用下载](https://github.com/kijisa114514/Ancient-Wars-Astra/tree/main/modpack)

使用支持 `.mrpack` 的启动器导入新实例。已包含展示存档，首次导入会自动联网下载 28 个第三方模组。游戏使用 Java 21、Minecraft 1.21.1 和 NeoForge 21.1.268。

## 展示存档

[下载 Astra_Showcase.zip](https://github.com/kijisa114514/Ancient-Wars-Astra/raw/refs/heads/main/showcase/Astra_Showcase.zip) · [安装说明与七区导览](https://github.com/kijisa114514/Ancient-Wars-Astra/tree/main/showcase)

从中庭参观载具、殖民地建筑、八种农田、斯巴达武器和特殊骑兵。前往机场用步话机呼叫轰炸，或在演武台启动可复位的 90 秒攻城战。机场调度依赖原玩家 UUID。

## 项目说明书

| 想做什么 | 阅读入口 |
| --- | --- |
| 安装、开局、查看按键 | [玩家手册 · 从零开始](docs/guide.md#start) |
| 建造工坊、派工、配装、物流 | [领地经营](docs/guide.md#economy) |
| 管理亲卫、指挥小队、培养骑兵和宠物 | [军团与伙伴](docs/guide.md#army) |
| 调动坦克、架桥、登城、抵御入侵 | [工程器与攻防](docs/guide.md#siege) |
| 造飞机、安排地勤、呼叫轰炸 | [航空支援](docs/guide.md#air) |
| 查找合成材料、物品 ID 和升级配方 | [工作台配方索引](docs/recipes.md) |
| 查错、迁移存档、从源码构建、了解压测 | [常见问题](docs/guide.md#faq) · [开发与维护](docs/maintenance.md) |

[下载离线说明书](https://github.com/kijisa114514/Ancient-Wars-Astra/raw/refs/heads/main/docs/astra-handbook.html) 后用浏览器打开，可搜索配方或打印。源码和配方原文链接需要联网。

## 五分钟入门

1. 可直接导入上面的整合包。若仅需自行构建单模组，在 JDK 21 环境中运行 `.\gradlew.bat jar`，Linux 和 macOS 用 `./gradlew jar`。首次构建需要联网。将 `build/libs/awr-1.21-0.2.0.jar` 放入对应实例的 `mods` 文件夹。已有旧版时先备份世界并移走旧 JAR。
2. 进入生存模式，按 **K** 查看亲卫和补给。四人同时出战时，初始补给约够六分钟。
3. 准备四块木板、两个铁锭、两个箱子和一个金块，合成王国核心。放在开阔处，右键划定领地。
4. 先建一个渔场、一个仓库，用一名工人和一名信使跑通生产与收货。再扩展农场、铸造车间和防线。

> **开战前注意**　步话机轰炸有散布并会伤害友军。炮击频道尚未开放。近距离防御时先确认己方位置。

## 来源与许可

本项目保留原素材的署名和许可。请阅读 [AW2 素材来源](src/main/resources/AW2-NOTICE.txt) 和 [GPL-3.0 许可文本](src/main/resources/AW2-LICENSE.txt)。涉及原有模型、贴图、NPC 皮肤的再分发应遵守对应条款。项目其余内容的许可标记见 [模组元数据](src/main/resources/META-INF/neoforge.mods.toml)。
