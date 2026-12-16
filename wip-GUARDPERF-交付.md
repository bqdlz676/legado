# wip/GUARDPERF 性能硬上限防回归守卫 · 交付报告

- 工作树：`scratch/wt-guardperf`（分支 `wip/GUARDPERF`，基线 `wip/WAVEBASE`）
- 起点 HEAD：`43ebc9abd8c7e6710a385e81419e880786f89b12`
- 新增守卫测试：`app/src/test/java/io/legado/app/ui2/perf/PerformanceCeilingGuardTest.kt`
- 约束执行：未本地编译（不跑 gradlew/gradle/javac/kotlinc）；测试未在本机执行，结果以云端 CI 为准；只加测试文件，未改产品代码值。

## 一、规格逐字引用（回源切片:行号）

### 切片-08-性能红线.md
- L9：「翻页掉帧 | 预加载下一页排版数据，翻页前已经在内存里 | 翻页全程 16ms/帧」
- L10：「滚动气泡重绘 | 气泡按页面缓存 bitmap，滚动时贴图不重排 | 滚动 60fps 不抖动」
- L11：「竖排文字测量 | 首次分页后把每列每字的 x/y 缓存到 sparse array | 重排速度 ×3」
- L12：「章节切换白屏 | 预载前后各一章的排版缓存 | 章节切换 0 白屏」
- L19：「zh_ci.txt (15.6MB) | HashMap<String,String> 28万 Entry | 紧凑 byte[] 数组，二分查找 | 内存 15MB→3MB，首查 ≤50ms」
- L20：「char_dict.txt (1.7MB) | 同上 | Java 原生 SparseArray 按 Unicode 码点索引 | 查一个字 O(log n)」
- L21：「allusion.txt (5.5MB) | 全量 HashMap + 首字分桶 | 首两字索引，桶数 ×30 | 扫描一页 ≤80ms」
- L22：「person.txt (CBDB 8.9万) | readText() 一次性全读 | BufferedReader.useLines 逐行流式 + SQLite | 加载内存 12MB→2MB」
- L23：「person_terms.txt (3万) | ArrayList + indexOf 全扫 | 首字分桶 + 排序，跟 allusion 同策略 | 匹配 ≤5ms」
- L31：「22 个独立 Canvas 纹理 | 合并到 1 张 atlas，所有标签一张纹理 | draw call 22→1」
- L34：「低端机掉帧 | 检测 hardwareConcurrency < 4 → 粒子减半、阴影关、fog 距离缩 | 50fps 保底」
- L41：「每个页面 new WebView，打开 4s 白屏 | 在 Application 启动后 2s 后台预热 3 个 WebView 入池」
- L43：「池大小上限 3，超出才 new」
- L50：「Application.onCreate | 串行加载所有字典 | 字典加载→协程并行 + 只加载索引（正文延迟读） | 冷启 ≤1.2s」
- L52：「字体加载 | 完整 Noto Serif SC 5MB | unicode-range 分片，首屏 2500 字 ≤200KB | 首屏渲染 <400ms」
- L59：「四大词表 | 全量驻留 ~40MB | 紧凑二进制化 → 15MB | 省 25MB」
- L62：「阅读缓存 | 无上限 | 只保留前后各 3 章排版缓存，其余释放 | 峰值 ≤60MB」
- L78：「首触气泡 | ~500ms | ≤50ms」
- L79：「翻页掉帧 | 偶尔 40fps | 稳定 58-60fps」
- L80：「词典内存 | ~40MB | ≤15MB」
- L81：「3D draw call | 22 | ≤5」
- L82：「WebView 首次打开 | 4s | ≤800ms」
- L83：「冷启动→书架 | ~3s | ≤1.2s」

### 切片-04-组件系统.md（性能预算表）
- L24：「启动 → 看到书架 | ≤1.8s」
- L25：「首触气泡 | ≤300ms（冷）/ ≤80ms（热）」
- L26：「翻页 | ≤16ms/frame（不掉帧）」
- L27：「地图页进 | ≤2s 地形渲染完成」
- L28：「内存峰值 | ≤180MB（含 WebView）」（注：冲突 9 已废止，见下「作废口径」）
- L29：「字体子集大小 | ≤200KB 首屏」
- L30：「字典加载内存 | ≤15MB（4 表总和）」

### 切片-21-架构层.md
- L2：「包体积 ≤25MB / 内存 ≤100MB 三档」
- L27：「内存 · 三档判定 | 双引擎峰值内存：≤100MB 过；100–120MB 注「待优化」并登记优化项；>120MB 打回。取代旧 ≤180MB 红线（F-04、冲突 9）」
- L36：「WebView 池 max3 | 画板/帮助等 WebView 场景池化，上限 3 个实例；池满按 LRU 回收」

### 切片-03-设计token与四层框架.md（粒子 / 帧率表）
- L323：「启动页 | 墨滴坠落 + 金粉粒子 | 60 | 55fps」
- L324：「阅读页背景 | 水墨氛围粒子（极淡，不高于 #000 8%） | 40 | 保持 60fps，否则降级到静态」
- L325：「地图 3D 地形 | 高程地形 + 光柱 + 粒子上升 + 冲击环 | 200 | 45fps」
- L326：「纪年金环 | 环形粒子 + 流动数字粒子 | 80 | 55fps」
- L329：「低端机检测：navigator.hardwareConcurrency < 4 或 Android ≤ 8 → 粒子数减半、地形降精度、冲击环跳过」

### 切片-01-启动动画.md
- L86：「Three.js 粒子：≤ 140 粒（墨 50 + 金 80）」
- L87：「帧率底线：55fps」
- L88：「总时长：固定 2.8s」

### 切片-06-3D沙盘.md（性能硬上限）
- L81：「势力多边形 | ≤ 12 个同时渲染」
- L82：「都城光柱 | ≤ 8 根，其余降级亮点」
- L83：「光柱粒子 | 每柱 ≤ 12 粒 × 8 柱 = 96 粒」
- L84：「河流管 | ≤ 8 条同时可见」
- L85：「城池标签 | 1 张 atlas 纹理合全部」
- L88：「draw call | ≤ 20」

### 切片-19-3D地球仪细节.md（性能表）
- L66：「球面段数（远距） | 128×128」
- L68：「云层壳段数 | 64×64（不需要高精度）」
- L69：「大气 shader | fragment shader ≤ 20 行 GLSL」
- L70：「ocean shader | fragment shader ≤ 15 行 GLSL」
- L71：「draw call | ≤ 15」
- L72：「frame | 55fps」
- L73：「启动加载 | Blue Marble 2K 缓存本地，首次打开 ≤ 800ms」

### 切片-14-字体系统.md
- L7：「CJK subset：unicode-range 分片，正文常用 2500 字首屏子集 ≤ 200KB。」

### 切片-02-气泡协议.md
- L21：「冷启动后第一次点字，气泡 ≤ 300ms（含加载）；之后 ≤ 80ms。」

## 二、红线对照表（规格值 / 实现 file:line / 一致性）

### A. 已挂守卫 · 一致（29 条）

| # | 规格红线（切片:行） | 规格值 | 实现常量（file:line） | 实现值 | 判定 |
|---|---|---|---|---|---|
| 1 | 切片08:9 翻页帧预算 | 16ms/帧 | core/.../compute/LayoutPipelineDirector.kt:55 `PAGE_REFRESH_BUDGET_MS` | 16L | 一致 |
| 2 | 切片08:9 翻页帧预算 | 16ms/帧 | app/.../ink/InkTokens.kt:273 `FRAME_BUDGET_MS` | 16.0 | 一致 |
| 3 | 切片08:9 翻页帧预算 | 16ms/帧 | app/.../chrono/ChronoTokens.kt:85 `FRAME_BUDGET_MS` | 16f | 一致 |
| 4 | 切片21:27 内存过档线 | ≤100MB | core/.../memory/MemoryGate.kt:58 `PASS_LIMIT_MB` | 100.0 | 一致 |
| 5 | 切片21:27 内存打回线 | >120MB | core/.../memory/MemoryGate.kt:61 `REJECT_LIMIT_MB` | 120.0 | 一致 |
| 6 | 切片21:27 内存过档线 | 100MB | app/.../ink/InkTokens.kt:285 `MEMORY_PEAK_PASS_MB` | 100.0 | 一致 |
| 7 | 切片21:27 内存打回线 | 120MB | app/.../ink/InkTokens.kt:285 `MEMORY_PEAK_WARN_MB` | 120.0 | 一致 |
| 8 | 切片21:27 进程峰值 | ≤100MB | app/.../perf/MemoryProbe.kt:27 `PROCESS_PEAK_LIMIT_MB` | 100 | 一致 |
| 9 | 切片08:62 阅读缓存峰值 | ≤60MB | app/.../perf/MemoryProbe.kt:24 `READING_CACHE_LIMIT_MB` | 60 | 一致 |
| 10 | 切片21:2 内置资源 | ≤25MB | app/.../perf/MemoryProbe.kt:30 `BUILTIN_ASSETS_LIMIT_MB` | 25 | 一致 |
| 11 | 切片08:62 章节缓存半径 | 前后各 3 章 | core/.../compute/LayoutPipelineDirector.kt:61 `CACHE_NEIGHBOR_CHAPTERS` | 3 | 一致 |
| 12 | 切片08:62 章节缓存半径 | 前后各 3 章 | app/.../ink/InkTokens.kt:291 `CHAPTER_CACHE_RADIUS` | 3 | 一致 |
| 13 | 切片08:12 预取邻居章 | 前后各 1 章 | core/.../compute/LayoutPipelineDirector.kt:58 `PREFETCH_NEIGHBOR_CHAPTERS` | 1 | 一致 |
| 14 | 切片08:11 重排加速 | ×3 | core/.../compute/LayoutPipelineDirector.kt:65 `REFLOW_SPEEDUP_FACTOR` | 3 | 一致 |
| 15 | 切片03:326 金环粒子 | 80 粒 | app/.../chrono/ChronoTokens.kt:82 `PARTICLE_CAP` | 80 | 一致 |
| 16 | 切片03:326 金环帧率 | 55fps | app/.../chrono/ChronoTokens.kt:83 `FPS_FLOOR` | 55 | 一致 |
| 17 | 切片19:72 手机端帧率 | 55fps | app/.../globe/GlobeConfig.kt:125 `TARGET_FPS_MOBILE` | 55 | 一致 |
| 18 | 切片08:10 默认目标帧率 | 60fps | core/.../render/RenderBudgetContract.kt:111 `Contract.DEFAULT_TARGET_FPS` | 60 | 一致 |
| 19 | 切片08:34 降级粒子减半 | 0.50 | core/.../render/RenderBudgetContract.kt:135 `Contract.L2_PARTICLE_RATIO` | 0.50 | 一致 |
| 20 | 切片02:21 气泡冷启 | ≤300ms | core/.../bubble/BubbleContent.kt:37 `BubbleTimeBudget.COLD_START_MS` | 300 | 一致 |
| 21 | 切片02:21 气泡热路径 | ≤80ms | core/.../bubble/BubbleContent.kt:40 `BubbleTimeBudget.WARM_PATH_MS` | 80 | 一致 |
| 22 | 切片02:21 气泡热路径 | ≤80ms | app/.../ink/InkTokens.kt:276 `BUBBLE_HOT_BUDGET_MS` | 80.0 | 一致 |
| 23 | 切片08:43 / 切片21:36 WebView 池 | 上限 3 | app/.../webView/WebViewPool.kt:40 `CACHED_WEB_VIEW_MAX_NUM` | 3 | 一致 |
| 24 | 切片08:52 字体子集 | ≤200KB | app/.../ink/InkTokens.kt:288 `FONT_SUBSET_MAX_KB` | 200.0 | 一致 |
| 25 | 切片14:7 字体子集 | ≤200KB | app/.../font/FontRole.kt:138 `BODY_SUBSET_BUDGET_BYTES` | 200×1024 | 一致 |
| 26 | 切片14:7 子集常用字 | 2500 字 | app/.../font/FontRole.kt:141 `BODY_SUBSET_COMMON_CHARS` | 2500 | 一致 |
| 27 | 切片19:68 云层段数 | 64×64 | app/.../globe/GlobeConfig.kt:57 `CLOUD_SEGMENTS` | 64 | 一致 |
| 28 | 切片19:66 远距球面 | 128×128 | app/.../globe/mesh/LodLevel.kt:20 `LOD0.segments/rings` | 128/128 | 一致 |
| 29 | 切片19:71 地球仪 draw call | ≤15 | app/.../globe/GlobeConfig.kt:132 `MAX_DRAW_CALLS` | 15 | 一致 |

### B. 偏差（实现存在，值 / 口径与规格不一致，4 条）

| # | 规格红线（切片:行） | 规格值 | 实现（file:line） | 实现值 | 偏差说明 |
|---|---|---|---|---|---|
| B1 | 切片08:81 3D draw call | ≤5 | GlobeConfig.kt:132 `MAX_DRAW_CALLS`=15；LodLevel.kt:20-22 `maxDrawCalls`=10/14/18 | 15 / 10·14·18 | 实现口径对齐切片19:71 ≤15，与切片08:81 ≤5 不一致；与摸排报告「≤10/≤18 与规格 ≤5 不一致」判断相符。留人裁：以 ≤5 收紧还是以 ≤15 为准。 |
| B2 | 切片19:71 地球仪 draw call | ≤15 | LodLevel.kt:22 `LOD2.maxDrawCalls`=18 | 18 | 字段级 18 > 15；运行时 `DrawBudget.limit()=minOf(lod.maxDrawCalls, 15)`（DrawBudget.kt:24）钳到 15，字段值本身未对齐。 |
| B3 | 切片08:50/83 冷启→书架 | ≤1.2s | InkTokens.kt:282 `COLD_START_TO_BOOKSHELF_MS`=1800.0 | 1.8s | 实现 1.8s 对齐切片04:24 ≤1.8s；切片08:50/83 ≤1.2s 与切片04:24 ≤1.8s 规格内部口径冲突，待裁决，当前实现取 1.8s。 |
| B4 | 切片08:34 粒子减半 | 0.5（减半） | PerfTierParams.kt:43 `PARTICLE_SCALE_MID`=0.6 | 0.6 | MID 档取 0.6 未减半；L2 档 `RenderBudgetContract.L2_PARTICLE_RATIO`=0.50 对齐减半。0.6 为工程折中，留口径复核。 |

### C. 散落字面量（无共享常量，1 条）

| # | 规格红线（切片:行） | 规格值 | 现状（file:line） | 建议 token |
|---|---|---|---|---|
| C1 | 切片04:30 / 切片08:80 词典内存 | ≤15MB（4 表总和） | app/.../help/dict/ChineseDictBenchTest.kt:118-124 内联字面量 `15L * 1024 * 1024`（仅种子 TSV 口径）；ChineseDict.kt:216 仅注释，无生产常量 | `DICT_TOTAL_LIMIT_BYTES`（建议收口到字典预算单源） |

### D. 缺实现（规格有条目，HEAD 无对应常量 / 实现锚点，17 条）

| # | 规格红线（切片:行） | 规格值 | 现状 |
|---|---|---|---|
| D1 | 切片08:10 滚动场景帧率 | 60fps 不抖动 | 仅通用 `DEFAULT_TARGET_FPS=60`（RenderBudgetContract.kt:111），滚动场景无独立口径常量。 |
| D2 | 切片08:79 翻页帧率区间 | 稳定 58–60fps | 无 58fps 下限常量。 |
| D3 | 切片08:34 低端机帧率保底 | 50fps | 仅有 `PerfTierParams.STATIC_FRAME_LOW=true`（PerfTierParams.kt:49）开关，无 50fps 数值常量。 |
| D4 | 切片03:323 启动页粒子 / 帧率 | 60 粒 / 55fps | 无启动页粒子上限与帧率常量。 |
| D5 | 切片03:324 阅读背景粒子 / 帧率 | 40 粒 / 60fps | 无 40 粒子常量。 |
| D6 | 切片03:325 地形粒子 / 帧率 | 200 粒 / 45fps | 无 200 粒子、45fps 常量。 |
| D7 | 切片06:88 沙盘 draw call | ≤20 | crossing 引擎无 draw call 预算常量。 |
| D8 | 切片08:31 纹理 atlas 合并 | 22→1 张 | 无 atlas 张数常量。 |
| D9 | 切片08:78 首触气泡 | ≤50ms | 无 50ms 常量（与 300/80ms 口径并存，待统一）。 |
| D10 | 切片04:27 地图页进入 | ≤2s 地形渲染 | 无 2s 常量。 |
| D11 | 切片08:82 / 切片19:73 WebView / 地球仪首开 | ≤800ms | 无 WebView 首开常量；`FontFallbackParams.LOAD_TIMEOUT_MS=800L`（FontFallbackParams.kt:19）是字体加载超时推定口径，非同一红线。 |
| D12 | 切片08:52 首屏字体渲染 | <400ms | 无 400ms 常量。 |
| D13 | 切片06:81-85 沙盘容量 | 多边形 ≤12 / 光柱 ≤8 / 光柱粒子 96 / 河流 ≤8 / 1 atlas | crossing 无容量常量。注：`InkBurstParticles.kt:417 DEFAULT_MAX_PARTICLES=96` 数值同 96，但锚点为墨爆通用截断，是否等同沙盘光柱口径待核。 |
| D14 | 切片19:69-70 shader 行数 | 大气 ≤20 行 / ocean ≤15 行 GLSL | 无行数常量。 |
| D15 | 切片08:19-23 词典分项预算 | zh_ci→3MB/首查 ≤50ms；char_dict O(log n)；allusion ≤80ms；person→2MB；person_terms ≤5ms | 无分项内存 / 时延常量。 |
| D16 | 切片03:329 低端机判据 | hardwareConcurrency <4 或 Android ≤8 | 无判据阈值常量。 |
| D17 | 切片01:86 启动页粒子 | ≤140 粒（墨 50 + 金 80） | 无 140 / 50 / 80 分组粒子常量。 |

### E. 已作废口径（不守卫，1 条）

- E1. 切片04:28「内存峰值 ≤180MB（含 WebView）」：冲突 9 废止，由切片21:27 三档 100/120 取代；HEAD 内不保留 180 门禁口径（MemoryGate.kt 注释明确「旧 ≤180MB 红线全部作废」）。

### F. 补条款口径（已实现，非切片红线，登记不入守卫，2 条）

- F1. `PerfTierParams.P90_TARGET_MS=21f`（PerfTierParams.kt:34）/ `P90_DROP_MS=33f`（:37）：补条款 1.2「21/33ms 两级」掉线阈值，非切片 fps 红线。
- F2. `PerfTierParams.HIGH_MIN_MEMORY_MB=6000`（PerfTierParams.kt:55）：HIGH 档最小可用内存推定值。

## 三、守卫测试清单

文件：`app/src/test/java/io/legado/app/ui2/perf/PerformanceCeilingGuardTest.kt`（纯 JVM，JUnit4，离线）

- 守卫断言方法：29 条（对照表 A 组 1–29），每条注释回源「切片:行号 + 实现 file:line」。
- 元断言：1 条 `守卫方法数不少于已覆盖红线条数 防删空`——反射统计本类 `@Test` 方法数 ≥ `GUARDED_RED_LINE_COUNT=29`，防守卫被删空 / 空壳化。
- 测试方法合计 30（29 守卫 + 1 元断言）。
- 未执行：本机未跑单测（R1 禁本地编译）；通过与否以云端 CI 为准。

## 四、偏差与缺实现处置建议（留人裁，本单不改产品值）

1. B1 draw call：先裁决「3D draw call ≤5」（切片08:81）与「≤15」（切片19:71）哪条是现行口径；裁决后再收口常量，守卫线随裁决更新。
2. B3 冷启 1.2s vs 1.8s：规格内部冲突，需立项裁决拍板；实现当前 1.8s（对齐切片04:24）。
3. B4 粒子 MID 档 0.6：复核是否应回到 0.5 减半口径；若保留 0.6，应在规格补条款注明折中理由。
4. C1 词典 15MB：建议把字面量收口为 `DICT_TOTAL_LIMIT_BYTES` 单源，生产 / bench 共用，避免两处漂移。
5. D 组缺实现项：按场景优先级补常量单源（建议先阅读页 60fps / 首触 50ms / 冷启，再沙盘容量与粒子上限）；补一条挂一条守卫，元断言计数同步 +1。

## 五、二阶 / 三阶影响

- 对 CI 时长：守卫为纯 JVM 常量断言，无反射重逻辑、无真机探针，单条耗时可忽略；30 个方法对 CI 总时长增量在毫秒级，不构成负担。
- 对性能调参自由度：守卫钉死的是「规格口径常量值」，调参若要改值，必须先改规格切片（或走裁决）再改实现，避免实现层单方面放宽红线；纯函数内部算法优化（不改常量）不受限。
- 对误报风险：断言全为编译期常量等值比较，不依赖时钟 / 内存读数 / 帧率采样，不存在环境抖动误红；唯一脆弱点是常量改名——改名会直接编译失败（import 断），反而显性可见。
- 对后续维护：每条断言带切片:行回源，接手工程师可顺注释回到规格原文；新增红线按「规格→常量→守卫」三步走，元断言防删空。
- 三阶影响（组合面）：本守卫只覆盖「已有常量」的红线；D 组 17 条缺实现项若不补，性能红线仍有大面积无保护区间——守卫绿不代表全量性能达标，bench 与真机探针仍是兜底。

## 六、push 对账

- 远端分支：`wip/GUARDPERF`
- 推送前 `git ls-remote origin wip/GUARDPERF`：（待填）
- 推送命令：`git push origin HEAD:wip/GUARDPERF`（唯一一次）
- 推送后远端 HEAD：（待填）
- 云端 CI：（待填，绿 / 红；本机未执行任何测试）

## 七、未闭合项

- B1/B3 规格内部口径冲突待立项裁决。
- D 组 17 条缺实现红线未挂守卫；C1 词典 15MB 未收口共享常量。
- 摸排报告原文（20261215 第 274 行）未在工作树 / HEAD / scratch 找到可核对副本，本报告对照以 HEAD 实际实现为准；其转述的「内存三档有、16ms 口径有、draw call 口径不一致、60/50fps 与词典 / 缓存无基线」与本次核查部分相符（缓存 60MB 已有常量、词典 15MB 仅有 bench 字面量）。
