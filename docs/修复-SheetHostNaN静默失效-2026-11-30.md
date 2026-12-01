# 修复报告 · SheetHostContract.shouldDismiss NaN 静默失效（穷举全部入口一次性加守卫，2026-11-30）

锚点卡：`docs/锚点/修复-SheetHostNaN静默失效-2026-11-30.md`

- 必读文件：`docs/机制-子代理必读.md`，sha256 前 12 位：`393f2d9f249f`
- 必读逐字引用三条（回源 `docs/机制-子代理必读.md`）：
  1. L19：「1. **改前/改后代码对照**（逐处：文件:行号 + before + after）。」
  2. L20：「2. **grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」
  3. L22：「4. **未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」

总结论：**守卫已落地，四闸静态机检全 PASS；编译与单测真值待云端 CI，本单未跑 gradle / kotlinc / 单测。** 本单只改白名单两件源码：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`（守卫）+ `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`（同步断言）；判定式比较符号、阈值常数、`coerceIn` 区间一字未改。

## 一、任务与范围

- 任务首行（逐字）：修 SheetHostContract.shouldDismiss 的 NaN 静默失效缺陷（穷举全部入口一次性加守卫）。
- 三条绝对路径：
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`（守卫落地件）
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`（同步断言件）
  - `/home/user/Doubao/chats/38454122521460994/legado/docs/实现-SheetHostNaN与Clamp边界测试-2026-11-30.md`（Q-738 现状锁来源，只读）
- 文件域（独占，只这两件源码 + 本单三份文档）：
  - `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`
  - `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`
  - `docs/修复-SheetHostNaN静默失效-2026-11-30.md`（本报告）
  - `docs/锚点/修复-SheetHostNaN静默失效-2026-11-30.md`（锚点卡）
  - `docs/反思-修复-SheetHostNaN静默失效-2026-11-30.md`（反思）
- 开工基线 `git status --porcelain -- core/`（实测，并行代理改动不碰不提交）：
  ```
   M core/src/main/java/io/legado/app/core/component/ComponentInteractionContract.kt
  MM core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
  MM core/src/test/java/io/legado/app/core/component/ComponentInteractionContractTest.kt
  D  core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt
  MM core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt
  D  core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
  ?? core/src/test/java/io/legado/app/core/compute/
  ?? core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
  ```
  其中 `SheetHostContract.kt` / `SheetHostContractTest.kt` 的 `MM` 含开工前既有未提交改动（Q-731 注释行号订正、上一单追加用例），本单只在其上叠加守卫与断言改写。

## 二、缺陷定性（Q-738，🔴 真 bug）

`coerceIn` 对 **±Infinity 有效**（+Inf → 夹到上界 0.60f，-Inf → 夹到下界 0f）；但对 **`Float.NaN` 无效**：`Float.coerceIn` 内部用 `<` / `>` 比较，NaN 与任何值比较恒为 false，两支都不成立，NaN 原样返回。于是 NaN 原样落进 `progress`；判定式里 `NaN < x` / `NaN > x` 同样恒 false，两支全 false → 判定式恒 false → **快甩也永不关闭**，无报错、无日志，静默失效。

## 三、穷举清单（全部接收外部浮点并用于比较/运算/夹持的位置）

穷举方式：通读生产件全文，扫全部 `coerceIn`、比较运算符（`<` `>`）、加减乘除运算与 `HostAction` 浮点字段。代码内**无任何浮点算术（`+ - * /`）**；夹持两处、比较两处，连同动作字段一并列清单如下。

- **候选 1 · `Drag.fraction`（:159 夹持入库）**：`action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION)` 结果写进 `state.progress`。NaN 穿透 `coerceIn` 污染进度字段，并流向下一次 `Release` 判定。**已加守卫**：NaN 坏帧丢弃，进度保留上一合法值（见 §四-A）。
- **候选 2 · `Drag.velocityPxPerSec`（:61 字段）**：动作类型声明了该浮点字段，但 `reduce` 的 Drag 分支内**从未读取**它——不参与夹持、比较、运算，本文件内无作用面。**排查结论：不设守卫**（加了也是死检查）；登记在此以备后续若 Drag 分支消费该字段时补守。
- **候选 3 · `Release.velocityPxPerSec`（:171 传入 `shouldDismiss`）**：进入判定式第二支 `velocityPxPerSec > DISMISS_VELOCITY_PX_PER_SEC`。**已加守卫**：`shouldDismiss` 前置 NaN 短路（见 §四-B）。
- **候选 4 · `shouldDismiss.fraction`（= `state.progress`，:205 夹持、:206/:207 比较）**：含从候选 1 漏进来的历史 NaN 进度。**已加守卫**：前置 NaN 短路。
- **候选 5 · `shouldDismiss.velocityPxPerSec`（:207 比较）**：与候选 3 同一入参。**已加守卫**：前置 NaN 短路。

排查过的其它候选面：`Open` / `Close` / `BackPressed` 三个动作不读任何浮点；`HostState.progress` 在 reducer 内只由 `1f` / `0f` / Drag 夹持值 / 回弹 `1f` 写入，外部浮点唯一入口是 `HostAction` 的两个动作字段；`Contract` 三个常数是编译期字面量，不接收外部输入。**已穷举，进入本契约的 NaN 入口即候选 1 / 3 / 4 / 5 四处，全部已守；候选 2 无作用面。**

## 四、守卫落地（文件:行 + before/after）

### 四-A · Drag 分支：NaN fraction 坏帧丢弃（生产件 :154）

before（原 :154）：

```kotlin
        is SheetHostContract.HostAction.Drag ->
            if (!state.open) {
                SheetHostContract.ReduceResult(state, consumeBack = false)
            } else {
```

after：

```kotlin
        is SheetHostContract.HostAction.Drag ->
            if (!state.open || action.fraction.isNaN()) { // !open 早退；fraction 为 NaN 的坏帧丢弃，进度保留上一合法值（coerceIn 对 NaN 无效，不入库污染状态）
                SheetHostContract.ReduceResult(state, consumeBack = false)
            } else {
```

- 守卫语义：NaN 帧与 `!open` 早退同构——**不采用该坏样本，`state` 原样返回**，进度保留上一合法值，不把 NaN 写进 `progress`。
- 为什么不把 NaN 归一到 `0f`：归一到下界等价于「把坏帧当成拖到底部」，后续 `Release(0f)` 走 `0f < 0.15f` 会误判关闭，与「保守不误关」的口径相反；丢弃坏帧是最小侵入、最保守的兜底。
- 零增行：条件行原地改写，尾注释沿用本文件既有行尾注释风格（参 :148 / :177），不抬高后续锚点行号。

### 四-B · `shouldDismiss`：双参 NaN 前置短路（生产件 :201-203）

before（原 :201-203）：

```kotlin
    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
        val c = SheetHostContract.Contract
        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
```

after：

```kotlin
    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
        // NaN 守卫：coerceIn 对 NaN 夹持无效、NaN 与任何值比较恒 false；NaN 视为不可关闭（保守短路 false，不误关，与未打开态早退同口径）。
        if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false
        val c = SheetHostContract.Contract
        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
```

- 守卫语义（选推荐方案）：`fraction.isNaN() || velocityPxPerSec.isNaN() -> return false`，即 **NaN 视为不可关闭**。与现有「未打开态早退 false」同一保守口径：宁可保持展开，绝不因坏样本误关。
- 未选备选（NaN 先归一 0f 再走判定）：该方向会让 NaN 落到低段阈值以下而「应关闭」，误关风险大，任务书已标为风险方向；源码结构不构成不可行推荐方案的理由，故采用推荐方案。
- 硬约束守住：未改判定式比较符号（`<` / `>` 原样）、未改阈值（0.15f / 600f / 0.60f 原样）、未改 `coerceIn(0f, MAX_HEIGHT_FRACTION)` 区间；`±Inf` 既有路径（Inf 速度关闭 / -Inf 速度回弹）一行未动。

### 四-C · 守卫实现细节自查

- `.isNaN()` 为实例方法调用写法（`action.fraction.isNaN()` / `fraction.isNaN()`），未写成 `Float.isNaN(x)` 静态调用，避开测试源陷阱 R2（`check-test-source.py` 实扫零命中）。
- 未新增公开 `fun` / `class` / 抽象；`shouldDismiss` 仍为 `private`，无新公开入口需要接线自证。

## 五、测试断言同步改写（Q-738 三条「NaN 现状锁」→ 锁修复后正确行为）

测试计数改前改后均为 **19**（只改 3 条内容，未增删用例）。以下贴改前改后原文对照。

### 五-1 · Drag 入口（原测试名 `非数字占屏比例不被夹持原样进入进度`）

before：

```kotlin
    @Test
    fun `非数字占屏比例不被夹持原样进入进度`() {
        // 〔缺陷〕NaN fraction：coerceIn 两支比较均 false，NaN 原样进入进度字段。
        val state = openState(listOf("action", "cast"))
        val result = SheetHostReducer.reduce(state, HostAction.Drag(Float.NaN, 0f))

        assertTrue("非数字占屏比例当前原样进入进度", result.next.progress.isNaN())
        assertEquals("非数字拖拽槽位原样", listOf("action", "cast"), result.next.contentSlots)
    }
```

after：

```kotlin
    @Test
    fun `非数字占屏比例坏帧被丢弃进度保留上一合法值`() {
        // 〔修复后行为·原锁缺陷〕NaN fraction：coerceIn 两支比较均 false，无法夹持；
        // 守卫在 Drag 分支丢弃该坏帧，进度保留上一合法值（openState 的 1f），不把 NaN 入库污染状态。
        val state = openState(listOf("action", "cast"))
        val result = SheetHostReducer.reduce(state, HostAction.Drag(Float.NaN, 0f))

        assertEquals("非数字占屏比例坏帧不得入库污染进度", 1f, result.next.progress, 1e-6f)
        assertTrue("坏帧丢弃后保持展开", result.next.open)
        assertEquals("非数字拖拽槽位原样", listOf("action", "cast"), result.next.contentSlots)
    }
```

- 断言口径变化：原锁「`progress.isNaN() == true`」（缺陷现状）→ 新锁「`progress == 1f`（上一合法值）且保持展开、槽位原样」。测试名同步改为新语义；新名不含 JVM 非法字符（`.` `:` `[` `]` `/` `;` `<` `>`）。

### 五-2 · NaN 进度经 Release（测试名保留 `非数字进度松手即使快甩也不关闭`）

before：

```kotlin
    @Test
    fun `非数字进度松手即使快甩也不关闭`() {
        // 〔缺陷〕progress=NaN 且下甩速度 900 px/s（远超 600 阈值）：判定式两支
        // 对 NaN 均为 false，结果不关闭——静默永不关闭，本用例锁住该现状待修复单。
        val nanState = HostState(
            open = true,
            progress = Float.NaN,
            closable = true,
            contentSlots = listOf("pronunciation"),
        )
        val result = SheetHostReducer.reduce(nanState, HostAction.Release(900f))

        assertTrue("非数字进度现状下即使快甩也不关闭", result.next.open)
    }
```

after：

```kotlin
    @Test
    fun `非数字进度松手即使快甩也不关闭`() {
        // 〔修复后行为·原锁缺陷〕progress=NaN 且下甩速度 900 px/s（远超 600 阈值）：
        // shouldDismiss 前置 NaN 守卫短路返回 false，视为不可关闭；不再依赖「比较恒 false」
        // 的缺陷成因。未达标回弹全升锚点。
        val nanState = HostState(
            open = true,
            progress = Float.NaN,
            closable = true,
            contentSlots = listOf("pronunciation"),
        )
        val result = SheetHostReducer.reduce(nanState, HostAction.Release(900f))

        assertTrue("非数字进度守卫短路后即使快甩也不关闭", result.next.open)
        assertEquals("未达标回弹到全升锚点", 1f, result.next.progress, 1e-6f)
    }
```

- 断言方向不变（仍不关闭），但成因从「比较恒 false 的缺陷」改为「守卫短路 false」；补锁回弹进度 `1f`。

### 五-3 · NaN 速度（测试名保留 `非数字速度中段松手不关闭`）

before：

```kotlin
    @Test
    fun `非数字速度中段松手不关闭`() {
        // 〔缺陷〕中段高度 0.40f、velocity=NaN：第二支 `NaN > 600f` 为 false，
        // 判定式不成立，保持展开。锁住现状。
        var state = openState(listOf("shuowen"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.40f, 0f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(Float.NaN))

        assertTrue("非数字速度现状下不关闭", result.next.open)
    }
```

after：

```kotlin
    @Test
    fun `非数字速度中段松手不关闭`() {
        // 〔修复后行为·原锁缺陷〕中段高度 0.40f、velocity=NaN：shouldDismiss 前置
        // NaN 守卫短路返回 false，视为不可关闭，保持展开并回弹全升锚点。
        var state = openState(listOf("shuowen"))
        state = SheetHostReducer.reduce(state, HostAction.Drag(0.40f, 0f)).next
        val result = SheetHostReducer.reduce(state, HostAction.Release(Float.NaN))

        assertTrue("非数字速度守卫短路后不关闭", result.next.open)
        assertEquals("未达标回弹到全升锚点", 1f, result.next.progress, 1e-6f)
    }
```

### 五-4 · 分区注释同步

测试文件 NaN/Inf 分区头注释由「缺陷锁现状·标红 / 修复需另派单」改为「修复后口径·原锁缺陷」，写明 Drag 丢坏帧、`shouldDismiss` 短路 false 的新口径。

## 六、grep / 机检证据（真实输出）

### 六-1 · 生产件 grep（改前 → 改后）

改前命令：`grep -n "coerceIn\|shouldDismiss\|isNaN" core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

```
16: * - 判定式：`HalfSheetModel.kt:80-84`（`shouldDismiss`）。
159:                        progress = action.fraction.coerceIn(
171:            } else if (shouldDismiss(state.progress, action.velocityPxPerSec)) {
201:    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
203:        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
```

改后同命令：

```
16: * - 判定式：`HalfSheetModel.kt:80-84`（`shouldDismiss`）。
154:            if (!state.open || action.fraction.isNaN()) { // !open 早退；fraction 为 NaN 的坏帧丢弃，进度保留上一合法值（coerceIn 对 NaN 无效，不入库污染状态）
159:                        progress = action.fraction.coerceIn(
171:            } else if (shouldDismiss(state.progress, action.velocityPxPerSec)) {
201:    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
202:        // NaN 守卫：coerceIn 对 NaN 夹持无效、NaN 与任何值比较恒 false；NaN 视为不可关闭（保守短路 false，不误关，与未打开态早退同口径）。
203:        if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false
205:        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
```

### 六-2 · `sed` 核 `shouldDismiss` 改后全段

命令：`sed -n '201,208p' core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

```
201:    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
202:        // NaN 守卫：coerceIn 对 NaN 夹持无效、NaN 与任何值比较恒 false；NaN 视为不可关闭（保守短路 false，不误关，与未打开态早退同口径）。
203:        if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false
204:        val c = SheetHostContract.Contract
205:        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
206:        return clamped < c.DISMISS_THRESHOLD ||
207:            (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)
208:    }
```

### 六-3 · 测试计数

命令：`grep -n "@Test" core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt | wc -l` → **19**（改前 19，改后 19）。

### 六-4 · `git diff --stat`（本单域）

本单两文件 `git diff --numstat`：

```
11  9  core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
175 0  core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt
```

- 生产件 `11 9` 中含开工前既有 Q-731 注释行号订正（基线 `8 8`，纯注释源头行号文字）；本单生产件净增：Drag 条件行 1 行改写（+行尾注释）、`shouldDismiss` 新增注释 1 行 + 守卫 1 行。
- 测试件 `175 0` 含上一单未提交的追加用例；本单只改写其中 3 条断言与分区注释，未增删用例。
- 全工作区 `git diff --stat` 另有并行代理两件（`ComponentInteractionContract.kt` / `ComponentInteractionContractTest.kt`），非本单域，未碰未提交。

### 六-5 · 四闸机检（改后真实输出）

- `python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/host/SheetHostContract.kt core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` → `KOTLIN-LINT: PASS（2 个文件）`
- `python3 data_scripts/check-core-purity.py` → `✓ core 纯净：39 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-test-fun-names.py` → `TEST-FUN-NAME: PASS（无反引号函数名含 . : [ ] / ; < >）`
- `python3 data_scripts/check-test-source.py` → `ERROR：0  WARN：0  ERROR=0 WARN=0`

### 六-6 · 残留缺陷锁 / R2 陷阱扫描

- 测试件残留旧口径扫描（`原样进入进度|现状下|锁住现状|锁当前实际`）：**零命中**。
- 静态调用实例方法扫描（`Double.isNaN(` / `Float.isNaN(` / `Double.isInfinite(` / `Float.isInfinite(`）：**零命中**。

## 七、锚点漂移清单（W6 补充条款：插完必须回填测算）

### 七-1 · 增量测算

- 生产件改前 207 行，改后 **209 行（净增 2 行）**；两行均插在原 `shouldDismiss` 函数签名（原 :201）之后。Drag 分支为原地改写，零增行。
- 行号映射（原 → 新）：原 :201 不变；原 :202→:204、:203→:205、:204→:206、:205→:207、:206→:208、:207→:209。指向原 :153-199 的锚点不受影响；指向原 :202 及以后的锚点整体 **+2**。
- 锚点命中计数：改前 `grep -rn "SheetHostContract.kt:" docs/ | wc -l` = **105**；本单代码落盘后快照实测 = **106**。本单三份新文档经 `grep "SheetHostContract.kt:[0-9]"` 实测零命中，未写任何数字锚点行；该活计数随并行代理新增文档继续变动（收尾复核时再现场数），增量非本单产出。可漂移的数字锚点测算见下。

### 七-2 · 需回填的漂移条目（18 处，10 份文档）

格式：`文档:行号  原锚点 → 回填后锚点`。区间锚点下限若为 201 保持 201，上限 +2；点引用 ≥202 的 +2。

1. `docs/修复-Sheet关闭判定式收口-2026-11-30.md:56`：`:204` → `:206`
2. `docs/修复-Sheet关闭判定式收口-2026-11-30.md:57`：`:205` → `:207`
3. `docs/修复-Sheet关闭判定式收口-2026-11-30.md:63`：`:201-206` → `:201-208`
4. `docs/反思-SheetHostNaN与Clamp边界测试-2026-11-30.md:28`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 201-206 行` → `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 回填后第 201-208 行`
5. `docs/反思-SheetHost边界测试补测-2026-11-30.md:28`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 201-206 行` → `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 回填后第 201-208 行`
6. `docs/实现-SheetHostNaN与Clamp边界测试-2026-11-30.md:29`：`:201-206` → `:201-208`
7. `docs/实现-SheetHost边界测试补测-2026-11-30.md:27`：`:201-206` → `:201-208`
8. `docs/实现-U6半屏常数单一源收口-2026-11-30.md:41`：`:203-205` → `:203-207`
9. `docs/审计-core契约横向重叠-2026-11-30.md:126`：`:203` → `:205`
10. `docs/审计-core契约横向重叠-2026-11-30.md:127`：`:204` → `:206`
11. `docs/审计-core契约横向重叠-2026-11-30.md:128`：`:205` → `:207`
12. `docs/审计-core契约横向重叠-2026-11-30.md:177`：`:201-205` → `:201-207`
13. `docs/审计-core契约横向重叠-2026-11-30.md:221`：`:201-205` → `:201-207`
14. `docs/审计-core契约横向重叠-2026-11-30.md:301`：`:201-205` → `:201-207`
15. `docs/审计-core测试覆盖盘点-2026-11-30.md:298`：`:201-205` → `:201-207`
16. `docs/锚点/修复-Sheet关闭判定式收口-2026-11-30.md:9`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 201-205 行` → `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 回填后第 201-207 行`
17. `docs/锚点/修复-Sheet关闭判定式收口-2026-11-30.md:18`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 201-206 行` → `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 回填后第 201-208 行`
18. `docs/锚点/审计-core契约横向重叠-2026-11-30.md:52`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 201-205 行` → `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 回填后第 201-207 行`

- 未漂移：指向 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 159-161 行`（Drag 夹持）、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 171 行`（Release 调用点）、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 93 行`/`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 96 行`/`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 99 行`（常数）、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 13 行`-`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 16 行`（接口段）等原 core/src/main/java/io/legado/app/core/host/SheetHostContract.kt 旧记第 199 行 之前行号的锚点，行号不变。
- 本单文件域不含上述 10 份历史文档，未代为回填；交总控排锚点回填单按本表修正（回填后须 `sed -n` 逐条复核落点）。

## 八、二阶 / 三阶影响与边界复核

### 八-1 · 二阶三阶影响

- **直接效果**：NaN 不再穿透夹持污染 `progress`；进入判定式的 NaN 被前置短路为「不可关闭」，消除「快甩永不关闭」的静默卡死。
- **二阶（受影响接口 / 调用方）**：未改 `reduce` 签名、`HostState` / `HostAction` 字段、`Contract` 常数；视觉侧 `InkHalfSheetBare.kt:140/:143` 的 `HostAction.Drag` / `Release` 调用无需改签名。唯一行为差：以前 NaN 帧静默滞留，现在 NaN 帧被丢弃、进度停在上一合法值。
- **三阶（长期维护成本）**：守卫集中在两个分支点，未新增抽象；后续若 Drag 分支开始消费 `Drag.velocityPxPerSec`，须记得给该字段补同一 NaN 守卫（候选 2 已登记）。

### 八-2 · 自查反例 / 改坏推演（反例与边界，极端参数兜底）

1. **fraction 与 velocity 双 NaN**：`shouldDismiss` 守卫 `||` 两支任一 NaN 即短路 false；双 NaN 同样不可关闭。本单未另拼双 NaN 用例，语义由同一守卫覆盖。
2. **±0 / 极小负数 / 常规越界**：`-0.0f` 与 `0f` 等值，走既有 clamp 路径；`-0.5f` / `1.5f` / ±Inf 的既有 clamp 落点断言未动，既有 4 条用例兜住。
3. **收起态（`!open`）传入 NaN**：Drag / Release 在 `!state.open` 时原样早退，NaN 不参与判定；既有「收起态拖拽松手均原样早退」用例兜住。
4. **NaN 经 Open / Close / BackPressed 进入**：三动作不读浮点，NaN 无作用面。
5. **坏帧之后的正常帧**：丢弃 NaN 帧后 `progress` 保持上一合法值，下一个合法 Drag 帧正常夹持入库，状态可自恢复，不会被一次坏帧锁死。

### 八-3 · 认知成本

- 未新增公开函数 / 类型 / 概念；两处守卫都是既有「早退 false」模式的复用。
- 命名沿用既有中文反引号测试名；新测试名无 JVM 非法字符。接手人读 :154 与 :203 两处守卫注释即可看懂兜底口径。

## 九、未验证项声明

1. **未编译、未跑单测**：沙箱禁本地编译（不跑 gradle / kotlinc / assemble / 单测），3 条改写用例与守卫分支的运行期通过性未由真实 JVM 执行证实；期望值按源码判定式 + Kotlin stdlib `coerceIn` / 浮点比较语义手推，最终以云端 CI 单测真值为准。
2. **未真机验证**：NaN 在视觉侧渲染层（进度条 / 遮罩 / 金杠位移）的二次表现未测，本单只覆盖 core 状态机判定层。
3. **视觉侧除零来源未改**：`InkHalfSheetBare.kt:138` 的 `fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx` 在 `maxHeightPx == 0` 时可能产出 `0/0 = NaN`；属 app 视觉侧文件域，本单未动，见交接节。

## 十、交接（发现但未改的跨模块问题）

1. **视觉侧除零候选（建议 app 手势侧排查）**：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:138` 比例除法缺 `maxHeightPx` 为零的兜底，极端布局下可能直接产出 NaN 传给 reducer；core 守卫已兜住后果，但源头除零宜在手势侧加判零归一。
2. **`closable=false` 手势关闭口径待裁**：现状 `closable=false` 只拦返回键、不拦拖拽 / 快甩；是否拦属产品口径，沿用上一单挂账，本单不裁决。
3. **双份常数单源收口**：`Contract` 三常数与 `HalfSheetAnchors` 镜像双份，留旧件下沉 core 后收口。
4. **双 NaN 叠加 / `-0.0f` 落点边角用例**：未补断言，可在后续极值覆盖单补齐。
