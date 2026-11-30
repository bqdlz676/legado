锚点卡：docs/锚点/审计-SkyParams0.12口径核-2026-11-30.md

# 审计 · SkyParams 0.12f 口径核（Q-740，2026-11-30）

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f；docs/机制-文档子代理必读.md=1ff00f6633c3
- 逐字引用 1：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 3：「**自己摘要原文**：任务书给的规格/原文/切片必须逐字对待，不许压缩、不许改写、不许"我理解大意是"。」（docs/机制-子代理必读.md:34）
- 适用条款：R57 一条缺陷一单（只核本常数，未顺手改其他）；文件域独占（只读三路径 + 产出三份本单文件）；禁 git 写操作；禁本地编译；原文逐字对待不转述。

## 一、任务与范围

- 任务首行：核 SkyParams.kt 的 0.12f 口径是否与 SHEET_LOW_OVERSHOOT 同源，给三方案裁决建议（只核不改）。
- 待核对象：`app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203` `SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`。
- 基线 HEAD：`3b476e05`（`git log --oneline -3` 实测，Top 3：`3b476e05` / `e5258ec8` / `553d3848`）。
- 改动清单：零改动。未改 `SkyParams.kt`、未改 `ComponentPalette.kt`、未改规格文档；仅新增本报告、锚点卡、反思三份文件。
- 未验证项：未编译、未跑单测、未上真机；测试断言行为未在 CI 复跑；`docs/契约-设计token.emit.json` 按 grep 零命中，未深查其生成物逻辑。

## 二、Q1 全仓引用点逐个列出（定义 / 生产消费 / 测试消费 / 注释）

命令（全仓，排除 build 缓存）：

```
grep -rn "SHEET_CLOSE_THRESHOLD_RATIO" app/src core/src docs data_scripts --include=*.kt --include=*.md --include=*.py --include=*.json
```

实测命中分类：

1. **定义（1 处，main）**
   - `app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203` `const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`
2. **测试消费（1 处，test）**
   - `app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100` `assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)`
   - 性质：仅钉值断言（断言常数等于 0.12f），不构成行为判定式消费。
3. **生产消费（0 处）**
   - `app/src/main`：除定义外零引用；`core/src`：零命中；`modules`：零命中；`docs/契约-设计token.emit.json`：零命中。
4. **注释 / 文档提及（7 处：5 份顶层报告 + 2 张锚点卡，均为历史文档提及，非代码消费）**
   - `docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:74`
   - `docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:172`
   - `docs/实现-U6半屏常数单一源收口-2026-11-30.md:211`
   - `docs/实现-U6半屏常数单一源收口-v2-2026-11-30.md:245`
   - `docs/审计-core契约横向重叠-2026-11-30.md:151`
   - `docs/锚点/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:35`
   - `docs/锚点/实现-U6半屏常数单一源收口-v2-2026-11-30.md:64`

**死常数判定**：生产层零消费，属「生产死常数 + 测试钉值引用」。

**Q-731 结论复核**：`docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:74` 记「生产消费点：0（仅测试断言 0.12f）」。本单实测复核：**该结论成立，未发现被漏判的生产消费点**；无高优先纠正项。需细化的一点：严格说存在 1 处测试消费（非零引用全仓），但它不构成生产接线。

## 三、Q2 规格原文（sed 逐字摘出，前后各 10 行，不许转述）

命令：`sed -n '188,205p' docs/规格-设计-星空天象层-候选A.md`，实测原文（行号为磁盘当前版本）：

```
188: 17. 理由：16/14 是在 14sp 门槛之上的最小可用阶梯，不新造 15sp 这类无出处字号。
189:
190: 间距与圆角（全部引既有常量，不新造）：
191:
192: 18. 星名标签距星点 8dp（`ComponentPalette.BUBBLE_GAP_DP` 同值）。
193: 19. 可点标签触达 ≥48dp×48dp（`机制-观感UX验收-回执.md第 44 行` UX-03：可点文件内 `size/minHeight/minWidth` <48dp 即 FAIL 候选）；视觉标签只有 14sp 高，热区用透明外扩到 48dp。
194: 20. 顶部「星官/星座」竖排切换条：宽 48dp（热区），视觉条 28dp 宽。
195: 21. 右上「天外/地上」同 48dp 热区。
196: 22. Sheet 顶部圆角 20dp（`SHEET_RADIUS_DP`）。
197: 23. 星名印式小方框圆角 2dp（刻意的"硬"，像印章，不套 16dp 卡片圆角）。
198: 24. 列表 `spacedBy` 8dp（UX-03 下限）。
199: 25. Sheet 三段高度 30% / 60% / 90%（`SHEET_DETENT_LOW/MID/HIGH`），关闭阈值 0.12（`SHEET_LOW_OVERSHOOT`）。
200:
201: 宿主拆分的尺寸理由：
202:
203: 26. `GlobeScreenHost.kt` 实测 603 行 > 600（`机制-总控必读.md第 157 行` 第 5 条：新增文件 ≤600 行是先决条件）。星空绘制落 `SkyCanvasRenderer.kt`（≤400 行，内部再拆三个私有 renderer），宿主净增 ≤5 行。
204: 27. 理由：不拆则 S4 lint 与 oversized 债务棘轮必红，且"为过门禁先拆再加"是项目明确允许路径。
205:
```

补充 grep 实测：`SHEET_CLOSE_THRESHOLD_RATIO` 在规格文档零命中；规格全文 `0.12` 另见于 `:227`（网格 alpha 0.12）、`:292`（光晕半径倍率 0.12），与本常数无关。

**规格未定义项（如实写，不反推）**：

- 规格第 25 条只写「关闭阈值 0.12（`SHEET_LOW_OVERSHOOT`）」，**未定义**该 0.12 是「绝对关闭比例阈值」还是「相对低段锚点的超调余量」，未给判定式公式。
- 规格未登记 `SkyParams.SHEET_CLOSE_THRESHOLD_RATIO` 这一符号名；规格挂名的符号是 `SHEET_LOW_OVERSHOOT`。
- 止损声明：规格没写「绝对阈值」，本报告不把注释字面反推成规格口径；SkyParams 注释所写「阈值」属实现自定措辞。

## 四、Q3 两者语义是否同源

### 4.1 对照常数实测（`ComponentPalette.kt:125-150`）

```
129:     // ─────────────────────────── BottomSheet 三段高度（占屏高比例） ───────────────────────────
131:     /** 低段 30% */
132:     const val SHEET_DETENT_LOW: Float = 0.30f
134:     /** 中段 60%（人物详情 / 气泡详情默认）；单一源 core [SheetHostContract.Contract.MAX_HEIGHT_FRACTION] */
135:     const val SHEET_DETENT_MID: Float = SheetHostContract.Contract.MAX_HEIGHT_FRACTION
137:     /** 高段 90% */
138:     const val SHEET_DETENT_HIGH: Float = 0.90f
140:     /**
141:      * 低段超调量：`fraction < SHEET_DETENT_LOW - SHEET_LOW_OVERSHOOT` 视为关闭；
142:      * 与 core `Contract.DISMISS_THRESHOLD=0.15f`（半屏关闭阈值）语义不同，禁混用。
143:      */
144:     const val SHEET_LOW_OVERSHOOT: Float = 0.12f
```

消费判定式实测（`InkBottomSheet.kt:60-71`）：

```
60:     /**
61:      * 是否关闭：拖出高度低于低段阈值，或下拉速度足够快。
62:      * @param fraction 当前高度占屏比例
63:      * @param velocityPxPerSec 垂直下拉速度（正值向下）
64:      */
67:     fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
68:         val low = fractions.first()
69:         return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
70:             (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
71:     }
```

口径拆解：`SHEET_LOW_OVERSHOOT` 是**相对低段锚点的超调余量**；低段锚点 `low = 0.30f`，判定式 `fraction < 0.30f − 0.12f = 0.18f` 视为关闭。0.12f 参与的是减法余量，不是绝对比较线。

### 4.2 星空层一侧实测

- `SkyParams.kt:202-203` 注释「Sheet 关闭阈值 0.12（§五.7）」，取值 `0.12f`。
- 全仓 main 无任何判定式引用该常数；`SkySheet.kt` 内无 `fraction` / 拖拽阈值比较：`:192` `onDismiss: () -> Unit`、`:266` `.clickable(onClick = onDismiss)`，关闭只是宿主回调回传，组件自身不跑阈值判定。
- 同族常数消费情况：`SHEET_SOURCE_FONT_SP`（`SkyAttribution.kt:54/77`）、`SHEET_BODY_FONT_SP`（`SkyCanvasRenderer.kt:200/204`）有生产消费；`SHEET_DETENT_FRACTION_1/2/3`、`LIST_SPACING_DP`、`SHEET_CLOSE_THRESHOLD_RATIO` 在 main 均无生产消费，仅测试钉值。

### 4.3 同源判定

- **数值**：两者同为 `0.12f`（巧合同值，已核实）。
- **代码可观察行为**：`SHEET_LOW_OVERSHOOT` 一侧有真实判定式（相对余量）；`SHEET_CLOSE_THRESHOLD_RATIO` 一侧无任何消费判定式，行为层既不可证同、也不可证异。
- **注释字面**：SkyParams 用「关闭阈值」，OVERSHOOT 用「低段超调量」；措辞口径不同。
- **规格侧**：第 25 条把这个 0.12 挂在 `SHEET_LOW_OVERSHOOT` 名下，即规格意图指向 OVERSHOOT 口径；但规格未写判定式，未登记 SkyParams 侧符号。
- **结论**：**不能判定语义同源**。现状是「数值同值、注释口径字面不同、星空层无行为可核、规格挂名 OVERSHOOT 但未定义公式」。在接线单写出星空层判定式之前，同源与否属证据缺口，不拍板。

## 五、Q4 三方案对照（适用条件 / 代价，不拍板）

### 方案 A：判为死常数，删除

- 适用条件：① 确认星空层 Sheet 关闭继续走宿主回调（现状 `SkySheet.kt:192/266`），接线单不打算在星空层自落地拖拽阈值判定；② 接受将来需要时重加；③ 删除时同步移除 `SkyContractTest.kt:100` 钉值断言，否则测试引用已删符号会编译红。
- sweep 前置（三分命中）：main 代码引用 0、测试引用 1、文档提及 7；删代码前须把测试断言一并处置，文档留档可登记不回改。
- 代价：将来星空层若要自实现拖拽关闭判定，需重加常数与判定式；删掉后规格第 25 条在星空层无符号落点，须在文档注明。
- 改坏推演：若只删 `SkyParams.kt:203` 而漏删 `SkyContractTest.kt:100`，单测编译红；若接线单实际需要该阈值，重加时口径（绝对/相对）还要再裁一次。

### 方案 B：保留但改名 / 加注释标明「与 SHEET_LOW_OVERSHOOT 无关，勿混用」

- 适用条件：常数预计近期被星空层接线单消费，但语义须与 OVERSHOOT 切开；注释写明「本值口径（绝对比例阈值或相对余量）待接线判定式确认；非 `SHEET_LOW_OVERSHOOT`，禁混用」。
- 代价：保留一个当前未被生产消费的常数，测试钉值随之保留；多一层命名与注释澄清成本；若日后查实口径就是相对余量，注释需回改、改名再翻一次。
- 改坏推演：注释若只写「勿混用」而不写未定口径，下一棒仍可能把它当 OVERSHOOT 委托；改名须同步扫 7 处文档提及与测试断言引用名。

### 方案 C：确认同语义后改名为统一符号并委托 core / components 单源

- 适用条件：① 先核规格第 25 条意图，确认星空层 0.12 就是低段超调余量；② 星空层判定式照 `fraction < low − overshoot` 相对形式落地；③ 委托后测试断言改引统一符号。
- 代价：若语义实为绝对阈值，委托会把关闭线从 `0.30 − 0.12 = 0.18f` 滑到 `0.12f`，星空层关闭手感漂移（推演依据：`docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:172` 反例三）；委托方向须先定是委托 `app ComponentPalette.SHEET_LOW_OVERSHOOT` 还是 core `Contract.DISMISS_THRESHOLD=0.15f`——两者不是同一口径，core 0.15f 是半屏绝对阈值第三套口径（`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:93`）。
- 改坏推演：未写判定式就先委托，等于把口径歧义固化进单源；core 0.15f 与 app 0.12f 混委托会直接触发既有止损线（见 `docs/验收-U6半屏常数收口-v2-2026-11-30.md:53` P4 止损）。

### 裁决回退条件（交总控裁）

- 判 A 前回查：接线单排期里星空层 Sheet 是否要自做拖拽关闭；要做则 A 不成立。
- 判 B 前回查：规格第 25 条挂名 `SHEET_LOW_OVERSHOOT` 是否意味着规格本意就是相对余量；若是，B 的隔离注释可能方向反了。
- 判 C 前回查：必须先看到星空层真实判定式（`fraction` 比较形式），没有判定式不委托。
- 证据缺口：规格未定义判定式；星空层无消费判定式；core 第三套 0.15f 口径未纳入本单对比结论。

## 六、二阶 / 三阶影响

- 直接效果：本单零改动，不影响任何运行行为。
- 二阶影响：三方案无论选哪条，都会牵动 `SkyContractTest.kt:100` 断言与 7 处历史文档提及；方案 C 还会牵动 components / core 委托方向。
- 三阶影响：若长期保留两个同值 0.12f 常数，后续接线代理易按数值误拼单源；删除则可能在星空层拖拽功能落地时返工重加。维护成本上，B 多一个未消费常数，A 少一个但留重加风险，C 收益最大但前提是口径先查实。

## 七、反例与边界

1. 边界：规格第 25 条挂名 OVERSHOOT，是否等于规格认定同源？——不能划等号：挂名只说明 0.12 出处借用 OVERSHOOT 数值，规格未给公式，判定式仍以代码落地为准。
2. 边界：测试断言钉住 0.12f，是否算「有消费」？——不算生产消费；它只锁数值，不锁语义，删常数时断言必须同步处置。
3. 边界：core `DISMISS_THRESHOLD=0.15f` 与 app `SHEET_LOW_OVERSHOOT=0.12f` 数值接近，是否可互委？——既有注释与验收止损已判不可混用（`ComponentPalette.kt:142`、`docs/验收-U6半屏常数收口-v2-2026-11-30.md:53`），本单复核维持该结论。
4. 边界：若将来星空层低段锚点不是 0.30f，相对余量公式的绝对关闭线会随之变化；绝对阈值方案则不随锚点变——两种口径在锚点调整时行为分叉。

## 八、认知成本

- 现状概念：三套关闭口径并存（app 相对余量 0.12f、core 绝对阈值 0.15f、星空层未接线 0.12f），接手人需先分清三套再判断。
- 本单未新增抽象；建议裁决后在常数注释或规格里写明口径归属，避免下一棒再做一次同源复核。

## 九、新发现问题

- `SkyParams.kt:194/197/200/191/203` 一族 Sheet 常数在 main 无生产消费，仅测试钉值——状态：待裁（登记星空层接线单 sweep，确认哪些随接线落地、哪些判死）。
- `docs/规格-设计-星空天象层-候选A.md:199` 符号名 `SHEET_LOW_OVERSHOOT` 与 `SkyParams.kt:203` 实际符号 `SHEET_CLOSE_THRESHOLD_RATIO` 不一致，规格未登记 SkyParams 侧符号——状态：待裁。
- `docs/审计-core契约横向重叠-2026-11-30.md:151` 把定义行记为 `SkyParams.kt:202`，实测定义在 `:203`——状态：已入队（随锚点 / 规格刷新单回填行号）。
- `SkyParams.kt:202` 注释锚「§五.7」，规格 §五 内条目编号为 1–27，阈值文本在第 25 条（`docs/规格-设计-星空天象层-候选A.md:199`），未见「五.7」小节标题——状态：待裁（注释锚点漂移核实）。

## 十、交接（跨模块，未动手）

- `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt` 当前工作树为 `MM`（他人未提交改动），本单未碰；其 0.12f 口径以上述磁盘版本为准。
- core `SheetHostContract.kt:93` 第三套 0.15f 口径对比属 core 契约审计域，本单仅列名，未深核。
- 历史文档 7 处提及的行号 / 符号名回填，建议归规格与锚点刷新单统一处理。

## 十一、自检命令与真实输出

```
$ grep -rn "SHEET_CLOSE_THRESHOLD_RATIO" --include=*.kt . | head -20
./app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203:    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f
./app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100:        assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)

$ sed -n '190,215p' app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt
    /** Sheet 列表 spacedBy 8dp（§五.7）。 */
    const val LIST_SPACING_DP: Float = 8f

    /** Sheet 第一段 detent 30%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_1: Float = 0.30f

    /** Sheet 第二段 detent 60%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_2: Float = 0.60f

    /** Sheet 第三段 detent 90%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_3: Float = 0.90f

    /** Sheet 关闭阈值 0.12（§五.7）。 */
    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f
    （后续 §六 派生比率段略，见磁盘原文）

$ sed -n '60,80p' app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
    /**
     * 是否关闭：拖出高度低于低段阈值，或下拉速度足够快。
     * @param fraction 当前高度占屏比例
     * @param velocityPxPerSec 垂直下拉速度（正值向下）
     */
    fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
        val low = fractions.first()
        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
            (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
    }
```

门禁实测（真实输出，基线 HEAD `3b476e05`）：

```
$ python3 data_scripts/check-report-fields.py docs/审计-SkyParams0.12口径核-2026-11-30.md docs/反思-审计-SkyParams0.12口径核-2026-11-30.md
PASS docs/审计-SkyParams0.12口径核-2026-11-30.md
PASS docs/反思-审计-SkyParams0.12口径核-2026-11-30.md
REPORT-FIELDS: PASS（2 份，0 份不合格）
rc=0

$ python3 data_scripts/check-report-receipt.py docs/审计-SkyParams0.12口径核-2026-11-30.md docs/反思-审计-SkyParams0.12口径核-2026-11-30.md
PASS docs/审计-SkyParams0.12口径核-2026-11-30.md
PASS docs/反思-审计-SkyParams0.12口径核-2026-11-30.md
REPORT-RECEIPT: PASS（2 份报告均含守则回执块）
rc=0

$ python3 data_scripts/check-problem-finding.py docs/审计-SkyParams0.12口径核-2026-11-30.md docs/反思-审计-SkyParams0.12口径核-2026-11-30.md
PROBLEM-FINDING: PASS（现行通过 2 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
rc=0
```

另跑锚点卡守卫 `python3 data_scripts/check-anchor-card.py docs/审计-SkyParams0.12口径核-2026-11-30.md`：PASS=1 FAIL=0（报告文件名无缺陷号，按规则豁免），rc=0。
