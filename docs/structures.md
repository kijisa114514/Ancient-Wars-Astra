# 古代战争2：阿斯特拉 · 建筑创作者指南

适用于 Astra 0.2.0，Minecraft Java 1.21.1，NeoForge 21.1.268。

[提交建筑](https://github.com/kijisa114514/Ancient-Wars-Astra/issues/new?template=structure.md) · [示例建筑](structure-kit/orchard_stall.nbt) · [示例索引](structure-kit/entry.json) · [项目首页](../README.md)

**只有建筑文件也可以投稿。** 建筑作者负责把空间、入口和用途讲清楚。维护者可协助转格式、接入生成系统、布置居民与奖励。无需编写 Java，无需配置士兵、火炮或战利品。小型作品和整座城镇都欢迎。

## 一、我们想在世界里遇见什么

| 作品方向 | 可以从这里开始 | 请在图上标出来 |
| --- | --- | --- |
| 民居与日常生活 | 农舍、合院、公寓、公共浴室、孤儿院 | 临街入口、床位、公共空间 |
| 商业与交通 | 市集、面包坊、旅店、驿站、桥、码头 | 摊位朝向、道路接口、桥面高度和两岸落点 |
| 生产与资源 | 磨坊、林场、鱼市、酒庄、采石场、矿坑 | 原料区、仓储、装卸口、水位或地下部分 |
| 文化与地标 | 学院、图书馆、神殿、墓园、观星台、灯塔 | 远景轮廓、参观路径、视线方向 |
| 探索与自然 | 废村、沉船、山洞、瀑布、古树、地下遗迹 | 地表入口、回程、危险区域和可选奖励 |
| 街区与聚落 | 林间村、渔港、城镇街坊、独立公共建筑 | 道路宽度、接口、地形接缝和分块方法 |
| 防御与战争 | 哨所、营地、军港、兵工厂、要塞 | 进退路线、射界、岗位与掩体 |

这些是选题建议。风格、尺寸、材料和是否有人居住均可自定。以“玩家走近时认得出用途，走进去有地方可去”为目标。比如磨坊可以沿水渠进入碾磨间，从阁楼走外梯到卸货口，再接回村路。一个有这种动线的小建筑就能独立投稿。

建筑外观不会自动创建经营功能。要让磨坊生产、店主交易、船只移动或桥梁自动跨河，请把希望实现的行为另列为玩法需求。城镇拼接件、玩家可建造的工坊和野外独立结构走不同的接入流程。

## 二、只做建筑的投稿方法

1. **选地和定方向。** 在测试世界搭建，记录版本、主入口、地面、地下室和悬挑部分。局部坐标从选区西北底角的 (0,0,0) 算起，向东 X 增加，向上 Y 增加，向南 Z 增加。若不熟悉坐标，附一张带标注的俯视图即可。
2. **把路接到边界。** 让主门、院门、台阶和公共区域能走通，门外预留一段可接路的铺面。检查屋檐、阳台和招牌下方净空。庭院和空地可用于交易、集会、耕作或装卸。标出哪些格子可以平整，哪些必须保留水、洞穴或空气。
3. **导出干净的选区。** 优先提交 Java 版原版结构 `.nbt`，也接受 `.litematic`、`.schem` 供转换。使用结构方块时，在有权限的测试世界执行 `/give @s minecraft:structure_block`，切换到保存模式，填写名称、相对位置和尺寸，检查选框，关闭包含实体后保存至磁盘。例名 `awr:community/orchard_stall`，在存档的 `generated/awr/structure/community/` 中找对应文件。大型建筑可交完整投影，或分件导出并附相对偏移表。投影、原版结构及模组索引不能靠修改扩展名互转。
4. **检查内容。** 保留必要内饰。清理测试命令方块、意外刷怪源、私人书籍、玩家 UUID、无关实体和装满测试物资的箱子。若使用其他模组方块，写明模组名、版本和可替代方块。需要 NPC 时交坐标表或标注图即可。
5. **试放与截图。** 尝试在另一块地上载入，检查入口、楼梯、栅栏连接、屋顶、水流和光照。推荐附全景、入口、典型室内各一张。桥、滨水建筑和地下结构再附一张侧视图。
6. **投稿。** 在[投稿表](https://github.com/kijisa114514/Ancient-Wars-Astra/issues/new?template=structure.md)中附 ZIP 或可访问的下载链接。若用 Git，Fork 后建立分支，把建筑、预览图和说明放在 `submissions/<作者>/<作品>/`，向 main 发起 PR。可参考 [PR 模板](../.github/PULL_REQUEST_TEMPLATE/structure.md)。单独投稿不会改变玩家世界，审核与接入后才可能自然生成。

### 示例投稿卡

> **果蔬摊 · Orchard Stall**  
> 作者：Astra 示例。原版方块，无额外依赖。  
> 9 × 5 × 7，地板位于局部 Y=0，主入口朝南，南侧中央接路。  
> 适合平原村口或驿站旁。红白篷布下摆瓜果，柜台中央可穿行。  
> 无守军、无宝箱、无交易逻辑。维护者可选配商贩。  
> 投稿时请用自己的署名替换示例，并写明来源、改编许可、是否允许修改及随模组分发。

下载 [orchard_stall.nbt](structure-kit/orchard_stall.nbt)，放到测试存档的 `generated/awr/structure/community/orchard_stall.nbt`。重新进入世界后用结构方块的加载模式选择 `awr:community/orchard_stall`，检查范围再加载。也可以在有权限的空白测试世界中使用下方命令。它会写入方块。

```mcfunction
/place template awr:community/orchard_stall ~ ~ ~
```

示例放在文档目录，正式 JAR 不包含这个摊位。使用存档模板能检查建筑造型，但不会走 Astra 的自然选址、阵营记录或工程器部署逻辑。

## 三、想自己接入野外生成的作者

以下操作针对**源码仓库中的普通独立结构**。当前索引由模组从 classpath 读取并缓存。只把文件扔进 mods、放进普通数据包或执行 /reload，都不能向该索引追加一个新 ID。

### 1. 复制模板并登记

在分支中，把样例 NBT 复制到 `src/main/resources/data/awr/structure/community/orchard_stall.nbt`。目录名为单数 `structure`。用小写英文、数字、下划线和分级路径命名，避免重名。结构索引中填 `community/orchard_stall`，运行时查找 `awr:community/orchard_stall`。

打开 [structures.json](../src/main/resources/data/awr/worldgen/structures.json)，在最外层数组中追加下列**一个对象**，与前项之间加逗号。不要覆盖整个文件。可直接复制 [entry.json](structure-kit/entry.json)。

```json
{
  "id": "community/orchard_stall",
  "type": "ground",
  "territory": "generic",
  "faction": "",
  "size": [
    9,
    5,
    7
  ],
  "offset": [
    4,
    1,
    3
  ],
  "worldGen": true,
  "dimensionList": [
    0
  ],
  "dimensionWhiteList": true,
  "biomes": [
    "minecraft:plains",
    "minecraft:sunflower_plains"
  ],
  "biomeWhiteList": true,
  "selectionWeight": 1,
  "minDuplicateDistance": 512,
  "clusterValue": 1,
  "border": 0,
  "fill": 1,
  "leveling": 1,
  "preserveBlocks": false
}
```

| 字段 | 如何填写 |
| --- | --- |
| id、size | ID 全局唯一。尺寸按 X、Y、Z 顺序，与 NBT 的 size 完全一致，包含屋檐与地下层。 |
| offset | 局部放置锚点。地面在局部第 g 层时，普通平地常用 [中心 X, g+1, 中心 Z]。本例中心为 [4,1,3]。实际落点会随方向转动。 |
| type | ground 用于陆地，water 用于水域，island 使用岛屿校验。水域同时核对 minWaterDepth、maxWaterDepth。跨河桥、贴崖洞口等另需选址适配。 |
| territory、faction | 通用建筑可用 generic 和空阵营。只面向特定势力时参照已存在的领地名。阵营字段不会凭空创建居民。 |
| worldGen | true 才参与普通自然生成。false 一般在读取时跳过。当前仅荆冠要塞有专门的禁用索引例外与试放命令。 |
| biomes、biomeWhiteList | 填群系资源 ID。白名单模式优先精确匹配，部分旧群系有族回退。不要用空白名单表示所有群系。 |
| dimensionList、dimensionWhiteList | 主世界 0，下界 -1，末地 1。空维度列表会补 0。 |
| selectionWeight、minDuplicateDistance、unique | 权重是合格候选之间的相对权重，最低按 1 处理。相同结构的最小距离按格填写。unique 用于限制同一维度重复生成。 |
| clusterValue | 消耗领地集群额度，过高会被过滤。小型日常建筑可从 1 开始。 |
| fill、leveling、border | 控制地基填补、地形平整与边界检查。先在平地和缓坡对比，再增加容差。 |
| preserveBlocks | true 可保留模板缺省位置的原方块。显式写出的空气仍可能挖空地形。地下室、沟渠和树冠旁必须检查。 |

普通建筑不必改城镇文件。若要加入拼接式城镇，请先参考 [town_parts.json](../src/main/resources/data/awr/worldgen/town_parts.json)、[towns.json](../src/main/resources/data/awr/worldgen/towns.json)、[wall_parts.json](../src/main/resources/data/awr/worldgen/wall_parts.json) 和 [walls.json](../src/main/resources/data/awr/worldgen/walls.json)，同时提供地块尺寸、接路边、旋转和相邻关系。经营工坊还需要工作方块、蓝图及生产规则，不能仅靠 structures.json 实现。

### 2. 可选的居民、宝箱和防御

- **纯景观**可以完成上一步就直接进入构建。普通结构写入器按方块放置，勿依赖原版模板的 entities 列表来部署 NPC。
- **驻军**在站位放 `awr:unit_station`，方块实体数据示例为 `{id:"awr:unit_station",faction:"empire",role:"archer",mainhand:"minecraft:bow",once:1b,player_range:32,spawn_delay:4}`。站位要有支撑，上方留净空。一次性站不要保存 spent 或旧单位引用。旧模板还可使用 worldgen/once.json，值为升序排列的局部序号数组，序号按 `x + sizeX * (z + sizeZ * y)` 计算。中立居民的行为和交易请另行协商。
- **宝箱**可在箱子方块实体中指定 `LootTable:"awr:chests/community/orchard_stall"`，对应 `data/awr/loot_table/chests/community/orchard_stall.json`。可以参考[现有战利品表](../src/main/resources/data/awr/loot_table/chests/thornkeep)。检查首次打开与重载后的结果，避免让常见民居成为稀有物资的稳定来源。
- **工程器**在 [vehicle_slots.json](../src/main/resources/data/awr/worldgen/vehicle_slots.json) 顶层按相同结构 ID 增加对象。下面是独立格式示例，不要把火炮放入果蔬摊。

```json
{
  "community/watch_post": {
    "size": [17, 9, 17],
    "faction": "empire",
    "slots": [["ballista_stand_turret", 2, 8.5, 1, 12.5, 180, 180]]
  }
}
```

每行依次为器械类型、旧等级 0–4、局部 X/Y/Z、底盘角、炮塔角。实际等级加一，未旋转时游戏角度为 180° 减记录角度。坐标从模板最小角计算。只给已存在的模板登记点位。为每台器械预留操作空间和射界，在附近安排同阵营 siege_engineer。未加载、无人或阵营单位达到生成阈值时，炮台可能保持空置。

### 3. 构建与验收

在仓库根目录使用 JDK 21。Windows 运行 `.\gradlew.bat clean jar`，Linux 或 macOS 运行 `./gradlew clean jar`。从 build/libs 取成品，装入独立的 1.21.1 测试实例，移走旧版 JAR 并重启。构建会检查索引引用的模板是否缺失，仍需自行核对尺寸、方块和实际摆放。

- 用原版模板试放验证造型。检查四个方向、门与台阶、水源、围栏、容器、地下层和接路点。不要在正式存档试写。
- 自然生成要在新区域验证。默认出生保护距离为 400 格。群系、领地、地形、占地、间距、集群额度和随机权重都可能筛掉候选。用 `/awr gen stats` 看统计，查日志中的 `AWR-WORLDGEN` 与 `missing template`。
- `/awr gen here` 会在当前区块强制尝试随机候选，跳过部分安全检查，不能指定作品 ID。`/awr gen thornkeep` 只用于荆冠要塞。不要把普通模板试放当作自然生成已通过。
- 包围盒体积达到 32,768 格的普通自然结构会分批施工。大型作品要确认整个范围能加载，检查离开后重载、完工后的载具和一次性站，记录卡顿与掉落物。超大作品可先提交分区方案。
- 在 PR 中列出测试版本、已通过和未通过的项目，附至少一组可复现的操作。无测试条件可以明确写“待协助试放”。

实现参考：[索引](../src/main/java/com/dsh/awr/worldgen/WorldgenIndex.java) · [生成流程](../src/main/java/com/dsh/awr/worldgen/WorldgenHandler.java) · [写入器](../src/main/java/com/dsh/awr/worldgen/StructureWriter.java) · [载具槽位](../src/main/java/com/dsh/awr/worldgen/VehicleSlots.java) · [生成机制说明](aw2-generation.md)
