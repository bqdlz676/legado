锚点卡：docs/锚点/修复-SkyParams0.12口径隔离-2026-11-30.md

# 修复 · SkyParams 0.12f 常数口径隔离（裁决 B，2026-11-30）

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f；docs/机制-文档子代理必读.md=1ff00f6633c3
- 逐字引用 1：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 3：「**自己摘要原文**：任务书给的规格/原文/切片必须逐字对待，不许压缩、不许改写、不许"我理解大意是"。」（docs/机制-子代理必读.md:34）
- 适用条款：R57 一条缺陷一单（只隔离本常数，未顺手改同族死常数）；文件域独占（仅改 `SkyParams.kt` 注释，未碰 `ComponentPalette.kt` / 规格 / core / 测试）；禁 git 写操作（未 add/commit/push）；禁本地编译（未跑 gradle/kotlinc）；原文逐字对待不转述；W6 锚点漂移（采用不增行写法，定义行保持 `:203`）。

## 一、任务与范围

- 任务首行：按裁决 B 落地 SkyParams 0.12f 常数隔离（改名或加注释，值不动）。
- 基线 HEAD：`c41927da0f90`（`git rev-parse --short=12 HEAD` 实测；开工时上一棒为 `00a6b55b`，共享工作树被他棒推进到 `c41927da0f90`）。
- 待处置对象：`app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203` `SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`。
- 裁决 B：保留常数，不委托、不删除；改名对齐规格口径或只加注释，取决于规格 `:199` 是「引用 ComponentPalette 的 `SHEET_LOW_OVERSHOOT`」还是「给星空层单独定义」。
- 改动清单：仅 `SkyParams.kt:202` 一行注释被替换；`SkyParams.kt:203` 定义行原样保留；`SkyContractTest.kt` 未改（未改名，引用无需同步）。未改 `ComponentPalette.kt`、规格文档、core。
- 未验证项：未编译、未跑单测、未上真机；符号门禁限定本单两文件扫描 PASS，全仓 `--changed` 口径存在 4 处他棒在途 PACKAGE（见第五节），非本单引入。

## 二、规格原文逐字判读（决定改名还是只加注释）

命令：`sed -n '195,203p' docs/规格-设计-星空天象层-候选A.md`，磁盘原文逐字：

```
195: 21. 右上「天外/地上」同 48dp 热区。
196: 22. Sheet 顶部圆角 20dp（`SHEET_RADIUS_DP`）。
197: 23. 星名印式小方框圆角 2dp（刻意的"硬"，像印章，不套 16dp 卡片圆角）。
198: 24. 列表 `spacedBy` 8dp（UX-03 下限）。
199: 25. Sheet 三段高度 30% / 60% / 90%（`SHEET_DETENT_LOW/MID/HIGH`），关闭阈值 0.12（`SHEET_LOW_OVERSHOOT`）。
200:
201: 宿主拆分的尺寸理由：
202:
203: 26. `GlobeScreenHost.kt` 实测 603 行 > 600（`机制-总控必读.md第 157 行` 第 5 条：新增文件 ≤600 行是先决条件）。星空绘制落 `SkyCanvasRenderer.kt`（≤400 行，内部再拆三个私有 renderer），宿主净增 ≤5 行。
```

判读依据（三条，均可回源）：

1. 段首口径 `docs/规格-设计-星空天象层-候选A.md:190`：「间距与圆角（全部引既有常量，不新造）。」本节定位是**引用既有常量**，不是给星空层新造符号。
2. `:199` 挂名的 `SHEET_DETENT_LOW/MID/HIGH`、`SHEET_LOW_OVERSHOOT` 与 `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:132/135/138/144` 的公开常量名逐字一致；`SHEET_LOW_OVERSHOOT` 全仓定义仅 `ComponentPalette.kt:144` 一处（grep 实测），规格未登记任何 SkyParams 侧符号名。
3. 但规格 `:199` 只挂名符号、**未写判定式公式**，未定义该 0.12 是「绝对关闭比例阈值」还是「相对低段锚点的超调余量」（沿用审计 `docs/审计-SkyParams0.12口径核-2026-11-30.md:80` 结论）。

**分支判定**：规格是在**引用** ComponentPalette 既有常量名，并未给星空层单独定义一个新符号；按裁决 B 分支 B1 —— **不改名，只加隔离注释**。若改名为 `SHEET_LOW_OVERSHOOT`，会在星空层与半屏两个域共用同名，正是裁决提示要避免的「两个域共用名」。

**止损复核（未触发删除）**：逐字判读未证明「星空层根本不该有自己这一份」。规格挂名 ≠ 公式认定：语义口径（绝对阈值 / 相对余量）证据缺口仍在，委托会把手感从 `0.30f − 0.12f = 0.18f` 关闭线漂到 `0.12f`（沿用 `docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:172` 反例三）。故按总控裁决 B 保留常数并隔离；是否应删 / 应委托属待裁项，交总控复核，本单未自行删除。

## 三、改动清单（文件:行 + before/after）

### 3.1 `app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:202`

before：

```
    /** Sheet 关闭阈值 0.12（§五.7）。 */
    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f
```

after：

```
    /** Sheet 关闭阈值，值 0.12f（§五.7）。隔离：与 ComponentPalette.kt:144 SHEET_LOW_OVERSHOOT 数值同为 0.12f 但域不同（星空层 Sheet vs 半屏 Sheet），禁混用；当前零生产消费，仅 SkyContractTest.kt:100 钉值；将来接线须先回规格 §五.7 确认语义（绝对阈值 / 相对余量）。 */
    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f
```

- 定义行 `:203` 一字未动：`const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`，值仍 `0.12f`。
- 注释四要素逐条落位：
  - ① 值 `0.12f`：「值 0.12f」「数值同为 0.12f」。
  - ② 域不同禁混用：「与 `ComponentPalette.kt:144` `SHEET_LOW_OVERSHOOT` 数值同为 0.12f 但域不同（星空层 Sheet vs 半屏 Sheet），禁混用」。
  - ③ 零生产消费：「当前零生产消费，仅 `SkyContractTest.kt:100` 钉值」。
  - ④ 接线回规格：「将来接线须先回规格 §五.7 确认语义（绝对阈值 / 相对余量）」。
- 对照常数落点（未改，仅注释引用）：`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144` `const val SHEET_LOW_OVERSHOOT: Float = 0.12f`，其生产消费点 `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69`。

### 3.2 测试文件（未改）

- `app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100`：`assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)`。本单未改名，断言引用名保持有效，未做改动。

## 四、grep / sed 回证（真实输出）

### 4.1 `sed -n '190,215p' SkyParams.kt`（改后）

```
    /** Sheet 列表 spacedBy 8dp（§五.7）。 */
    const val LIST_SPACING_DP: Float = 8f

    /** Sheet 第一段 detent 30%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_1: Float = 0.30f

    /** Sheet 第二段 detent 60%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_2: Float = 0.60f

    /** Sheet 第三段 detent 90%（§五.7）。 */
    const val SHEET_DETENT_FRACTION_3: Float = 0.90f

    /** Sheet 关闭阈值，值 0.12f（§五.7）。隔离：与 ComponentPalette.kt:144 SHEET_LOW_OVERSHOOT 数值同为 0.12f 但域不同（星空层 Sheet vs 半屏 Sheet），禁混用；当前零生产消费，仅 SkyContractTest.kt:100 钉值；将来接线须先回规格 §五.7 确认语义（绝对阈值 / 相对余量）。 */
    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f

    // ─────────────────────────── §六 叠加层派生比率（token 解析归接线单）───────────────────────────
```

### 4.2 `grep -rn "SHEET_CLOSE_THRESHOLD_RATIO" --include=*.kt .`（改后）

```
./app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203:    const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f
./app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100:        assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)
```

改前同为这 2 处（定义 1 + 测试钉值 1），改后命中数、符号名、行号均未变。

### 4.3 行数 / 字节 / 文档锚点计数

- 改前：`272` 行 / `13164` 字节；改后：`272` 行 / `13455` 字节（`wc -lc` 实测）。行数不变，字节 +291（注释文本增量）。
- `git diff --numstat`：`1  1  app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt`（同行替换，+1/−1）。
- `grep -rn "SkyParams.kt:" docs/ | wc -l`：改前 `82`；改后全仓 `92`，其中本单三份新文档自身新增 `10` 处（主报告 6 / 锚点卡 3 / 反思 1）；排除本单新文档后旧文档仍为 `82`，行号零漂移。

### 4.4 `git diff --stat`（限定本单两文件）

```
 .../main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt    | 2 +-
 1 file changed, 1 insertion(+), 1 deletion(-)
```

`SkyContractTest.kt` 未出现在 diff 中（未改名，无需同步）。工作树另有大量他棒在途改动，本单 `git status` 仅 `SkyParams.kt` 为本人改动；未对他棒文件做任何删改。

## 五、门禁脚本（真实输出）

### 5.1 `python3 data_scripts/kotlin-syntax-lint.py`（本单两文件）

改前：`KOTLIN-LINT: PASS（2 个文件）` rc=0；改后：

```
KOTLIN-LINT: PASS（2 个文件）
rc=0
```

### 5.2 `python3 data_scripts/check-symbol-existence.py`

限定本单两文件扫描（`analyze(root, changed_files=<本单2文件>)`，定义索引仍全仓构建）：

```
SYMBOL-EXISTENCE(限定本单2文件): NODEF 0 / ARITY 0 / PACKAGE 0, files 2 calls 228
rc=0
```

全仓 `--changed` 口径基线即 FAIL，4 处 PACKAGE 全在他棒在途文件，与本单无关：

```
  PACKAGE app/src/main/java/io/legado/app/help/artifact/provider/RegistryEntityProvider.kt:6 ...
  PACKAGE app/src/main/java/io/legado/app/help/bubble/ArtifactBubbleProvider.kt:8 ...
  PACKAGE app/src/test/java/io/legado/app/help/bubble/ArtifactBubbleProviderTest.kt:7 ...
  PACKAGE app/src/test/java/io/legado/app/ui/map/crossing/engine/CrossingV1BaselineTest.kt:13 ...
SYMBOL-EXISTENCE: FAIL（改动面扫描 246 文件，调用 17472 处，NODEF 0 / ARITY 0 / PACKAGE 4 ...）
```

本单两文件未出现在上述任何 PACKAGE / NODEF / ARITY 命中里；NODEF 0、ARITY 0。4 处他棒 PACKAGE 不属本单文件域，未动手修。

## 六、漂移清单（W6）

- 行号漂移：**零**。注释与定义仍各占 1 行，定义行保持 `SkyParams.kt:203`，注释行保持 `:202`；全部 `:202` / `:203` 历史锚点行号继续有效。
- 写法选择：采用「不增行」方案（四要素追加到既有单行 KDoc 行末），避免在被 82 处文档锚点引用的文件里插行批量打偏行号（W6 事故 D-14 口径）。
- 文本漂移（行号未漂、引文已旧，4 处历史记录）：以下历史文档逐字引用了旧注释字面 `Sheet 关闭阈值 0.12（§五.7）`，现行注释文本已替换；按文件域独占规矩未回改历史报告，登记随锚点 / 规格刷新单回填：
  - `docs/修复-口径刷新-U6遗留符号与行号-2026-11-30.md:74`
  - `docs/审计-SkyParams0.12口径核-2026-11-30.md:122`、`:213`
  - `docs/锚点/审计-SkyParams0.12口径核-2026-11-30.md:16`

## 七、二阶 / 三阶影响

- 直接效果：仅注释文字变更，无运行行为变化；常数名、值、类型、可见性均未动。
- 二阶影响：注释把「同值不同域、禁混用、零消费、接线先回规格」四件事写进契约层，下一棒接线代理在落地星空层拖拽关闭判定式前，可从注释直接读到隔离边界；`SkyContractTest.kt:100` 钉值断言不受影响。
- 三阶影响：多保留一个当前未被生产消费的常数（审计 §五方案 B 既有代价）；若日后查实口径就是相对余量，注释与命名需再回改。本单不委托、不删除，未把口径歧义固化进单源。

## 八、反例与边界（自查反例 / 改坏推演）

1. 改坏推演一：若本单把常数改名成 `SHEET_LOW_OVERSHOOT`，会与 `ComponentPalette.kt:144` 跨域同名，后续代理易按同名误拼单源，把相对余量当绝对阈值委托 → 关闭线 `0.18f` 滑到 `0.12f`。本单未改名，规避此路径。
2. 改坏推演二：若接线单未回规格确认语义，直接把本常数委托给 `ComponentPalette.SHEET_LOW_OVERSHOOT` 或 core `Contract.DISMISS_THRESHOLD=0.15f`，两套口径混委托会触发既有止损线。注释第④要素已要求接线前先回规格 §五.7。
3. 边界：规格 `:199` 挂名 OVERSHOOT 是否等于认定同源？——不等于；挂名只说明数值出处借用，规格未给判定式（沿用审计 `docs/审计-SkyParams0.12口径核-2026-11-30.md:170`）。本单注释明确写「语义待接线确认」，不反推成规格已定绝对阈值。
4. 边界：测试钉值 `SkyContractTest.kt:100` 只锁数值 `0.12f`，不锁语义；它不算生产消费，后续删 / 委托时常量与断言须一并处置。
5. 边界：core `SheetHostContract.kt:93` 第三套 `DISMISS_THRESHOLD=0.15f` 与 app `0.12f` 数值接近但口径不同，既有注释与验收止损已判不可混用，本单复核维持。

## 九、认知成本

- 现状仍是三套关闭口径并存（app 相对余量 `0.12f`、core 绝对阈值 `0.15f`、星空层未接线 `0.12f`）。本单未新增概念或抽象，只在星空层常数注释里写清域边界与待确认项，接手人读注释即可分辨三套，无需先翻历史审计。
- 命名保持 `SHEET_CLOSE_THRESHOLD_RATIO`（实现自定措辞，绝对阈值口径尚未被规格证实）；语义落定后是否更名，归接线单裁决。

## 十、新发现问题（交接，未动手）

1. 历史文档 4 处引用旧注释字面文本（见第六节清单），行号未漂但引文已旧 —— 已入队（归锚点 / 规格刷新单统一回填，非本单文件域）。
2. 注释锚「§五.7」与规格实际条目（第 25 条，`docs/规格-设计-星空天象层-候选A.md:199`）编号对应关系未见「五.7」小节标题 —— 待裁（随接线单回规格核实，本单按任务书保留 §五.7 锚写）。
3. 同族 `SHEET_DETENT_FRACTION_1/2/3`、`LIST_SPACING_DP` 在 main 亦无生产消费，仅测试钉值 —— 待裁（归星空层接线单 sweep，确认随接线落地或判死，本单未顺手处理）。
4. core `SheetHostContract.kt:93` 第三套 `0.15f` 口径横向对比属 core 契约审计域 —— 待裁（本单仅列名，未深核）。
5. `docs/索引-文档.md` / `docs/索引-机制.md` 的 GEN 块未随本单三份新文档回写 —— 已入队（归索引刷新单；沿用前序审计单先例，本单不碰共享索引文件，避免把他棒在途未跟踪文档一并带入 GEN 块）。

## 十一、未验证项

- 未编译、未跑单测、未上真机；测试断言行为未在 CI 复跑（沙箱禁本地编译）。
- 全仓 symbol-existence 的 4 处他棒 PACKAGE 未由本单核实与处置；本单结论仅限两文件限定扫描 PASS。
- 规格 §五.7 小节标题是否存在、注释锚点是否需改写为「第 25 条」，未在本单回规格深核。

## 十二、结论

**总结论：PASS。** 裁决 B 落地：常数保留、未委托、未删除、未改名；值仍 `0.12f`；注释四要素齐全；采用不增行写法，定义行 `:203` 零行号漂移；本单两文件 kotlin-syntax-lint PASS、限定 symbol-existence PASS（NODEF/ARITY/PACKAGE 均 0）。
