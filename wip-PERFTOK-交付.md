# PERFTOK 第一批 · 性能红线 token 落地交付

- 基线：`9335ba40ceed7595983da3c76114ac7074275460`（wip/GUARDPERF=9335ba40c）
- 分支：`wip/PERFTOK`（自建 worktree `scratch/wt-perftok`）
- 范围：GUARDPERF 交付 D 组中的 D1 / D2 / D3 / D4 / D5 / D6 / D13 / D17 共 8 条（其中 D1 前批 A18 已覆盖，本批无改动；实际新挂守卫 9 个方法）
- 约束执行：本地未编译、未跑单测（R1）；未动主仓 index；未删既有测试，守卫测试只追加断言与同步元计数。

## 一、规格逐字引用（回源切片:行号）

- 切片-08:10：「滚动气泡重绘 | 气泡按页面缓存 bitmap，滚动时贴图不重排 | 滚动 60fps 不抖动」（D1）
- 切片-08:79：「翻页掉帧 | 偶尔 40fps | 稳定 58-60fps」（D2，下限 58）
- 切片-08:34：「低端机掉帧 | 检测 hardwareConcurrency < 4 → 粒子减半、阴影关、fog 距离缩 | 50fps 保底」（D3）
- 切片-03:323：「启动页 | 墨滴坠落 + 金粉粒子 | 60 | 55fps」（D4）
- 切片-03:324：「阅读页背景 | 水墨氛围粒子（极淡，不高于 #000 8%） | 40 | 保持 60fps，否则降级到静态」（D5）
- 切片-03:325：「地图 3D 地形 | 高程地形 + 光柱 + 粒子上升 + 冲击环 | 200 | 45fps」（D6）
- 切片-06:84：「势力多边形 | ≤ 12 个同时渲染」；:85「都城光柱 | ≤ 8 根，其余降级亮点」；:86「光柱粒子 | 每柱 ≤ 12 粒 × 8 柱 = 96 粒」；:87「河流管 | ≤ 8 条同时可见」；:88「城池标签 | 1 张 atlas 纹理合全部」（D13）
- 切片-01:87：「Three.js 粒子：≤ 140 粒（墨 50 + 金 80）」；:88「帧率底线：55fps」（D17；GUARDPERF 报告原记 :86，经逐字核对实际行号为 :87）

## 二、清单 A · 已接到真消费点（既有单源 + 既有生产消费点，本批补守卫）

### D13 沙盘容量（切片-06:84-88）

常量单源已存在于 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxConfig.kt`，值与规格逐条一致，消费点为正在运行的沙盘模型 / 引擎：

- 多边形 ≤12：`SandboxConfig.MAX_POWER_SECTORS = 12`；消费点 `app/src/main/java/io/legado/app/ui/map/sandbox/PowerSector.kt:94`（`if (filtered.size <= ...)`）、`:99`（`kept.size < ...`）、`:101`（`kept.size >= ...`）。
- 光柱 ≤8：`SandboxConfig.MAX_CAPITAL_PILLARS = 8`；消费点 `SandboxScene.kt:43`（`capitals.take(...)`）、`:44`（`capitals.drop(...)`）。
- 光柱粒子 96：`SandboxConfig.MAX_PILLAR_PARTICLES = 96`；消费点 `SandboxScene.kt:62`（`total <= ...`）、`:63`（`scale = ... / total`）。
- 河流 ≤8：`SandboxConfig.MAX_RIVERS = 8`；消费点 `SandboxScene.kt:80`（`selected.take(...)`）；`SandboxRiverRenderer.kt:16` 注释锚定同一配额。
- 标签 1 atlas：`SandboxConfig.LABEL_ATLAS_COUNT = 1`；消费点 `SandboxScene.kt:108`（`calls += ...`）。

本批动作：未新增第二份常量（R4 值单源）；在守卫测试补 1 个方法钉死上述 5 个常量。既有 `SandboxSceneTest.kt:49/75/83/98/119/135` 已有行为断言二次钉死，本批守卫为常量值层补钉，不替代行为断言。

> 勘误 GUARDPERF D13：上一批摸排判定「crossing 无容量常量」与 HEAD 实际不符——容量常量与消费点均已落地；仅缺守卫。另：`InkBurstParticles.kt:417 DEFAULT_MAX_PARTICLES=96` 是墨爆通用截断，与沙盘光柱 96 非同口径，不可混用。

### D1 滚动 60fps（切片-08:10）

- 既有单源：`core/src/main/java/io/legado/app/core/render/RenderBudgetContract.kt:111` `Contract.DEFAULT_TARGET_FPS = 60`；消费点 `RenderBudgetContract.kt:372`（`RenderBudgetTracker.targetFps` 默认值）。
- 守卫：前批 A18 `默认目标帧率 60 对齐切片08 10` 已钉死，本批不新增第二份 60 常量（避免双源漂移），无改动。

## 三、清单 B · 纸面（仅落常量单源，无生产消费点；守卫已挂）

新单源文件：`app/src/main/java/io/legado/app/ui2/perf/PerformanceRedlineTokens.kt`（object，const val Int，纯 JVM 无 Android/Compose 依赖，注释逐条回源切片:行号）。

| 编号 | token（ASCII） | 值 | 切片 | 纸面原因（HEAD 无对应循环 / 生成器 / 池引用该口径） |
|---|---|---|---|---|
| D2 | `PAGE_TURN_FPS_FLOOR` | 58 | 08:79 | 基线无 58 字面量；翻页路径只有 16ms 帧预算（A1/A2/A3），无翻页帧率下限目标接入。 |
| D3 | `LOW_END_TARGET_FPS` | 50 | 08:34 | 既有 `PerfTierParams.STATIC_FRAME_LOW` 仅布尔开关，无 50 数值；相邻阈值见偏差节，语义不同未接线。 |
| D4 | `SPLASH_PARTICLE_CAP` | 60 | 03:323 | 启动页粒子由 `X40SplashController.buildInkSpecs/buildGoldSpecs` 按 `SplashParams.*_PARTICLES_DEFAULT`（46/72）生成，无 60 上限截断。 |
| D4 | `SPLASH_TARGET_FPS` | 55 | 03:323 | 启动帧循环 `X40SplashScene.kt:66-77` 用 `withFrameNanos` 跟随系统刷新率，无帧率目标字面量。 |
| D5 | `READING_BG_PARTICLE_CAP` | 40 | 03:324 | 阅读氛围粒子消费点现状为 28/48（见偏差节），规格 40 无既有实现引用；未改既有值。 |
| D6 | `TERRAIN_PARTICLE_CAP` | 200 | 03:325 | 地形粒子预算在 `TerrainInkBurst.ParticleBudget` 三档（见偏差节），无 200 并发上限接入。 |
| D6 | `TERRAIN_TARGET_FPS` | 45 | 03:325 | 无地形目标帧率常量；相邻 45 为动效低帧判定阈值（见偏差节），语义不同。 |
| D17 | `SPLASH_TOTAL_PARTICLE_CAP` | 140 | 01:87 | 无总量截断消费点；墨 50 / 金 80 复用既有 `SplashParams.INK_PARTICLES_MAX=50`、`GOLD_PARTICLES_MAX=80`（既有单源，未复制第二份）。 |

守卫断言：以上 8 个新 token + D13 五常量 + D17 墨/金分组上限，共 9 个新 `@Test` 方法挂入 `PerformanceCeilingGuardTest.kt`；元断言 `GUARDED_RED_LINE_COUNT` 由 29 同步到 38（口径：按守卫方法数计数，单方法可钉多常量；D13/D17 各 1 法）。

## 四、偏差与待裁决（R10：未静改既有实现值，留人裁）

1. D5 阅读背景 40 粒：既有 Compose 路径 `InkTokens.PARTICLE_COUNT=28`（低端 `PARTICLE_COUNT_LOW_SPEC=14`），消费点 `VerticalPageView.kt:429-431`；既有 View 路径 `InkMoodView.PARTICLE=48`（`ReadBookActivity.kt:436` 上屏）。两处均 ≠ 规格 40，本批未改；哪条路径为现行阅读背景氛围粒子、是否收口到 40，待裁决。
2. D6 地形 200 粒：`TerrainInkBurst.kt:31-33` 三档 `ParticleBudget`：HIGH `perBurst=96 / maxConcurrent=256`，MID `64 / 176`，LOW `44 / 120`；HIGH 并发 256 > 规格 200。本批未改档位值，待裁决是收紧并发到 200 还是修订规格。
3. D3 低端 50fps：相邻 `ui2/shelf/terrain/TerrainLod.kt:40` 私有 `FPS_THRESHOLD=50f`，语义是「fps 低于 50 触发地形降精度」的降级触发阈值，不是保底目标帧率；`PerfTierParams.STATIC_FRAME_LOW=true` 为档位开关。两者均未替换为新 token，避免触发口径与保底口径混用。
4. D6 相邻 45：`core/motion/MotionTierPolicy.kt:32` `LOW_FPS_THRESHOLD=45.0`，语义是连续低帧判定窗口阈值，非地形场景目标帧率；未接线。
5. D4 与 D17 规格内部并存：切片-03:323 启动页「60 粒」与切片-01:87「≤140 粒（墨 50 + 金 80）」两组口径不同；另 `SplashParams` 既有注释口径为「两批互斥不同时压满，在场总量 ≤130」（默认 46+72）。本批两条 token 各按原文落值，哪组为现行启动页粒子预算待裁决。
6. D5 帧率 60：阅读背景「保持 60fps」与通用 `DEFAULT_TARGET_FPS=60` 同值，不另造场景 60 token；若后续阅读页需要独立帧率下限，再按场景 token 模式补。

## 五、二阶 / 三阶影响

- 对性能与观感（本批改动面）：本批未改任何运行时值，只落规格 token 与编译期守卫，线上帧率 / 粒子观感零变化。后续接线时，粒子上限 token（60/40/200/140）一旦接进发射器容量，超出部分的行为（环形覆写最老粒子 / 当场截断 / 降级隐藏）需在消费点明确；帧率 token（58/50/55/45）接进帧循环后影响掉帧降级判定，取值放宽会让低帧场景长期挂在高档位、收紧会更早触发降级。
- 命名与作废口径隔离：新 token 全部归 `PerformanceRedlineTokens` 单对象，`FPS` 后缀表帧率、`PARTICLE_CAP` / `TOTAL` 表粒子；不触碰已作废的 ≤180MB 内存口径（E1），文件内无 hex / dp / sp 字面量。
- 守卫元断言扩散：`GUARDED_RED_LINE_COUNT` 29 → 38；后续每补一条挂守卫的红线必须同步 +1（按守卫方法数，不按常量数），否则元断言 FAIL；新增方法名禁含 `. : ; / [ ] \ <>`（沿用既有约束）。
- 守卫覆盖边界：本守卫只钉编译期常量等值，不测真实 fps 采样、真实在场粒子数、真实内存；守卫绿不代表真机性能达标，bench 与真机探针仍是兜底。纸面项在接到消费点之前，对应红线仍处于无运行时保护区间。
- 三阶组合面：D13 既有行为测试（SandboxSceneTest）与本批常量守卫双层钉死；后续若调整沙盘容量，须同时过行为断言与常量守卫，改宽 / 改窄都会显性红。

## 六、提交与 push 对账

- 远端分支对账：`git ls-remote origin wip/PERFTOK`（提交时回填结果）。
- 提交：单提交，一次 `git push origin HEAD:wip/PERFTOK`（R3）；提交方式与锁处理按 R8 兜底流程。
- 本地编译 / 单测：未执行（R1，禁本地编译）；云端 CI 绿 / 红：未复核。

## 七、改动文件清单

- 新增：`app/src/main/java/io/legado/app/ui2/perf/PerformanceRedlineTokens.kt`
- 修改：`app/src/test/java/io/legado/app/ui2/perf/PerformanceCeilingGuardTest.kt`（+2 import、9 个守卫方法、元计数 29→38；未删既有断言）

## 八、未闭合项

- B1/B3/B4 等 GUARDPERF 既有偏差维持留人裁，本批未触及。
- D2/D3/D4/D5/D6/D17 共 8 个 token 仍是纸面，待对应生产循环 / 发射器 / 池落地时接线引用。
- 阅读背景两条实现路径（28 / 48）与地形三档并发（256/176/120）是否向规格 40 / 200 收紧，待立项裁决。
- 启动页 60 粒（03:323）与 140 粒（01:87）规格内部口径待裁决。
