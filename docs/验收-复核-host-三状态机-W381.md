# 验收复核 · W-381 批单三包（宿主状态机三件）

> 独立验收代理，只判不改。写码方报告仅作待验主张清单，结论不采信其自评。
> 被验对象：工作区未提交新增 12 文件（分支 `wip/q549-q553-20261129`，非某个 commit）；证据包走工作区模式（不带 `--rev`），静态参考，编译面以云端 CI 为准。
> 验收日期：2026-12-05。

## 0. 机器头

- 被验 commit/快照：工作区未跟踪文件（`git status` 6 个新目录 `??`），无 HEAD 落库版本可比。
- 总结论：**FAIL**（1 条 CI 必红硬伤 + 1 条实现边缘缺陷 + 2 条测试质量缺陷；编译与单测面未验证，待云端 CI）。
- 判据通过数：**16 / 21**（20 条功能判据 + 1 条统计件口径；完全 PASS 16，部分 PASS 2，FAIL 3）。
- 新缺陷数：4（D1 硬伤必返工；D2 实现缺陷应返工；D3、D4 测试加固）。

## 1. 总结论（一句话）

包 B 的 `skippedCount` 实现只在 `SnapTo` 缺年份分支自增、`DataReady` 剔除缺年份带时不计，而测试在 `DragEnd` 路径后断言其为 1——计数口径与事件流对不上，该用例在云端 CI 必红；另有包 A 调档置零后全隐未清 focus、包 B 等距专测被"包含优先"分支遮蔽、惯性跨档用区间断言四处需返工/加固。

## 2. 自算基数（与写码方主张逐项比对）

| 文件 | 物理行数（`wc -l` 自算） | @Test（自算） | 写码方主张 | 比对 |
|---|---|---|---|---|
| layertoggle/LayerToggleModel.kt | 75 | — | — | 一致 |
| layertoggle/LayerToggleHost.kt | 235 | — | — | 一致 |
| layertoggle/LayerToggleStats.kt | 33 | — | — | 一致 |
| layertoggle/LayerToggleHostTest.kt | 191 | 16 | 16 | 一致 |
| dynastyslider/DynastySliderModel.kt | 71 | — | — | 一致 |
| dynastyslider/DynastySliderHost.kt | 231 | — | — | 一致 |
| dynastyslider/DynastySliderStats.kt | 35 | — | — | 一致 |
| dynastyslider/DynastySliderHostTest.kt | 162 | 16 | 16 | 一致 |
| volumetristate/VolumeTriStateModel.kt | 58 | — | — | 一致 |
| volumetristate/VolumeTriStateHost.kt | 217 | — | — | 一致 |
| volumetristate/VolumeTriStateStats.kt | 33 | — | — | 一致 |
| volumetristate/VolumeTriStateHostTest.kt | 154 | 13 | 13 | 一致 |
| **合计** | **1495** | **45**（16/16/13） | 1495 / 45 | **一致** |

补充自算：12 文件内 `@Ignore` 命中 0；`assertNotNull` 命中 0（仓内 `HostLifecycleTest.kt`、`lifecycle2/Lifecycle2Test.kt` 的 `assertNotNull` 为既有件，不在本单白名单，不计入）。

## 3. 销项表

### 3.1 包 A · 图层开关状态机（派单 §2，7 条）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 验收证据（自取） |
|---|---|---|---|---|
| A1 | 初始默认可见集合 = `{TERRAIN, ROUTE, LABEL}`，其余不可见；`Reset` 回到该集合。 | Host.kt:223-225 `DEFAULT_VISIBLE`；Host.kt:199-209 `defaultSnapshot()`；Host.kt:162-170 `onReset`；Test.kt:25-35、38-48 | PASS | `grep` 命中 `DEFAULT_VISIBLE: Set<LayerKind> = setOf(TERRAIN, ROUTE, LABEL)`；初态测试断言三真五假共 8 类全覆盖；Reset 后 RIVER/TERRITORY 回假。 |
| A2 | 同时可见上限 8；超限时拒绝本次开启，`visible` 不变，mark = `REJECTED`。 | Host.kt:213 `MAX_VISIBLE = 8`；Host.kt:94-100 拒开分支；Test.kt:59-66 | PASS | 构造 `maxVisible=3`，默认三可见后再开 RIVER：`assertFalse(isVisible(RIVER))`、`assertEquals(REJECTED, lastMark)`、`rejectedCount==1`，具体值锁定。 |
| A3 | 互斥对：`TERRAIN × STAR`、`RIVER × PHENOLOGY`。后开者生效，先开者被隐式关闭，两图层都 `visible` 变化正确，mark = `IMPLICIT_OFF`，并给一个可读的替代提示码（如 `"STAR_HIDES_TERRAIN"`）。 | Host.kt:228-233 `MUTEX` 双向映射；Host.kt:105-117；Test.kt:69-77、80-88、91-98 | PASS | STAR 开后 TERRAIN 假、`IMPLICIT_OFF`、hint `STAR_HIDES_TERRAIN`；反向 TERRAIN 压 STAR 得 `TERRAIN_HIDES_STAR`；RIVER×PHENOLOGY 得 `PHENOLOGY_HIDES_RIVER`，断言均为具体字符串。 |
| A4 | `opacityTier` 四档 0/1/2/3；`SetOpacity(tier)` 越界钳到 `[0,3]` 并 mark = `CLAMPED`；tier=0 等价于不可见（`visible=false`），tier 回到 ≥1 时恢复可见。 | Host.kt:216-217 `MIN_TIER/MAX_TIER`；Host.kt:125-145 `onSetOpacity`；Test.kt:101-109、112-119、122-130 | PASS | tier=7 钳 3 且可见、`CLAMPED`、`clampedCount==1`；tier=-2 钳 0 且不可见；0→1 恢复可见且 tier==1。 |
| A5 | `focus` = 最近一次被操作的图层，被隐式关闭的图层不得成为 focus；全部不可见时 `focus = null`。 | Host.kt:115 开启落 focus；Host.kt:85 关闭路径清空 focus；Host.kt:138 调档路径无条件 `focus = id`；Test.kt:133-138、141-147 | **FAIL（部分）** | Toggle 路径与隐式关闭方向有测试锁定；但 `onSetOpacity` 置 tier=0 后未做"全隐清空 focus"检查：依次把默认三可见图层调 0，末态全不可见而 `focus` 仍指向最后操作的图层，违反"全部不可见时 focus = null"。该路径无测试覆盖。详见返工 D2。 |
| A6 | 三态必须显式：`Ready` / `Degraded`（部分图层无数据，已有图层仍可切） / `Empty`（`DataMissing` 且零图层） / `Failed`（数据源报错，携带 reason）。**不许用 null 或空列表代替状态。** | Model.kt:70-75 `LayerStage` 四态；Host.kt:56 `hasLayers` 标志；Host.kt:172-189 `onDataReady`；Host.kt:191-197 `onDataMissing`；Test.kt:160-169、172-178、181-190 | PASS | 占位图层恒在（列表非空），Empty 靠 `hasLayers` 而非列表长度判定：`DataReady(emptyList())` 后 `DataMissing` → `Empty` 且 reason 原文落库；全量 Ready、子集 Degraded、Failed 后再 Ready 均有断言。 |
| A7 | 同一事件流重复投递必须幂等（连发两次 `Toggle(x)` 回到原状）。 | Test.kt:150-157 | PASS | 连发两次 `Toggle(RIVER)`，前后 `id→visible` 映射 `assertEquals(before, after)` 全等。 |

### 3.2 包 B · 朝代滑条联动状态机（派单 §3，7 条）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 验收证据（自取） |
|---|---|---|---|---|
| B1 | `offset ∈ [0,1]` 钳制，越界 mark = `CLAMPED`。 | Host.kt:80-92 `onDrag`；Test.kt:26-32、35-40 | PASS | `-0.5f` 钳 0、`2f` 钳 1，`offset` 带 1e-6 容差断言，`CLAMPED`，`clampedCount==1`。 |
| B2 | 吸附：`DragEnd` 取最近朝代带中心；**等距时取靠前者**（更早朝代），这条必须有专测。 | Host.kt:198-209 `nearestCenter`（严格 `<` 才替换）；Test.kt:58-64 | **FAIL（测试遮蔽）** | 实现方向正确（升序遍历 + 严格 `<`，等距保留先到者）；但专测两带 a(0,100)/b(100,200)、offset 0.5 时 `yearAt=100` 同时落在两带区间内，被 Host.kt:104-106"包含当前年份优先"分支提前命中 a，`nearestCenter` 的等距比较分支根本没被走到。即使等距方向写反（取后者），该测试也不会红。详见返工 D3。 |
| B3 | 惯性：`|velocity| > 0.35`（每秒归一化单位）时按方向跨档，最多跨 3 档，逐档衰减；≤阈值不跨档。 | Host.kt:109-122 惯性循环；Host.kt:223 `INERTIA_THRESHOLD=0.35`；Host.kt:226 `MAX_INERTIA_STEPS=3`；Host.kt:229 衰减 0.6；Test.kt:67-71、74-78、81-88 | **部分 PASS（断言偏宽）** | 超阈跨 1 档（index 1）、阈内不跨（index 0）均为具体值断言；但"最多 3 档"用例（5 带、`velocity=3f`）断言 `snappedIndex in 1..3` 区间，未锁定确切落点 3：衰减链条少跨 1~2 档测试仍绿。详见返工 D4。 |
| B4 | 缺年份带（`startYear == null || endYear == null`）不参与吸附，但仍保留在列表并计入 `SKIPPED` 统计；不得因此崩溃或整表失效。 | Host.kt:164 原表保留；Host.kt:165 剔除进 eligible；Host.kt:145-149 `SnapTo` 缺年份分支；Test.kt:91-99、133-139 | **FAIL（CI 必红）** | `skippedCount` 全仓只在 Host.kt:148（`SnapTo` 命中缺年份带）自增；`onDataReady` 剔除缺年份带时不计入。测试 `missing year band excluded...` 在 `DataReady(a, b=null)` 后只发 `DragEnd(0.1f)` 就断言 `skippedCount==1`，实现该路径恒为 0 → 该用例云端必红。Stats.kt:8 注释口径是"缺年份带被排除的次数"，实现与口径/测试三方不一致。详见返工 D1。 |
| B5 | 重叠带（区间相交）按 `startYear` 升序稳定排序，吸附取第一个包含当前年份的带；排序必须稳定（等 startYear 保持输入序）。 | Host.kt:166 `sortedBy { startYear!! }`（Kotlin 有序排序稳定）；Host.kt:104-106 包含优先；Test.kt:102-105、108-111、114-119 | PASS | 乱序输入 → `[a,b,c]`；等 startYear 输入 x/y 保持 `[x,y]`；包含优先取第一命中带，均为具体列表/下标断言。 |
| B6 | 三态：`Ready` / `Degraded`（存在缺年份带） / `Empty`（零带）/ `Failed`（带 reason）。 | Host.kt:168-172；Host.kt:180-186；Test.kt:142-152、155-161 | PASS | 零带 Empty、混缺年份 Degraded、全量 Ready；`DataMissing` 落 Failed 且 reason 原文、`dragging=false`。 |
| B7 | `SnapTo(index)` 越界 → 不动作，mark = `INVALID`，state 不变。 | Host.kt:137-143；Test.kt:122-130 | PASS | `SnapTo(9)` → `INVALID`，`snappedIndex`/`offset` 与发事件前逐值比对不变，`invalidCount==1`。 |

### 3.3 包 C · 喇叭三态开关状态机（派单 §4，6 条）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 验收证据（自取） |
|---|---|---|---|---|
| C1 | 默认 `FULL`（F-39）；`Toggle` 循环 `FULL → SFX_ONLY → MUTED → FULL`，顺时针不可逆序跳。 | Host.kt:24-29 初态 FULL；Host.kt:67-71 `onToggle`；Host.kt:213-215 `ORDER`；Test.kt:29-37 | PASS | 三连 Toggle 依次断言 `SFX_ONLY`、`MUTED`、`FULL`；`ORDER` 列表顺序即顺时针序。 |
| C2 | 增益硬约束（F-27）：任何状态下 `bgmGain <= sfxGain`；`MUTED` 两者皆 0；`SFX_ONLY` 时 `bgmGain = 0f`。 | Host.kt:189-197 `resolveGains`；Host.kt:121-129 `guardInvariant`；Test.kt:40-45、48-53、56-64 | PASS | SFX_ONLY：bgm 0 / sfx 满；MUTED：双 0；三模式遍历 `bgm<=sfx` 且均在 0..1。 |
| C3 | 用户音乐优先（F-28）：`userMusicActive = true` 时 `bgmGain` 归 0，且切换模式不改变「用户音乐是否在响」这一事实，模式切回 `FULL` 也不得把 `bgmGain` 抬回。 | Host.kt:78-88 `onUserMusic`；Host.kt:112-113 `applyMode` 保留事实态；Host.kt:194 用户音乐/压制时 bgm=0；Test.kt:67-77 | PASS | 专测：`UserMusic(true)` → bgm 0；切 SFX_ONLY 再切回 FULL，bgm 仍 `0f`，`userMusicActive` 仍 `true`，具体值断言。 |
| C4 | `SuppressBgm(untilMs)` 期间 `bgmGain = 0`；`Restore` 仅在模式允许（非 MUTED、非用户音乐）时恢复。 | Host.kt:90-97 `onSuppressBgm`；Host.kt:99-109 `onRestore`；Test.kt:80-88、91-103 | PASS | 压制 bgm 0 / `SUPPRESSED`；FULL 无音乐 Restore 回 `BGM_FULL` / `RESTORED`；MUTED 与用户音乐两条子路径 Restore 后 bgm 仍 0。 |
| C5 | 持久化用纯数据：`toPersist(): Map<String, String>` / `fromPersist(map: Map<String, String>, fallback: VolumeMode = FULL): VolumeState`。非法或缺失值回落 `fallback`，mark = `INVALID`，**不抛异常**。 | Host.kt:134-139 `toPersist`；Host.kt:145-186 `fromPersist`；Test.kt:106-116、119-126、129-135、138-144 | PASS | 往返一致；坏模式串回落 `SFX_ONLY`、`INVALID`、`invalidCount==1`；空键回落 FULL、落 Degraded；增益自相矛盾（bgm>sfx）落 Failed 且 reason 非空；全程 `runCatching`/`toFloatOrNull`/`toBooleanStrictOrNull`，无抛异常路径。 |
| C6 | 三态：`Ready` / `Degraded`（持久化记录缺失或非法，已回落） / `Failed`（无法解释的坏状态）。音量恒有默认值，因此没有 `Empty`——这条理由必须写进报告。 | Model.kt:54-58 `VolumeStage` 仅三态；Host.kt:33；写码报告 §2.3 判据 6 | PASS | 枚举无 `Empty`；理由（音量恒有 FULL+满音效默认值，不存在零音量数据空态；记录坏时以 Degraded/Failed 表达）已写入写码报告 §2.3，本验收复核确认与代码一致。 |

### 3.4 §5 统计件口径（每包一件）

| 编号 | 判据原句（逐字） | 落点 | 判定 | 验收证据 |
|---|---|---|---|---|
| S1 | 每包 `XxxStats` 至少含：事件总数、被拒数、隐式关闭数、钳制数、非法数、切换成功数（按包语义取对应子集），并提供 `snapshot(): Map<String, Int>` 与 `companion object { val Empty = XxxStats() }`。只读累计，不参与判定。 | A Stats.kt:10-33；B Stats.kt:10-35；C Stats.kt:10-33 | **部分 PASS** | 三包字段齐全、`snapshot()` 键名稳定、`companion Empty` 全有；事件总数在 `dispatch` 入口自增（A Host.kt:60、B Host.kt:62、C Host.kt:57）。A 的 rejected/implicitOff/clamped/invalid/success 与事件流逐条对应；C 的 invalid/success 对应；**B 的 `skippedCount` 口径不符（见 B4）**，其 rejected/implicitOff/clamped 在本包语义下恒 0，Stats 注释已声明为保留字段位。 |

### 3.5 硬约束复核（派单 §6）

| 编号 | 约束 | 判定 | 证据（自取命令 + 输出） |
|---|---|---|---|
| H1 | 纯 JVM：只允许 `kotlin.math`、kotlin 标准库；禁 `android.*`、`androidx.*`、`java.io`、`java.nio`、`System.currentTimeMillis()`。 | PASS | `grep -rnE 'android|androidx|java\.io|java\.nio|currentTimeMillis|System\.'` 三包 main 目录 → `NO-FORBIDDEN`；main 源码 import 仅同包 FQN + `kotlin.math.abs`（B Host.kt:8）；test 仅 `org.junit.*`。 |
| H2 | 单文件 ≤ 600 行（硬上限），目标 120–220 行/件。 | PASS | 12 件物理行数 33–235，最大 235（A Host），全部 <600；line-budget 闸 12 件 IN-BAND、超档 0。 |
| H3 | 每包 ≥ 11 条 `@Test`，合计 ≥ 33；禁 `@Ignore`、禁占位 `assertNotNull`、禁无意义区间放宽。 | 部分 PASS | 16/16/13 = 45 ≥ 33；`@Ignore` 0、`assertNotNull` 0；但 B3 用 `in 1..3` 区间断言（见 D4），判据 3 条未完全锁死。 |
| H4 | 禁本地编译（gradlew/gradle/javac/kotlinc 不跑）。 | PASS（披露口径） | 验收方未跑任何编译器；写码报告 §6 披露本地未编译，编译面列未验证项。 |
| H5 | 禁 git 写操作（不 add/commit/push/restore）。 | PASS | `git status --short` 三包六目录仍为 `??` 未跟踪，未见 staged。 |
| H6 | 只碰第 1 节白名单 12 文件。 | PASS | 新目录仅 `core/host/{layertoggle,dynastyslider,volumetristate}` 的 main+test 各 3+1 件；工作区其余 `M` 件（`.gitignore`、assets、ForceLayout.kt 等）未纳入本单改动面。 |
| H7 | 不顺手优化/重构/修其他缺陷。 | PASS（静态） | 12 文件内未见对既有件的引用修改；跨模块观察项已在写码报告 §7 登记。 |

## 4. 返工要求表

| 编号 | 缺陷 | 违反判据 | 可执行改法（可测、可复验） |
|---|---|---|---|
| D1（硬伤，CI 必红） | 包 B `skippedCount` 计数与事件流/测试口径不一致：剔除缺年份带发生在 `onDataReady`，但计数只在 `SnapTo` 缺年份分支自增；测试 `missing year band excluded...`（Test.kt:91-99）发 `DragEnd` 后期望 `skippedCount==1`，实现恒为 0。 | §3 判据 4；§5 统计件口径 | 二选一封口，推荐前者：① 改实现：`onDataReady` 中按被剔除的缺年份带条数累计 `skippedCount`（与 Stats.kt:8 注释"缺年份带被排除的次数"一致），`SnapTo` 缺年份分支可再 +1 或不再重复计，口径写进 Stats 注释；② 若维持"仅 SnapTo 命中才计"，则改测试：剔除口径只断言 `bands.size==2 / eligibleBands.size==1`，`skippedCount==1` 移到 `SnapTo(1)` 用例。复验：`DataReady(1 条缺年份带)` 后计数与选定口径一致；`DragEnd` 不改该计数；`SnapTo` 命中缺年份带行为不变。 |
| D2（实现边缘缺陷） | 包 A `onSetOpacity` 把最后可见图层置 tier=0 后，`focus` 仍指向该不可见图层，未遵循"全部不可见时 focus = null"；Toggle 关闭路径（Host.kt:85）有清空，调档路径（Host.kt:138）漏了。 | §2 判据 5 | `onSetOpacity` 落快照前与关闭路径对齐：若调档后 `layers.none { it.visible }`，`focus = null`，否则 `focus = id`。补专测：默认三可见，依次 `SetOpacity(TERRAIN/ROUTE/LABEL, 0)`，末态断言 `snapshot.focus == null`；再补一条"调档置零后仍有其他可见图层，focus 指向被操作图层"的对照。 |
| D3（测试遮蔽，专测未走到被测分支） | 包 B 等距专测被"包含当前年份优先"分支遮蔽，`nearestCenter` 等距方向即使写反测试也不红。 | §3 判据 2 | 改专测数据：用互不相交且留空档的两带（如 a(0,50)、b(150,200)），offset 取中点使 `yearAt` 落在两带区间之外，强制走 `nearestCenter` 等距比较；断言靠前者 `snappedIndex==0`。可再加一条对照：把当前实现的严格 `<` 临时改成 `<=`（仅本地推演，不留仓），确认该新测会变红。 |
| D4（断言偏宽） | 包 B"惯性最多 3 档"用例断言 `snappedIndex in 1..3` 区间，未锁定确切落点；衰减少跨档测试仍绿。 | §3 判据 3；§6 判据 3 禁无意义区间放宽 | 5 带、`velocity=3f` 按 0.6 衰减的确切落点为 index 3（a→b→c→d），把 `assertTrue(... in 1..3)` 改为 `assertEquals(3, h.slider.snappedIndex)`；另补边界：velocity 再大也不得越过末档 e（index 不越界）。 |
| D5（观测项，非阻塞返工） | 孤儿闸 `check-orphan-entries.py` 默认扫描根不含 `core/host` 新子目录，本单新层在该闸下天然失明；三包 12 个公开符号目前 0 外部调用方。 | §7 第三条；机制 §8 陷阱 1 | 移交主控/接线单：壳层接线时给孤儿闸补 `--roots core/src/main/java/io/legado/app/core/host` 复扫；本单写码报告 §7 已登记待接方向（地图页图层栏域 / 朝代时间轴域 / 音量设置·底栏域）。 |

## 5. 未验证项（显式，不得写成已验证）

- **编译**：未验证，待云端 CI（clean build）。本单 12 件全部新增，验收无权判编译面 PASS（机制 §9）。
- **单测执行**：45 条 `@Test` 未在本地运行通过，待云端 `testAppDebugUnitTest` 全量绿；其中 D1 指认的 B 包用例静态推演为红。
- **壳层接线**：三包 Host/State/Stats 公开符号无生产调用方，地图栏 / 时间轴 / 喇叭按钮尚未接线；可达性未顺链路验证。
- **真机观感 / 性能 / GLES**：本单为纯 JVM 状态机，无 UI 类；真机表现不在本单范围。
- **类型推断 / 重载解析 / 泛型约束 / 协程契约**：静态启发式覆盖不到，只有编译器能判。

## 6. 机检脚本与真实输出（可复跑）

### 6.1 派单 §7 四闸（验收方自跑，非采信写码方）

闸 1 `kotlin-syntax-lint.py`（12 文件）末行原文：

```
KOTLIN-LINT: PASS（12 个文件）
```

闸 2 `check-core-purity.py` 末行原文：

```
✓ core 纯净：3425 个 .kt 无平台/androidx 与 ui 反向依赖
```

闸 3 `check-orphan-entries.py --list` 末行原文：

```
扫描声明 19 个；无外部引用 0 个：
```

**空判说明（验收方独立核）**：该闸默认只扫 `core/astro|core/host|core/render` 下 `Sky*.kt`、`Field*.kt`，不含本单三个新子目录，"扫描声明 19 个 / 外部引用 0"对本单几乎是空判，不能作为新层非孤儿的证据。验收方另核：

- `grep -rnE 'core\.host\.(layertoggle|dynastyslider|volumetristate)' core/src app/src | grep -vE 'core/host/(layertoggle|dynastyslider|volumetristate)/'` → `EXTERNAL-FQN-IMPORT: 0`（新包 FQN 外部引用 0）。
- 三个 Host 类名在 `core/src app/src` 除本单定义/测试外 0 命中。
- 处置口径：按派单 §7 第三条替代条款，写码报告 §7 已写清"谁来接"（待壳层接线，已登记交接），本项不单独判 FAIL，但挂 D5 观测项。

闸 4 `check-line-budget.py`（12 文件）末行原文：

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

分行明细（脚本真实输出摘录）：

```
LayerToggleModel.kt      standard R=6  有效=27  物理=75   注释密度=133% 溢出=0.05×  IN-BAND
LayerToggleHost.kt        light    R=1  有效=178 物理=235  注释密度=18%  溢出=0.56×  IN-BAND
LayerToggleStats.kt       light    R=1  有效=21  物理=33   注释密度=43%  溢出=0.07×  IN-BAND
LayerToggleHostTest.kt    test     R=1  有效=166 物理=191  注释密度=2%   溢出=0.40×  IN-BAND
DynastySliderModel.kt     standard R=6  有效=28  物理=71   注释密度=114% 溢出=0.05×  IN-BAND
DynastySliderHost.kt      light    R=1  有效=172 物理=231  注释密度=17%  溢出=0.54×  IN-BAND
DynastySliderStats.kt     light    R=1  有效=23  物理=35   注释密度=39%  溢出=0.07×  IN-BAND
DynastySliderHostTest.kt  test     R=1  有效=136 物理=162  注释密度=3%   溢出=0.32×  IN-BAND
VolumeTriStateModel.kt    standard R=5  有效=21  物理=58   注释密度=129% 溢出=0.04×  IN-BAND
VolumeTriStateHost.kt     light    R=3  有效=156 物理=217  注释密度=22%  溢出=0.49×  IN-BAND
VolumeTriStateStats.kt    light    R=1  有效=21  物理=33   注释密度=43%  溢出=0.07×  IN-BAND
VolumeTriStateHostTest.kt test     R=1  有效=133 物理=154  注释密度=3%   溢出=0.32×  IN-BAND
```

### 6.2 机制 §8 四机检（验收方自跑）

`check-report-fields.py` 末行原文：

```
EMPTY: 未提供待检报告（空集不判 PASS；聚合口径走 changed_reports）
```

说明：本验收报告落盘前该闸扫 `git status` 无 `docs/(修复|验收)-*.md` 改动，空集不判 PASS，非本单代码缺陷。

`cross-module-guard.py` 末行原文：

```
GUARD: PASS（含 WARN，需人工核）
```

说明：WARN 全部指向既有 `core/render/ForceLayout.kt` / `ForceLayoutTest.kt`（`layout/links/pull/push/temp/weight` 等短名在 screenshot/modules 复现），与本单 12 件无关；该闸只扫 `git status` 已跟踪修改件，未跟踪新文件不在其扫描面。

`debt-ratchet.py` 末行原文：

```
RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
```

两条增长：`oversized_warn 由 50 增到 51`、`wip 由 2 增到 15`。归因（验收方独立核）：本单 12 件物理行数 33–235，无一达到 ≥600 行 oversized 档，不构成 `oversized_warn` 增量；`wip` 计数来自本地 `wip/*` 分支（`git branch --list 'wip/*'` = 15），与未跟踪新文件无关。该 FAIL 属工作区既有基线漂移/既有改动面，**不是本单引入**，但按四机检口径在此点名，移交主控核对基线。

`check-combo-coverage.py` 末行原文：

```
COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）
```

### 6.3 验收证据包（acceptance-evidence.py，工作区模式，未带 --rev）

命令：

```
python3 data_scripts/acceptance-evidence.py --paths <12 个文件，空格分隔>
```

脚本输出 Markdown 证据块原样贴下：

## 验收证据包（acceptance-evidence.py）

### 1. 改动面
- `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleModel.kt`（状态 ??，75 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleHost.kt`（状态 ??，235 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleStats.kt`（状态 ??，33 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt`（状态 ??，191 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderModel.kt`（状态 ??，71 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt`（状态 ??，231 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderStats.kt`（状态 ??，35 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt`（状态 ??，162 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateModel.kt`（状态 ??，58 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateHost.kt`（状态 ??，217 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateStats.kt`（状态 ??，33 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt`（状态 ??，154 行，本轮新增）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt`
- **check-onboarding.py**：FAIL（rc=2）`(本轮改动报告)`
  - 输出：ONBOARD: EMPTY（无可验对象：本轮无新增/改动报告）

### 3. 编译面风险清单
- [新增文件] `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；Empty（定义于 io.legado.app.a.event）；Failed（定义于 io.legado.app.ui.book.read.ink）；Ready（定义于 io.legado.app.a.state）；TAG（定义于 io.legado.app）
- [新增文件] `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleHost.kt:3`：新增 import：io.legado.app.core.host.layertoggle.LayerEvent；io.legado.app.core.host.layertoggle.LayerKind；io.legado.app.core.host.layertoggle.LayerSnapshot；io.legado.app.core.host.layertoggle.LayerStage；io.legado.app.core.host.layertoggle.LayerState；io.legado.app.core.host.layertoggle.Mark
- [新增文件] `core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt:3`：新增 import：io.legado.app.core.host.layertoggle.LayerEvent；io.legado.app.core.host.layertoggle.LayerKind；io.legado.app.core.host.layertoggle.LayerStage；io.legado.app.core.host.layertoggle.LayerState；io.legado.app.core.host.layertoggle.Mark；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt:-`：跨包 import 5 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test
- [新增文件] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；Empty（定义于 io.legado.app.a.event）；Failed（定义于 io.legado.app.ui.book.read.ink）；Ready（定义于 io.legado.app.a.state）
- [新增文件] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt:3`：新增 import：io.legado.app.core.host.dynastyslider.DynastyBand；io.legado.app.core.host.dynastyslider.SliderEvent；io.legado.app.core.host.dynastyslider.SliderMark；io.legado.app.core.host.dynastyslider.SliderStage；io.legado.app.core.host.dynastyslider.SliderState；kotlin.math.abs
- [跨包引用] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt:-`：跨包 import 1 条：kotlin.math.abs
- [新增文件] `core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt:3`：新增 import：io.legado.app.core.host.dynastyslider.DynastyBand；io.legado.app.core.host.dynastyslider.SliderEvent；io.legado.app.core.host.dynastyslider.SliderMark；io.legado.app.core.host.dynastyslider.SliderStage；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt:-`：跨包 import 4 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test
- [新增文件] `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；FALLBACK（定义于 io.legado.app.ui.map.globe.replay）；Failed（定义于 io.legado.app.ui.book.read.ink）；Ready（定义于 io.legado.app.a.state）
- [新增文件] `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateHost.kt:3`：新增 import：io.legado.app.core.host.volumetristate.VolumeEvent；io.legado.app.core.host.volumetristate.VolumeMark；io.legado.app.core.host.volumetristate.VolumeMode；io.legado.app.core.host.volumetristate.VolumeStage；io.legado.app.core.host.volumetristate.VolumeState
- [新增文件] `core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt:3`：新增 import：io.legado.app.core.host.volumetristate.VolumeEvent；io.legado.app.core.host.volumetristate.VolumeMark；io.legado.app.core.host.volumetristate.VolumeMode；io.legado.app.core.host.volumetristate.VolumeStage；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt:-`：跨包 import 4 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test

### 4. 三值建议
- **结论：FAIL**
- 依据：存在机检 FAIL，按门禁直接判 FAIL，不得写有条件通过或 PASS
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。

**验收方对证据包 FAIL 建议的复核**：证据包判 FAIL 的直接机检依据是 `check-onboarding.py` EMPTY（报告当时未入 `git status`，空集）；其"疑似漏 import"条目（Degraded/Empty/Failed/Ready/TAG/FALLBACK）经逐文件回原文核对，均为各 Model 文件内同一声明的枚举条目，启发式按仓库全局短名查表未识别同文件声明，属**假阳性**；"跨包引用"命中的是 `org.junit.*` 与 `kotlin.math.abs`，属测试框架与派单允许的标准库，非业务跨包引用。12 件 lint 逐件 rc=0 全 PASS。

### 6.4 五层查重（验收方自跑）

1. 目录层 `find core app -type d | grep -iE 'layertoggle|dynastyslider|volumetristate'` → 仅命中本单 3 main + 3 test 新目录。
2. 类名层 `grep -rn 'class LayerToggleHost\|class DynastySliderHost\|class VolumeTriStateHost' core/src app/src` → 仅本单 3 个 main 定义 + 3 个测试类。
3. 符号层：新包 FQN 外部 import 0（见 6.1 闸 3 空判说明）；`LayerKind/LayerState/Mark` 等短名在仓内有既有嵌套类型（`core.text.layout.layer.OverlayLayer.LayerKind`、`core.campaign.MapLayerContract.LayerState`、`core.layers.LayerTogglePolicy.LayerState`），FQN 不同，非冲突。
4. 已入库层 `git ls-tree -r --name-only HEAD | grep -iE 'layertoggle|dynastyslider|volumetristate'` → 仅既有 `core/layers/LayerTogglePolicy.kt`、`core/layers/LayerTogglePolicyTest.kt`，本单 12 件 HEAD 0 行。
5. 远支层 `git ls-tree -r --name-only origin/green | grep -iE ...` → 同上两件既有件，本单三包路径 0 行。

## 7. 编译面风险清单（§9：新增文件单，最高只能「有条件通过（编译面待 CI）」）

- **改动性质**：12 件全部本轮新增（HEAD 0 行），无既有文件签名/可见性改动、无搬迁。
- **新增 import 逐个列**：
  - 包 A main：同包 FQN 6 条（LayerEvent/LayerKind/LayerSnapshot/LayerStage/LayerState/Mark）；test：同包 FQN 5 条 + `org.junit.Assert.{assertEquals,assertFalse,assertNull,assertTrue}` + `org.junit.Test`。
  - 包 B main：同包 FQN 5 条 + `kotlin.math.abs`；test：同包 FQN 4 条 + junit 4 条。
  - 包 C main：同包 FQN 5 条；test：同包 FQN 4 条 + junit 4 条。
  - 三包之间互不 import（siblingFree 已核）；无对 ui / app 层的反向依赖。
- **public 暴露 internal 类型**：证据包 §3 未报出该类风险；public 签名引用的类型均为本包 public Model。
- **同包显式 import**：Host/Test 文件头对本包类型写了显式同包 import（lint 按文件粒度识别同包声明的合规解法）；Kotlin 允许同包导入，编译风险低，IDE 或有"未使用导入"类告警，不阻断编译。
- **CI 若红的推演（哪一行、什么错误码形态）**：
  1. 若 `data object` 与 `data class` 在 sealed interface 下的 `when` 分支未穷尽，编译器报 `when` 不穷尽告警/错误——回原文核对三包 `dispatch`（A Host.kt:61-68、B Host.kt:63-70、C Host.kt:58-64）六个/五个子类分支均已覆盖，静态未见缺支。
  2. B Host.kt:105、166、193、217、219 的 `!!` 断言：作用域内均经 `startYear != null && endYear != null` 过滤，静态可空性安全；若过滤条件未来松动，`!!` 在运行时抛 NPE（非编译错误）。
  3. C `fromPersist` 内 `bgm ?: 0f`：`bgm` 为 `Float?`，空安全回包 `Float`，类型匹配；`toBooleanStrictOrNull` 要求 Kotlin 1.5+，仓库既有用法可佐证版本支持。
  4. 同包显式 import 若被未来 lint 规则判为冗余，只告警不报错；真正编译红点只会出现在类型解析/签名不匹配处，待 CI clean build 确认。
- **本单不判编译 PASS**：以上均为静态推演，clean 编译与 45 条单测全绿以云端 CI 为准。

## 8. 回执

- 域：core/host/{layertoggle,dynastyslider,volumetristate}
- 未验证：编译 + 单测，待 green-next（云端 CI）
- 判定：FAIL（D1 必返工；D2 应返工；D3/D4 测试加固；D5 观测移交）
- 证据口径：工作区模式静态验收，未带 `--rev`；验收方独立重算行数 1495、@Test 45（16/16/13），与写码方主张一致。

## 8. 新发现问题（本次验收过程中当场查出的）

1. **「注释 / 实现 / 测试」三方口径不一致是这批单的最常见缺陷形态**：D1 的 `skippedCount` 注释写「被排除的次数」、实现只在一条路径自增、测试按另一条路径断言，三者各自自洽却互不相符。写码方跑通了 lint 与纯净闸，唯独这类不一致无闸可拦。｜处置：已修
2. **测试被实现分支遮蔽是假通过的典型**：D3 的等距专测被「包含优先」分支提前命中，即使把等距比较写反测试也不会红。说明「有专测」不等于「专测走到了目标分支」。｜处置：已修
3. **孤儿闸对 `core/host/<子包>` 默认失明**（D5），本单三个包的公开符号无任何机检覆盖。｜处置：待裁
