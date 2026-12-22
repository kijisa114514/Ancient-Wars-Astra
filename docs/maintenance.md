# 古代战争2：阿斯特拉 · 开发与维护

[项目首页](../README.md) · [玩家手册](guide.md) · [配方索引](recipes.md)

<a id="build"></a>

## 构建与发布

仓库为 [kijisa114514/Ancient-Wars-Astra](https://github.com/kijisa114514/Ancient-Wars-Astra)，默认分支为 `main`。克隆私有仓库需要访问权限。旧工作副本在仓库根目录运行 `git remote set-url origin https://github.com/kijisa114514/Ancient-Wars-Astra.git` 即可继续使用。

使用 JDK 21、Gradle 8.12、NeoForge ModDev 2.0.78、NeoForge 21.1.268。首次构建需要下载 Gradle、插件和游戏依赖。Gradle 属性默认允许构建进程使用 4 GiB 堆，该值与游戏内存设置独立。

```powershell
git clone https://github.com/kijisa114514/Ancient-Wars-Astra.git
Set-Location Ancient-Wars-Astra
java -version
.\gradlew.bat --version
.\gradlew.bat clean jar
Get-FileHash build/libs/awr-1.21-0.1.0.jar -Algorithm SHA256
```

Linux 和 macOS 可用 `./gradlew clean jar`。已有完整离线缓存时可传 `--offline`。本次验证使用本机 Gradle 8.12 的离线构建。发布前检查 `build/libs` 中的成品，只分发正常模组 JAR。不要分发本地游戏目录、世界副本、登录信息或调试记录。

### 升级和回退

1. 退出客户端并停止服务端，备份世界、配置及旧 JAR。确认装载的世界没有正在写盘。
2. 替换两端旧文件。项目名为 `astra`，显示名为「古代战争2：阿斯特拉」。保留 `awr`、Java 包名 `com.dsh.awr`、物品 ID、命令前缀和原有 JAR 文件名。
3. 在世界副本中确认核心所有权、配装、军令、仓库库存、车位和飞行员关联。旧世界不会随改名自动摆放新建筑。
4. 需要回退时先关服，恢复配套的旧 JAR、配置和世界备份。避免让缺少模组的环境保存正式世界。
5. 修改配方后在仓库根目录运行 `python tools/recipes.py`，把配方源文件和更新后的索引一同提交。脚本需要 Python 3.9 或更新版本，无外部依赖。修改说明书后用 PowerShell 7 执行 `./tools/handbook.ps1 -OutFile docs/astra-handbook.html` 更新离线阅读版。

## 工程导航

Java 根目录为 [com/dsh/awr](../src/main/java/com/dsh/awr)。游戏逻辑、持久化与命令由服务端判定，界面显示和输入在客户端处理。新增功能时同时检查注册、存档、网络同步、本地化和资源。

| 路径或类 | 负责内容 |
| --- | --- |
| [AwrMod.java](../src/main/java/com/dsh/awr/AwrMod.java)、registry | 模组入口、物品、方块和创造栏 |
| core、territory、core/client | 核心、领地保护、地图、臣民、配装与军团 |
| building、worksite、warehouse | 图纸、施工、生产、仓库与物流 |
| guard、entity/FactionUnit、combat | 亲卫补给、阵营 AI、友伤与箭矢弹道 |
| entity/SiegeEngine、GroundDrive、Deployment | 载具、地面行驶、技师运输 |
| entity/Invasion、HeavyLadder、Pontoon | 入侵、登城和跨壕 |
| worksite/Foundry、entity/Airfield、Kestrel、FlightPath | 铸造、机库、飞行状态和航线 |
| item/CommandFlag、Radio、network、menu、client | 军令、步话机、数据包、容器与渲染 |
| structure、garrison、worldgen | 结构、驻军和世界生成 |
| [assets/awr](../src/main/resources/assets/awr) | 贴图、语言、模型、建筑资源 |
| [data/awr](../src/main/resources/data/awr) | 工作台配方、掉落表、世界生成数据 |

### 世界生成与扩展

[世界生成设置](../src/main/resources/data/awr/worldgen/worldgen_settings.json) 默认开启结构和城镇生成。出生保护范围为 400 格，城镇最短间距设置为 1440 格。生成还受群系、地形与概率影响。建议在新世界或新探索的区块检查。自然生成配置中的领地参数和玩家在核心设置的领地半径分开处理。

在有权限的测试世界中，可用 `/awr gen stats` 查看生成统计，`/awr stations 32` 查看附近站位，`/awr station` 查询站位信息。以游戏命令补全为准。不要在正式世界开启 `-Dawr.autotest=true`，该开发入口会改变游戏模式、传送和清理指定实体。

基础运行依赖见 [neoforge.mods.toml](../src/main/resources/META-INF/neoforge.mods.toml)。外部模组的物种、作物和物品需要在对应实例中安装。已有农夫乐事部分作物及 Alex’s Mobs、Alex’s Caves 部分动物的测试记录。自定义生长、繁殖、骑乘或战斗机制需逐项验证。当前没有覆盖所有第三方物种的兼容性保证。

## 性能记录与回归方法

以下为改名前同一游戏逻辑版本的单机整合服务器实测。测试机为 i5-14600KF、RTX 5060 Ti、Java 21、最大堆 8 GiB，29 个模组。渲染和模拟距离均为 12，帧率上限 120。每组从相同存档副本设置阵型，预热 60 刻、采样 180 刻。压力场景提高了单位生命，战斗经过仍有随机性。

| 场景 | 平均 MSPT 前 → 后 | 优化后 P95 毫秒 | 优化后 TPS | 优化后 FPS |
| --- | ---: | ---: | ---: | ---: |
| 空场 | 2.4 → 2.1 | 3.9 | 20.0 | 119.0 |
| 50 工人、10 信使、20 渔场 | 2.8 → 2.5 | 3.3 | 20.0 | 119.0 |
| 130 工人、20 信使、40 渔场 | 4.4 → 3.4 | 5.9 | 20.0 | 118.6 |
| 50 对 50 | 9.8 → 5.0 | 9.2 | 20.0 | 118.6 |
| 100 对 100，另加 10 辆坦克 | 22.6 → 11.0 | 17.8 | 20.0 | 56.8 |
| 200 对 200，含额外混合兵种 | 42.8 → 21.8 | 32.4 | 20.0 | 37.4 |
| 260 对 260 攻城，另加支援单位 | 63.4 → 36.8 | 57.7 | 19.9 | 27.9 |

20 TPS 对应每刻 50 毫秒预算。最大场景还有 27/180 刻超时，寻路约占服务端线程采样的 58.5%。渲染帧率与模拟速度应分开观察。短期数据不能推算长时间内存占用、多人公网延迟或服务器人数上限。

优化包括空区域磁性方块扫描、弓箭求解、失败路线重试间隔、错开索敌和黄铜模型法线复用。原地障碍移除后，重复寻路可能等待 12 至 15 刻。Alex’s Caves 2.0.10 的兼容逻辑在存在候选磁性方块时保留原扫描。已检查 512 组弹道和 12 项磁性方块增删结果。

### 建议的验收顺序

1. **新世界**　生存模式领取四名亲卫，保存重进，检查补给与装备没有重复发放。
2. **生产**　从空地建成渔场和仓库，确认信使送货。重进存档后核对库存、空闲岗位和配装。
3. **军团**　用两点设置阵线，再下达闭环巡逻，确认战后归位并能撤销命令。
4. **载具**　检查车位占用、技师运输、一格坡、独立炮塔、桥面通行和墙顶落脚。对照攻击次数和存活数排除单位停止工作造成的假提速。
5. **航空**　沿用 383 格平地靶场。上轮加速测试中，玩家在距目标约 183 格处标定，随后撤至 483 格外。两次起飞前目标区块均未加载。两次爆点离标记约 12.25 和 22.31 格，距各自随机瞄准点约 0.39 格。4761 块靶面全部保留。两次均返航，飞行员离机，临时航空票据归零。此测试没有覆盖复杂地形或飞行中断线。
6. **部署前**　核对模组列表、日志与资源缺失提示。专用服务器、长时间运行、跨维度切换和多人高负载仍需单独验证。

[返回玩家手册](guide.md) · [项目首页](../README.md)
