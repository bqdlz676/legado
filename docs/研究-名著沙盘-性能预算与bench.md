# 研究 · 名著沙盘 · 性能预算与可机械判 bench 方案 + 降级阶梯

> ①任务首行：为「落文」《四大名著 3D 沙盘》出性能预算与可机械判的 bench 方案 + 降级阶梯，产出可被落地期直接照做的规格稿。
> ②绝对路径：仓库根 `/home/user/Doubao/chats/38454122521460994/legado`；预算依据 `docs/研究-名著沙盘-渲染与资产链.md`、`docs/研究-名著沙盘-资产原型验证.md`（实测 27.26KB/园、6B/顶点、≈2.5MiB 峰值）、`docs/查证-名著沙盘-D17底座能力.md`（12 条硬限制）、`docs/星空天象层-实施规格-合并定稿.md` §十三 降级与 §十四 验收判据（先例口径）；机制 `docs/机制-子代理必读.md`。
> ③第一步命令：`sed -n '/## 十三、⑤ 边界与降级/,+16p' docs/星空天象层-实施规格-合并定稿.md; grep -n "FRAME_BUDGET_MS\|DrawBudget" -r app/src/main/java/io/legado/app/ui/map | head -10`。

## 0. 任务与范围

- 只做性能预算 / bench / 降级这一片：预算三档表、可机械判 bench 口径、写死顺序的降级阶梯、降级域隔离、测量与回归分工。
- 明确不写：渲染路线候选选型、资产二进制格式细则、任何 `.kt`/`.xml` 改动；本单不改代码、不编译。
- 环境声明：沙箱无 Android 运行时 / Skia Canvas，帧率、内存、解码、上屏数字**全部为预算与判据，非实测达标**；真机才能定的阈值一律标「初值 + 待真机校准」，不许断言已达标（对齐机制必读 §1 未验证项声明、原型验证稿 §9）。
- 红线口径（逐字对齐上游）：
  - 内存三档（F-04 / P-03）：进程峰值 PSS ≤100MB 过；100–120MB 注「待优化」并挂优化项；>120MB 打回（`docs/落文-规格切片/切片-21-架构层.md:27`，旁证 `docs/修复-设计token漂移.md:73`、`docs/口径冻结-2026-11-24-15点后.md:14`）。
  - 包体积（F-05 / P-04）：APK 内置 ≤25MB 硬上限；按需下载资源不受此限（`docs/口径冻结-2026-11-24-15点后.md:15`）。
  - A8 帧率/时延：手机球面 55fps、桌面 120fps；地图 ≤2s；首载 ≤800ms；单帧预算 16ms（`docs/复审-三点后-规则层.md:139`；`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:172` `FRAME_BUDGET_MS=16L`；`globe/GlobeConfig.kt:125-129`）。
  - 既有配额：sandbox draw call ≤20（`sandbox/SandboxConfig.kt:38`）；globe draw call ≤15（`globe/GlobeConfig.kt:132`）；光柱粒子 ≤96（`SandboxConfig.kt:29`）；标签 1 张 atlas（`SandboxConfig.kt:35`）；内存栅格 LRU 上限 2 份（`crossing/terrain/HeightMapRasterCache.kt:18` `CACHE_CAPACITY=2`）。
- 实测锚点（原型验证稿，静态外推、未 profiler）：单园 27.26KB（512² + 8 栋体块，无覆盖带/atlas，`研究-名著沙盘-资产原型验证.md:86`）；6B/顶点（`:67`）；512² 单园内存峰值 ≈2.50MiB（`:92`）；1024² 大观园静态估 ≈8.6MiB（`研究-名著沙盘-渲染与资产链.md:142`）。

---

## 1. 预算表（每项 目标值 / 告警值 / 打回值 三档）

档位语义：**目标值**＝真机应稳定落在其内；**告警值**＝进入挂账观察、登记优化项，不立刻打回；**打回值**＝验收 FAIL。所有真机阈值为初值，待荣耀 WIN 真机校准后回填本表。

| 编号 | 预算项 | 目标值（PASS） | 告警值（挂账观察） | 打回值（FAIL） | 依据 / 口径 |
|---|---|---|---|---|---|
| B1 | 进园冷开耗时（首载：清单校验 → 高度图解码 → 体块表解析 → 覆盖带/atlas 解码 → 首帧装配上屏） | ≤800ms（P95） | 800–2000ms | >2000ms | 首载 ≤800ms（`GlobeConfig.kt:129` `FIRST_LOAD_MS=800`）；地图 ≤2s 红线（`复审-三点后-规则层.md:139`）。**待真机校准** |
| B2 | 进园热开耗时（本会话缓存命中、二次及以后进同一园） | ≤300ms（P95，初值） | 300–600ms | >600ms | 初值 + 待真机校准；无上游直接口径，按缓存命中免解码留余量推 |
| B3 | 稳定帧率 / 帧时（连续交互轨迹，P95 帧时） | P95 ≤16ms（60fps 档） | 16–18ms（18ms≈55.6fps，对齐手机 55fps 目标） | P95 >18ms，或 60 帧内 >3 帧 >16ms | `ComponentPalette.kt:172` `FRAME_BUDGET_MS=16L`；`GlobeConfig.kt:125` `TARGET_FPS_MOBILE=55`；降层触发对齐星空 §十三.4「连续 3 帧 >16ms」。二档：16ms＝60fps 严档，18ms＝55fps 放宽档 |
| B4 | 单园常驻内存增量（进园稳态、解码/下载结束后，相对进园前基线的 PSS 增量） | ≤10MiB/园 | 10–15MiB | >15MiB，或进程总 PSS 落入 >120MB 打回档 | 原型 2.50MiB@512²（原型验证 `:92`）、静态估 8.6MiB@1024²（渲染链 `:142`），上沿留余量；总盘三档 `切片-21-架构层.md:27`。**未 profiler，待真机** |
| B5 | 单园峰值内存增量（解码双份共存窗口：bitmap ARGB_8888 与灰度 IntArray 短暂共存后 bitmap recycle） | ≤12MiB | 12–18MiB | >18MiB，或进程 PSS >120MB | 解码共存口径 `sandbox/DemTerrainLoader.kt:94-99`；1024² 双份 ≈8MiB（渲染链 `:107`）。**待真机 PSS 峰值复核** |
| B6 | 单园下载体积（高度图 + ≤60 体块 + 覆盖带 + 标签 atlas + 主题 spec 引用） | ≤0.6MB | 0.6–1.0MB | >1.0MB | 渲染链 `:170` 区间 0.1–0.6MB；实测 27.26KB/园（原型验证 `:86`）落区间下沿。按需下载，不计入内置 25MB |
| B7 | 单书下载体积（2–4 园合计） | ≤2.0MB | 2.0–3.0MB | >3.0MB | 渲染链 `:170` 单书 0.3–2.0MB；按需下载 |
| B8 | 磁盘缓存上限（按需园包落盘 LRU，不含内存栅格槽） | ≤6 份园包（≈3.6MB，按单园 0.6MB 上沿） | 6–10 份 | >10 份，或在低存设备上挤占系统缓存 | 内存栅格槽另走既有 LRU 2 份（`HeightMapRasterCache.kt:18`）；磁盘槽位上限为初值，**待真机存储档位校准** |
| B9 | 冷启动内置增量（首装内置：四书种子矢量表 + 每书 1 张 512² 2D 骨架兜底图） | 磁盘 ≤0.5MB；常驻 <2MiB | 磁盘 0.5–1.0MB；常驻 2–4MiB | 磁盘 >1.0MB 内置（争 F-05 ≤25MB 额度）；常驻 >4MiB | 渲染链 `:169` 首装增量 0.1–0.5MB、常驻 <2MiB；内置红线 `口径冻结:15` |
| B10 | 整场景 draw call 上限 | ≤20 | 20–24 | >24 | sandbox 既有 `SandboxConfig.kt:38` `MAX_DRAW_CALLS=20`；核算口径 `SandboxScene.kt:100-113` |

补充约束（不单独成档，随上表生效）：
- 内存增量必须放进进程总盘判：本域单园增量达标 ≠ 进程达标；最终以进程 PSS 三档（100 / 120MB）收口。
- 体积只约束盘上字节；内存口径以真机 PSS 为准，磁盘压缩比 0.05–0.123 B/px 取自现役单样本（原型验证 `:55`），打包时以实包字节回填校正。
- 任何一档告警/打回都不许以留白/空白屏兜底；内存或帧压超支时按 §3 阶梯逐级减面/砍远景/关粒子，不靠减粒子数绕内存门禁（对齐渲染链 §7、B8 口径、星空 §十三.8）。

---

## 2. bench 设计（可机械判）

### 2.1 落点与共性口径（对齐既有先例）

- **CI 可跑的只有纯 JVM 子集**：场景装配、顶点表解析、高程采样、命中判点、配额/draw call 核算。Canvas 光栅、atlas 批绘、合成上屏、整帧帧时、PSS 内存、dispose 回落不在 CI 覆盖范围（对齐 `globe/astro/bench/SkyBenchTest.kt:20-26` 覆盖口径声明）。
- 测试落点：并入既有 `app/src/test/java/io/legado/app/ui/map/sandbox/bench/` 测试集，**不新建 CI job**（对齐星空 §十四 bench 段理由：B13 慢环节 + 红率；重负载用例打 `@Category(SlowBenchTest::class)`，分类定义见 `SlowBenchTest.kt:22`）。
- 计时范式：warmup 预热 JIT/缓存 → 多轮采样取**中位数**（抗单轮毛刺，`SkyBenchTest.kt` `median()` 先例）；阈值登记为 companion 常量；断言消息带实测值；`[BENCH]` 日志打回路数/总时/均值（对齐 `SandboxBenchTest.kt:32-45`）。
- CI 放宽口径：共享 CI runner 是超卖虚拟核 + 冷 JVM，纯 CPU 子集预算可放宽 4× 作「无数量级退化」卡口；设备口径阈值不放宽，真机复测仍按设备线判（对齐 `CrossingBenchTest.kt` A* 段注释）。**CI 绿 ≠ 真机达标**。

### 2.2 bench 清单（5 个主 bench + 1 个 CI 卡口）

#### Bench-1 进园冷开耗时

- **测什么函数/场景**：园包装载链——清单 JSON 校验 → 高度图解码 → `BPR1` 体块顶点表解析 → 覆盖带/atlas 解码 → 首帧场景装配。拆两段：
  - CI 子集：场景装配 + 顶点表解析 + 高程采样（不碰 BitmapFactory/上屏）。
  - 真机整链：含解码 bitmap 与首帧上屏。
- **采样次数**：CI 子集 warmup 20 轮、measure 100 轮取中位数；真机冷开 ≥10 次，取 P95（每次进园前清后台进程，保证冷态）。
- **阈值**：CI 纯 CPU 装配 ≤4ms（`ComponentPalette.kt:173` `MODEL_BUDGET_MS=4L`；CI 抖动放宽 4× 即 ≤16ms 卡口）；真机整链 ≤800ms 目标、>2000ms 打回（B1）。
- **PASS/FAIL**：CI 中位数 < 放宽线 → PASS；真机 P95 ≤800ms PASS，800–2000ms 告警挂账，>2000ms FAIL。
- **跑在哪**：纯 CPU 子集 → CI bench；解码/上屏/冷开整链 → **真机后置**（未验证）。

#### Bench-2 连续拖动 60 帧的 P95 帧时

- **测什么函数/场景**：单指拖动旋转 60 帧连续轨迹（手势映射 `SandboxScreen.kt:58-70`；旋转态机 `CameraRig.kt:31-35`）。逐帧记帧时。
- **采样次数**：真机 ≥5 趟 × 60 帧，汇总全部样本算 P95；每趟之间停顿 ≥1s 避免惯性残留。CI 子集：拖动姿态插值 + 可见性裁剪重算，warmup 100、measure 1000。
- **阈值**：真机 P95 ≤16ms 目标；16–18ms 告警；>18ms FAIL。CI 子集 ≤4ms 模型预算（放宽 4× 卡口）。
- **PASS/FAIL**：P95 ≤16ms PASS；16 < P95 ≤18 告警；P95 >18，或 60 帧内 >3 帧 >16ms → FAIL 并触发第 3 节降级阶梯。
- **跑在哪**：整帧帧时 → **只能真机**（沙箱无帧循环/Skia）；轨迹重算子集 → CI bench。

#### Bench-3 双指缩放进出各一次的最差帧

- **测什么函数/场景**：双指捏合从远距（560 单位）缩到近距（90 单位）一次，再从近缩回远一次（缩放 `CameraRig.kt:38-44`；距离钳制 `:40-43`，常量 `SandboxConfig.kt:103`/`:106`）。记录缩放过程逐帧帧时，取最差帧（max）。
- **采样次数**：真机 ≥10 次完整往返；CI 子集测缩放态下可见集重算 + 合批核算，warmup 100、measure 1000。
- **阈值**：真机最差帧 ≤24ms（对齐星空双视角切换峰值 <24ms，§十四.15）；24–32ms 告警；>32ms FAIL。CI 子集 ≤4ms。
- **PASS/FAIL**：max ≤24ms PASS；24 < max ≤32 告警；max >32 FAIL。
- **跑在哪**：缩放整帧 → **只能真机**；可见集重算子集 → CI bench。

#### Bench-4 单园常驻内存增量

- **测什么函数/场景**：进园稳态（首帧渲染完成、下载/解码结束、无在途 GC）后采进程 PSS，减去进园前基线。
- **采样次数**：真机 ≥5 次独立进园，每次稳态采样，取增量中位数；记录 bitmap 总数/像素数旁证。
- **阈值**：增量 ≤10MiB 目标；10–15MiB 告警；>15MiB FAIL；进程总 PSS 同步判三档：≤100MB 过、100–120MB 挂账、>120MB 打回（B4）。
- **PASS/FAIL**：中位增量 ≤10MiB 且总 PSS ≤100MB PASS；增量 10–15MiB 或总 PSS 100–120MB 告警挂账；增量 >15MiB 或总 PSS >120MB FAIL。
- **跑在哪**：**只能真机**（PSS/堆/bitmap 计数）。

#### Bench-5 退园后资源释放（dispose 后内存回落比例）

- **测什么函数/场景**：进园稳态采样 → 退园/切书 → 等待 ≥1 次 GC（可 `am send-trim-memory` 触发）→ 再采 PSS；核对栅格 IntArray、体块表、atlas bitmap 是否 recycle/退订。
- **采样次数**：≥5 轮「进园—退园」循环；每轮记录退园后残留增量。
- **阈值**：回落比例 =（退园后 PSS − 进园前基线）/（进园稳态增量）。残留 ≤20%（即回落 ≥80%）目标；残留 20–40% 告警；>40% FAIL。位图/栅格计数应回到进园前水平。
- **PASS/FAIL**：残留 ≤20% 且无未 recycle 句柄 PASS；20–40% 告警挂账；>40% 或仍挂着 atlas/栅格 bitmap 句柄 FAIL。回收口径先例：bitmap recycle `DemTerrainLoader.kt:96`；订阅退订 `SandboxScreen.kt:204-208`；低内存清缓存 `DemTerrainLoader.kt:117-135`。
- **跑在哪**：**只能真机**（Profiler 堆/bitmap 计数 + 回调核对）。

#### Bench-6（CI 卡口）体块顶点表解析 + 批量高程采样

- **测什么函数/场景**：`BPR1` 二进制顶点表解析（头 16B + 每栋 32B + 6B/顶点）批量回读；`heightAt` 双线性采样批量调用。
- **采样次数**：warmup 200、measure 5000，取均值（对齐 `SandboxBenchTest.kt:32-45`）。
- **阈值**：解析 ≤1ms/园；采样 ≤1ms/千次（初值，待真机校准）。
- **PASS/FAIL**：均值超阈值 FAIL；断言消息带实测均值。
- **跑在哪**：CI bench（纯 JVM，离线样例取自 `docs/研究-名著沙盘-样例/`）。

### 2.3 bench 与红线对照

- 进园耗时 B1/B2 → Bench-1；帧时 B3 → Bench-2/3；内存 B4/B5 → Bench-4/5；体积 B6/B7/B9 为静态包体核对（脚本算字节数，不跑运行时）；B8 缓存槽位随真机存储复测；B10 draw call 由 CI 配额核算断言（对齐 `SandboxScene.kt:100-113` `estimateDrawCalls()`/`overDrawCallBudget()`）。

---

## 3. 降级阶梯（顺序写死，不可调换）

### 3.1 总闸与不变量

- **触发总闸**：连续 3 帧 >16ms（`FRAME_BUDGET_MS`，对齐星空 §十三.4），或 `onTrimMemory` 达到 `TRIM_MEMORY_MODERATE` 及以上。
- **不变量**：任何降级档都**不改布局、不改选中态、不跳视角**（对齐星空 §十三.4「不改布局与选中态」）；逐级可画，最低档仍有点位/标签可点，不出空白屏（对齐渲染链 §4.3 三档链）。
- **两套状态机正交**：本阶梯是**帧率/性能档**；离线素材就位档（FULL_TEXTURES / CACHED_MIX / PROCEDURAL_ONLY）是另一套，见第 4 节。素材缺档走离线兜底链，帧率超支走本阶梯，互不覆盖。

### 3.2 档位顺序（L0 → L5，写死）

| 档位 | 名称 | 触发条件 | 帧时收益估算（静态推演，未真机验） | 用户可见变化 |
|---|---|---|---|---|
| L0 | 全量 FULL | 起始档；帧时 ≤16ms | — | 全量体块（≤60 栋、24–32 顶点/栋）+ 覆盖带 + 植被/点缀粒子 + 全精度高度图 + atlas |
| L1 | 体块减面 PRISM_LOW | L0 下连续 3 帧 >16ms | 体块顶点按约 1/3 削减（檐口分层并入侧立面），三角片填充与逐顶点处理下降；**收益 ms 数未真机验证** | 建筑檐口/分层细节简化，顶面轮廓与位置不变 |
| L2 | 关远景建筑 DISTANT_OFF | L1 后再连续 3 帧 >16ms | 视距外（雾距 260 单位外，`SandboxConfig.kt:95`）体块不进绘制列表，只留近景；剔除 CPU 与填充双降 | 远处建筑退为地面标记点，近景与选中态不变 |
| L3 | 关植被/粒子 PARTICLE_OFF | L2 后再连续 3 帧 >16ms | 植被点缀 + 金粉/辉光粒子全关；逐帧粒子更新与批绘开销归零（粒子削减路径先例 `SandboxScene.kt:58-66`，配额 `SandboxConfig.kt:29`） | 无金粉/植被点缀，地表只剩基色 + 轮廓描边 |
| L4 | 高度图降采样 RASTER_LOW | L3 后再连续 3 帧 >16ms | 高度图栅格降一档（1024²→512² 或 512²→256²，采样步长翻倍），解码驻留与双线性采样点数下降；覆盖带同步简化 | 地形台地边缘变柔，隆起细节变粗 |
| L5 | 切 2D 静态平面图 FLAT_2D | L4 后仍连续 3 帧 >16ms，或内存回调达 BACKGROUND / LOW_MEMORY | 撤 3D 隆起与体块，退内置 2D 骨架示意 PNG + 种子点/线/标签（对齐渲染链 §4.3 第 3 档、`TerrainElevation.Flat` 基准面 `TerrainElevation.kt:19-21`）；帧压力只剩 2D 路径填充 | 无隆起、无体块，正交平面骨架图；点位/标签仍在、仍可点选 |

### 3.3 恢复条件与防抖（仓内现无帧率升降档实现，本节为新增设计）

- **回升门槛（三条同时满足）**：
  1. 连续 30 帧（≈0.5s@60fps，初值待真机校准）帧时 ≤12ms（目标线 16ms 的 75%，留防抖余量，避免贴着阈值来回跳档）；
  2. 期间无高频缩放手势（缩放态不判回升，避免交互抖动误触发）；
  3. 距上次降档 ≥2s 冷却（冷却先例：星空金字塔失败冷却 30s，`SkyInputHandler.kt:144-146`；帧率档冷却取 2s，防档位抖动风暴，初值待真机校准）。
- **回升速率**：一次只回升一级；回升后若再次连续 3 帧 >16ms，立即回降一级并重新计入冷却。
- **内存驱动降档不自动回升**：因 `onTrimMemory`/LOW_MEMORY 进入的档位，不随帧时好转自动抬回；直到下次进园或进程回前台、内存回调解除后，再按 L0 重新评估。
- **防抖计数口径**：降档立即生效（不等满窗口）；回升必须满窗口达标，方向不对称——先保流畅，再谈恢复细节。

---

## 4. 降级域隔离（名著域独立算档，禁止跨域混算）

### 4.1 既有先例与踩坑证据（文件:行）

- 分域算档已落地：`OfflineFallback.degradation(domain: FallbackDomain)` 只在本域种类集合内归纳三档（`globe/offline/OfflineFallback.kt:54-55`）；分域解析 `resolveAll(domain)` 按 `it.domain == domain` 过滤（`:50-51`）；纯档位归纳 `levelFor`（`:61-69`，域内种类集为空时宁降 PROCEDURAL_ONLY，不返空真 FULL）。
- 域枚举现状：`FallbackDomain { EARTH, SKY }`（`globe/offline/FallbackDomain.kt:10-16`）；每个素材种类挂 `domain` 字段（`TextureKind.kt:15`）。
- **误判坑证据**：`FallbackDomain.kt:6-8` 注释逐字——「旧聚合口径把 12 个种类混在同一个集合里算三档，星空瓦片缺失会把地球纹理误判成程序化档；分域后地球 / 星空各按本域种类集合独立算……一域缺档不再拉低另一域」。旧全量无参口径 `resolveAll()` 仍留作自检视图（`OfflineFallback.kt:47`），降级判定不得再走它。
- 星空规格同条：§十三.8「`OfflineFallback.degradation()` 现按 `TextureKind.entries` 全量算；不拆域则星空瓦片缺失会把地球纹理误判成程序化档。必须拆『地球域/星空域』两套算档」。

### 4.2 本域隔离要求

1. **新增独立域**：`FallbackDomain` 扩一项 `CLASSICS`（名著域）；名著园包各资源种类（高度图 / 体块表 / 覆盖带 / 标签 atlas / 植被点缀）一律挂 `CLASSICS`，禁止挂进 EARTH / SKY 集合混算。
2. **帧率档独立判定**：本域帧率档位枚举（见 4.3）只读本域帧时与内存输入；地球掉帧不降名著档，星空掉帧不降名著档，反之亦然。复用既有 `degradation(domain)` 分域函数，但域名传 `CLASSICS`，不许调用无参全量口径。
3. **素材档与性能档正交**：素材离线三档（FULL_TEXTURES / CACHED_MIX / PROCEDURAL_ONLY，`OfflineFallback.kt:75-83`）回答「资源就位没有」；GardenTier L0–L5 回答「帧扛不扛得住」。两者各自独立记录、独立展示，渲染层按两者组合选 pass。

### 4.3 档位枚举建议与判定输入字段

- **离线素材档**：复用既有 `DegradationLevel`（不新造枚举），按 `CLASSICS` 域独立算。
- **帧率性能档**（新枚举，建议命名 `GardenTier`，与 `DegradationLevel` 平行）：
  `L0_FULL / L1_PRISM_LOW / L2_DISTANT_OFF / L3_PARTICLE_OFF / L4_RASTER_LOW / L5_FLAT_2D`（对应 §3.2）。
- **判定输入字段**（本域控制器快照）：
  - `gardenId: String`（当前园，缓存键/域内隔离键）；
  - `frameTimesMs: List<Double>`（近 N 帧帧时，N 取 30，供 P95/连续超支窗口判定）；
  - `currentTier: GardenTier`；
  - `trimMemoryLevel: Int`（`ComponentCallbacks2` 回调等级）；
  - `online: Boolean`；
  - 子资源就位状态：`heightmap / prism / cover / atlas / foliage` 各自 `AssetStatus`；
  - `lastDowngradeAtMs: Long`（冷却计时用，对齐 §3.3）。
- **扫描约束**：枚举扩项会触发 `when` 穷尽与消费方扫描（对齐星空 §十三.9）；落地提交前全仓扫 `GardenTier` / `CLASSICS` 的 `when` 分支与测试编译锁。

---

## 5. 测量与回归

### 5.1 进 CI 基线（纯 JVM，宿主/共享 CI 可跑）

| 项 | 口径 | 落点 |
|---|---|---|
| 场景装配 | ≤4ms 中位数（CI 放宽 4× 卡口） | `sandbox/bench/` 新 bench 类，对齐 `SandboxBenchTest.kt:47-61` |
| 体块顶点表解析 | ≤1ms/园（Bench-6） | 同上，离线样例读 `docs/研究-名著沙盘-样例/` |
| 高程批量采样 / 命中判点 | 采样 ≤1ms/千次；判点 ≤0.5ms（对齐 `SandboxBenchTest.kt:63-79`） | 同上 |
| 配额 / draw call 核算 | ≤1ms；`estimateDrawCalls()` ≤20 断言（`SandboxScene.kt:100-113`、`SandboxConfig.kt:38`） | 同上 |
| 分域算档单测 | 名著域缺档不拉低 EARTH/SKY；他域缺档不拉低 CLASSICS；域内空集回落 PROCEDURAL_ONLY（对齐 `OfflineFallback.kt:61-69`） | `offline/` 对等测试类 |

CI 只承担「纯 CPU 路径无数量级退化」的把门作用；CI 绿不替代真机帧耗/内存结论（对齐 `CrossingBenchTest.kt` A* 段、`SkyBenchTest.kt:20-26`）。

### 5.2 只能真机（不进 CI 门禁，进后置验收清单）

- 整帧帧时 P50/P95/Max、拖动与缩放最差帧、Janky 帧占比；
- PSS 常驻/峰值、堆回落比例、bitmap 总数与像素、GC 次数与暂停；
- 高度图/atlas 解码分段耗时、首帧上屏耗时；
- 磁盘缓存槽位 LRU 逐出行为、低存设备缓存上限；
- 降级阶梯各级触发/回升的实际帧时收益与档位切换平滑度。

### 5.3 「未验证」项验证方法清单

- **设备**：荣耀 WIN（用户语境 win＝荣耀 WIN 手机，与电脑无关）；可另选一档中端机对照。
- **工具**：Android Studio Profiler（CPU/内存轨迹）；Perfetto（帧时序）；`adb shell dumpsys gfxinfo <pkg>`（帧直方图、掉帧计数）；`adb shell dumpsys meminfo <pkg>`（PSS/Heap/bitmap）；`adb shell am start -W`（冷启动耗时）。
- **看什么数**：PSS 常驻/峰值；帧时 P50/P95/Max；Janky 帧占比；GC 次数与暂停时长；bitmap 总数与像素；decode 分段耗时；退场后堆回落幅度。
- **方法**：冷启进园 ≥10 次取 P95；拖动 ≥5 趟、缩放 ≥10 趟往返；退园 dispose 后等 ≥1 次 GC（可 `am send-trim-memory` 触发）再采样；每项录屏 + 导出 trace/内存快照归档，回填第 1 节预算表初值。
- **未验证声明**：本单沙箱无 Android 运行时，§1 全部真机阈值、§3.2 帧时收益估算、Bench-2/3/4/5 结论均**未验证**；落地期必须按本节清单真机复测后，方可把「初值」改为「标定值」。

---

## 二阶三阶影响

- **直接效果**：名著沙盘有了三档预算表、5+1 条可机械判 bench、6 级写死降级阶梯、独立域算档口径；落地实现可照表填阈值、照 bench 写断言。
- **二阶影响**：
  - 离线缓存/状态机需从 globe 域抽出可被 `CLASSICS` 复用的泛型槽位；若复制一套配额/缓存上限，会出现「同一指标两套数字」（对齐渲染链 §6 二阶、D17 第 9 问两套 `SandboxConfig`/`GlobeConfig` 并存口径）。
  - 帧率档 `GardenTier` 是新增状态机，需挂进既有帧循环骨架；现状 sandbox 壳靠手势 `tick++` 重绘、无持续帧循环（D17 §1、`SandboxScreen.kt:53`/`:69`），持续动画与逐帧帧时采集需从 globe/replay 壳移植 `LaunchedEffect + withFrameNanos` 模式（D17 §8 三阶）。
  - 缓存键当前取资产路径常量（`DemTerrainLoader.kt:35`/`:73`/`:76`），多园共存需按园 id 做键；B8 磁盘槽位与既有内存 LRU 2 份（`HeightMapRasterCache.kt:18`）要分别复核，扩槽不得突破 100MB 内存线。
- **三阶影响**：
  - 性能档/素材档正交后，后续若接入第五部或新场景，复用同一套 GardenTier 阶梯与 CLASSICS 域口径即可，不再为每部私造降级规则；主题 spec 化（渲染链 §5.3）保证切书不改渲染分支，降级档位也不应按书名分支。
  - 软件光栅化栈日后若替换为 GL 栈，顶点表/spec 数据与本预算档位口径可不废，仅帧时收益数字需按新后端重标。

## 反例与边界

- **空数据 / 栅格退化**：高度解码失败回落 `TerrainElevation.Flat`，`heightAt` 恒 0.0（`TerrainElevation.kt:19-21`；`DemTerrainLoader.kt:108-114`）；空场景渲染 pass 跳过（`SandboxScene.kt:10`）。bench 须含空园/退化园样本，不得把兜底档的低开销误判成全量档达标，也不得让空样本 FAIL。
- **断网 / 资产半包**：已下载半包不入缓存，状态留 `PENDING_DOWNLOAD`，先画兜底层，联网回填（渲染链 §4.3；`AssetStatus`）。离线态 bench 跑兜底档口径，阈值与全量档分开记。
- **低端机帧率掉线**：阶梯 L1→L5 逐级可画；最低档 2D 平面骨架仍有点位/标签，不出空白态。内存紧张回调清栅格缓存（`DemTerrainLoader.kt:117-135`），体块表/atlas bitmap 同口径挂接回收。
- **极端规模（多园连片 / 超大栅格）**：单栅格超 2048 见方或超 4MP 先降采样；IHDR 超 8MP/8192 单维拒绝回落合成（B13 护栏口径，渲染链 §7）；超园界部分不加载，按视距分批入缓存。
- **GC / 调度噪声**：CI bench 取中位数或最优批次（`CrossingBenchTest.kt` A* 段）；真机取 P95，偶发毛刺不直接判 FAIL，须连续窗口（3 帧 / 30 帧）才触发降档或回升判定。
- **同名消歧失败 / 缺年份 / 点位查不到**：不出错画，只走种子矢量骨架（渲染链 §7）；bench 种子样本缺字段时按兜底路径断言，不崩。
- **假设本预算偏乐观**：软件光栅化 + 1.5–2k 顶点/园能否稳 55fps 未验证（渲染链 §9）；若真机首批 Bench-2/3 即打回，优先按 §3 阶梯逐级砍面/砍远景，而不是先放宽 B3 阈值。

## 认知成本

- 新增概念两层：`GardenTier`（帧率性能档，L0–L5）+ `CLASSICS` 离线域；素材三档 `DegradationLevel` 为既有概念复用，不新造。
- 接手者最先要分清的一件事：**「资源缺没缺」（素材档）与「帧扛不扛得住」（性能档）是两套正交状态**，混在一个枚举里会重蹈星空误判坑（§4.1）。
- 命名建议：帧率档统称 `GardenTier`，与 `DegradationLevel` 平行；域枚举 `CLASSICS` 挂 `FallbackDomain`；避免再起「建筑模型/3D 对象/画质档」等含混词。
- 接手者需读：本稿 §1 预算表、§3 阶梯、`OfflineFallback.kt` 分域段、`SandboxBenchTest.kt` 范式；渲染实现者不必读名著文本，只看档位枚举与判定输入字段。
- 待澄清风险：L1–L4 的具体减面比例/降采样档级属实现细节，本稿只给顺序与触发条件，ms 收益待真机标定后回填。

## 新发现问题

1. **仓内现无帧率降级 / 回升防抖实现，星空先例也只写了降层触发**：D17 §8 记 `GlobeActivity` 仅重写 `onResume`、无 `onPause/onStop` 停帧钩子，背景粒子静置未落地；星空 §十三.4 只规定「连续 3 帧 >16ms 即降层」，未写回升条件；本稿 §3.3 的回升防抖（30 帧 ≤12ms + 2s 冷却 + 单次一级）为新增设计，落地需新写控制器状态机。**处置状态**：登记交接给渲染实现单；本单文件域独占，未改码。
2. **bench 暂无生产壳可挂**：`SandboxScreenHost` / `ReplayScreenHost` 生产 0 调用（D17 新发现问题 1；渲染链 §10.1），真机 Bench-1/2/3/4/5 需等宿主 Activity/壳入口接线后才能跑端到端；CI 子集 bench 可先按模型层口径落地。**处置状态**：挂账，随壳层接线单一并验。
3. **内存栅格 LRU 2 份对多园切换偏紧，磁盘缓存槽位尚无定型**：既有内存槽 `CACHE_CAPACITY=2`（`HeightMapRasterCache.kt:18`）；B8 磁盘 6 份为初值。多园来回切换时逐出/回填频率需真机观测后定槽位，扩槽不得突破 100MB 内存线。**处置状态**：挂账，随 §5.3 真机测量回填。
4. **DEM 量程/夸张系数为山脉口径套园林小场景**（原型验证 §10.1 已记）：`DEM_MAX_METERS=7000.0`、`VERTICAL_EXAGGERATION=0.009`（`DemTerrainElevation.kt:75`/`:78`）；园林台地隆起是否沿用同一倍率影响 L4 降采样后的视觉余量。**处置状态**：登记交接给渲染实现单复核；本单不改码。
