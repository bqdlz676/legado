锚点卡：docs/锚点/排查-InkBottomSheet悬空符号-2026-11-30.md

# 排查 · InkBottomSheet.kt 的 MM 状态与零命中符号悬空（2026-11-30）

## 总结论：已处置

- **主案 `InkBottomSheet.kt` 已由总控处置闭环**。开工实测该文件 `git status --porcelain` 为 `MM`：index 侧是 U6 改名前的陈旧半成品，引用全仓零命中符号 `ComponentPalette.SHEET_DISMISS_THRESHOLD`；worktree 与 HEAD 两侧同为 U6 正确终态（`SHEET_LOW_OVERSHOOT` + `SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC`）。总控在排查期间执行 `git reset -q HEAD -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt` 清除 index 污染；本单复核：status 空、`git diff` 空、`git diff --cached` 空，index=worktree=HEAD blob `83046f32`。
- **同类扫描结论（二阶排查，快照时点 2026-11-30 21:1x）**：暂存 `.kt` 共 **31** 个，其中 index 与 worktree 不一致 **29** 个；确认陈旧 index 草稿 **2** 处（主案 1 处已处置；`ComponentPalette.kt` 1 处仍暂存，待总控处置）；index blob 内「引用全仓零命中符号」的**真悬空引用 0 处**。
- **止损口径**：确认同类隐患 **2 处（<3）**，未触发「≥3 处系统性流程漏洞」首段告警线；但快照时点另有 **28** 个暂存 `.kt` index≠worktree，本单未逐一核对语义，列为待核面（见 §五清单 3）。并发暂存仍在进行，暂存计数在排查期间于 31→33→32 间漂移，提交前必须按当时 `git status` 重新取数。

> 边界声明：本单全程只读，未执行任何 `git add / commit / checkout / restore / stash / rm`；未编译、未跑 JVM 单测、未真机。扫描面限 Kotlin 源码 `.kt`，暂存的 docs / 脚本 / 资源不参与 Kotlin 编译，不在悬空符号判定面内。

---

## 一、任务与范围

任务：排查 `InkBottomSheet.kt` 的 MM 状态与零命中符号悬空，给处置建议（只读）。三条目标路径：

- `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt`
- `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`
- `docs/修复-Sheet关闭判定式收口-2026-11-30.md`

三件事：① MM 两侧各是什么、哪侧为 U6 终态；② 谁造成的（log + mtime 时间线）；③ 全仓是否还有其它「index 引用不存在符号」的同类状态。

## 二、处置前状态（开工实测，真实输出）

### 2.1 status（worktree vs index vs HEAD）

```
$ git status --porcelain -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
MM app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
```

`MM` = index 相对 HEAD 有改动，且 worktree 相对 index 又有改动，两侧互相矛盾。

### 2.2 `git diff`（worktree vs index）全文

```
diff --git a/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt b/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
index 850b18fd..83046f32 100644
--- a/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
+++ b/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
@@ -35,6 +35,7 @@ import androidx.compose.ui.text.TextStyle
 import androidx.compose.ui.text.font.FontFamily
 import androidx.compose.ui.unit.dp
 import androidx.compose.ui.unit.sp
+import io.legado.app.core.host.SheetHostContract
 import io.legado.app.ui.components.contract.ComponentVisualState
 import kotlin.math.abs
 import kotlinx.coroutines.launch
@@ -65,8 +66,8 @@ object SheetDetent {
      */
     fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
         val low = fractions.first()
-        return fraction < low - ComponentPalette.SHEET_DISMISS_THRESHOLD ||
-            (fraction < low && velocityPxPerSec > 600f)
+        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
+            (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
     }
```

### 2.3 `git diff --cached`（index vs HEAD）全文

```
diff --git a/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt b/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
index 83046f32..850b18fd 100644
--- a/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
+++ b/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
@@ -35,7 +35,6 @@ import androidx.compose.ui.text.TextStyle
 import androidx.compose.ui.text.font.FontFamily
 import androidx.compose.ui.unit.dp
 import androidx.compose.ui.unit.sp
-import io.legado.app.core.host.SheetHostContract
 import io.legado.app.ui.components.contract.ComponentVisualState
 import kotlin.math.abs
 import kotlinx.coroutines.launch
@@ -66,8 +65,8 @@ object SheetDetent {
      */
     fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
         val low = fractions.first()
-        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
-            (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
+        return fraction < low - ComponentPalette.SHEET_DISMISS_THRESHOLD ||
+            (fraction < low && velocityPxPerSec > 600f)
     }
```

### 2.4 blob 对照与两侧定性

| 侧 | blob | 判定式口径 | 定性 |
|---|---|---|---|
| HEAD | `83046f32` | `SHEET_LOW_OVERSHOOT` + `Contract.DISMISS_VELOCITY_PX_PER_SEC`，含 `SheetHostContract` import | U6 正确终态 |
| worktree | `83046f32`（与 HEAD 同 blob） | 同上 | U6 正确终态 |
| index | `850b18fd` | `SHEET_DISMISS_THRESHOLD`（零命中）+ 硬编码 `600f`，无 import | **陈旧半成品** |

旧 index blob `850b18fd` 仍在对象库，`git cat-file -t 850b18fd` = `blob`，其第 68–69 行原文：

```
68:        return fraction < low - ComponentPalette.SHEET_DISMISS_THRESHOLD ||
69:            (fraction < low && velocityPxPerSec > 600f)
```

### 2.5 符号双向 grep 回证（HEAD 与 worktree）

```
$ git grep -n "SHEET_DISMISS_THRESHOLD" $(git rev-parse HEAD) -- '*.kt'
（exit=1，无输出：HEAD 零命中）

$ git grep -n "SHEET_LOW_OVERSHOOT" $(git rev-parse HEAD) -- '*.kt'
553d3848...:app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:141:     * 低段超调量：`fraction < SHEET_DETENT_LOW - SHEET_LOW_OVERSHOOT` 视为关闭；
553d3848...:app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144:    const val SHEET_LOW_OVERSHOOT: Float = 0.12f
553d3848...:app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69:        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||

$ grep -rn "SHEET_DISMISS_THRESHOLD" app/src/main --include=*.kt
（exit=1，无输出：worktree 零命中）

$ grep -rn "SHEET_LOW_OVERSHOOT" app/src/main --include=*.kt
app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:141:     * 低段超调量：…
app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144:    const val SHEET_LOW_OVERSHOOT: Float = 0.12f
app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69:        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
```

契约常量出处（worktree）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:96` `const val DISMISS_VELOCITY_PX_PER_SEC: Float = 600f`；`HalfSheetModel.kt:40` 以 const 委托同一源；`InkBottomSheet.kt:70` 直引契约。

**判定**：index 那份引用的 `SHEET_DISMISS_THRESHOLD` 在 HEAD 与 worktree 双侧均零命中——若此刻不带 `-a` 直接 `git commit`，提交出去的就是引用不存在符号的代码，必然编译红。worktree/HEAD 侧的 `SHEET_LOW_OVERSHOOT` 定义于 `ComponentPalette.kt:144`，速度常量定义于 `SheetHostContract.kt:96`，两处出处均可回源。

## 三、处置经过与处置后复核（总控执行，本单验证）

### 3.1 处置动作

总控在本单排查期间执行：

```
git reset -q HEAD -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
```

- 作用面：仅把该文件的 **index 条目**复位到 HEAD 对应 blob；**不触碰 worktree 文件内容**，不删除、不改写磁盘上的源码。
- 可逆性：该命令不产生新的提交、不移动分支指针；worktree 的 U6 终态原样保留。若复位方向判反，重新 `git add <file>` 即可回到暂存态，无数据丢失。
- 为什么安全：`git reset HEAD -- <path>`（ mixed 复位的单路径形式）只重写索引；与 `git checkout -- <path>` / `git restore --worktree` 不同，后者才会覆盖 worktree。本单未执行后者。

### 3.2 处置后实测复核（当前状态）

```
$ git status --porcelain -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空，exit=0）

$ git diff -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空）

$ git diff --cached -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空）

$ git ls-files -s app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
100644 83046f3262174b12df14bf62005f7cd2ca5ff1b4 0	app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
```

index、worktree、HEAD 三者 blob 均为 `83046f32`，主案闭环。现行终态代码（`InkBottomSheet.kt:67-71`）：

```kotlin
fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
    val low = fractions.first()
    return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
        (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
}
```

## 四、时间线与归属判断

### 4.1 文件 / 索引 / 提交时间线（`stat` + `git log` 实测）

```
$ git log --oneline -5 -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
b0baf69d refactor(ui): U6 半屏功能常数收口到 core 单一源（跨模块 const 委托）
4c3f7e6f B1 卡片接 CardBase 基座 + B1-件 组件七态接线与 Divider/Progress 补齐
10ef4a06 修B19/B20:浮层离线分支动作裁决(接缝或纯提示)+半屏连点闸(guard已开态拒收/入口isOpen拦截,11+6断言)
a94928a9 feat: 落盘竖排/时空/气泡三引擎+既有改动快照
```

```
$ stat -c '%y %n' <三文件> .git/index
2026-11-30 20:07:59.570784000 +0800  app/.../InkBottomSheet.kt
2026-11-30 20:07:55.155543000 +0800  app/.../ComponentPalette.kt
2026-11-30 20:53:54.600120000 +0800  core/.../host/SheetHostContract.kt
2026-11-30 20:49:37.605076000 +0800  .git/index
```

- `20:07:55 / 20:07:59`：Palette、InkBottomSheet worktree 落盘（U6 改写在途）。
- `20:18:02`：提交 `b0baf69d`（U6 常数收口），内含 `InkBottomSheet.kt` 5 行改动、`ComponentPalette.kt` 13 行、`HalfSheetModel.kt` 13 行；HEAD 中本文件即 U6 终态。
- `20:49:37`：`.git/index` 最后写入（晚于 U6 提交 31 分钟）——陈旧草稿 blob `850b18fd` 是在提交之后才进入共享 index 的。
- `20:53:54`：`SheetHostContract.kt` worktree 仍被 sibling 单改写（在途并发件）。
- `21:00:13`：HEAD `b71af0e7`（docs 队列提交）。

### 4.2 归属推断（含证据限制）

- 推断：index 污染发生在 U6 提交之后，是另一并发写手把**改名前的旧草稿**经 `git add` 放进了全队共用的 `.git/index`；随后 worktree 被校正/复位到 U6 终态，但旧草稿留在 index 未刷新。与机制文档 §7.6 记录的事故形态一致：所有代理共用同一个 index，A 暂存自有文件、B 提交时会把索引内全部已暂存内容一并带走。
- 证据限制：git index 不记录暂存操作者身份与逐条 `add` 历史；「并发写手」是基于 index mtime 晚于提交、且 worktree 与 index 内容分叉这两条事实的推断，未能定位到具体代理或工单。
- 排除项：不是本单遗留；本单开工前该矛盾已存在，`docs/修复-Sheet关闭判定式收口-2026-11-30.md:25-45` 已记录同一 `MM` 状态与零命中符号。

## 五、全仓同类隐患扫描（二阶影响排查）

### 5.1 扫描口径

- 对象：`git diff --cached --name-only -- '*.kt'` 全部暂存 `.kt`；逐个 `git show :<path>` 取 **index blob**（现有 `check-symbol-existence.py` 只扫磁盘 worktree，不扫 index blob，见 §六流程缺口）。
- 定义基线：HEAD 全量标识符 ∪ worktree 全量标识符，共 **43246** 个标识符；抽取 blob 内 `Owner.Member` 限定引用 **300** 处，外部/SDK 接收者跳过 **101** 处。
- 判据：Member 裸名在 HEAD∪worktree 双侧零命中 → 记为「真悬空候选」；另单独反查退役符号 `SHEET_DISMISS_THRESHOLD`。

### 5.2 扫描结果（真实计数）

```
[1] HEAD∪worktree 标识符集大小: 43246
[2] 暂存 .kt 文件: 31
[3] index 与 worktree 不一致: 29
[4] index blob 中退役符号 SHEET_DISMISS_THRESHOLD 命中文件: 1
    app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt
[真悬空] Member 裸名在 HEAD∪worktree 零命中：（无）
```

复扫（稍后同一脚本，并发暂存变动后）：暂存 `.kt` **32** 个，index≠worktree **32** 个，退役符号命中仍为 `ComponentPalette.kt` 1 个，真悬空仍为 **0**。两次扫描结论一致：除 Palette 陈旧草稿外无新增悬空引用。

worktree 既有符号门禁实测：

```
$ python3 data_scripts/check-symbol-existence.py
SYMBOL-EXISTENCE: PASS（全仓扫描 2300 文件，调用 144318 处，NODEF 0 / ARITY 0 / PACKAGE 0，
跳过生成 0 / 外部库 19278 / 标准库 47740 / 未知 74471）
```

### 5.3 确认清单

1. **`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt` —— 真悬空（旧名引用且未自声明）—— 已处置**。index blob 引 `SHEET_DISMISS_THRESHOLD`，该符号在 HEAD/worktree 零命中，且本 blob 内也未自声明；总控已 `reset` 复位，复核三侧同 blob。
2. **`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt` —— 陈旧 index 草稿（自声明旧名，非零命中悬空）—— 待裁**。其 index blob `30e0497f` 第 139 行仍为旧名 `const val SHEET_DISMISS_THRESHOLD: Float = 0.12f`；缺 U6 新名 `SHEET_LOW_OVERSHOOT`（worktree/HEAD 在 `ComponentPalette.kt:144`）；第 133 行 `SHEET_DETENT_MID` 在 index 中为硬编码 `0.60f`，worktree/HEAD 已委托 `SheetHostContract.Contract.MAX_HEIGHT_FRACTION`（`ComponentPalette.kt:134`）。该陈旧 index 在其自身 blob 内自洽（旧名自声明），不构成单独编译红；但若被不带 `-a` 提交，树内将缺 `SHEET_LOW_OVERSHOOT`，与后续 add 进来的新名调用方断链。已扫：其余 30 个 index blob 均未引用 `SHEET_LOW_OVERSHOOT`，当前暂存树内无即时断链。
3. **其余 28 个暂存 `.kt`（快照口径 index≠worktree）—— 待核面，不判红**。清单含 `HalfSheetModel.kt`、`CardBase.kt`、`CardTokens.kt`、`InkFonts.kt`、globe/ 下 12 个文件、font/ 下 5 个文件、测试 3 个、core 契约 3 个等。其中多数属并发单在途新工作（index 合法落后于 HEAD），本单未逐件比对 index 与 worktree 语义，不能断言陈旧；建议提交前逐件过 `git diff --cached -- <file>`。

### 5.4 相邻二阶影响

- 直接风险面：只要某次 `git commit` 不带 `-a`，提交内容取的是 index 而非 worktree；陈旧 index 草稿会越过 worktree 直接进树。
- 连带文件：U6 改名一对（Palette 常量声明 + InkBottomSheet/HalfSheetModel 调用方）一损俱损；`HalfSheetModel.kt:40` 的委托别名 `DISMISS_VELOCITY_PX_PER_SEC` 被 `HalfSheetModel.kt:83` 等使用，复核时勿把别名一并删掉。
- 长期维护：现有符号门禁只看磁盘文件，index 盲区在并发暂存场景下可重复漏出同类问题；这是流程缺口，不是单文件手误。

## 六、处置状态与流程建议（本单不执行写操作）

### 6.1 已执行（总控）

- 主案 `InkBottomSheet.kt`：已由总控执行 `git reset HEAD -- <file>`，§3.2 复核通过，**已闭环**。

### 6.2 待总控确认后执行（本单仅建议，不动手）

- `ComponentPalette.kt` 同类复位（待裁）：建议总控在核对 worktree 终态无误后执行

  ```
  git reset HEAD -- app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt
  ```

  该命令只复位 index 到 HEAD，不动 worktree；worktree 的 U6 终态（`ComponentPalette.kt:134` MID 委托 core、`:144` `SHEET_LOW_OVERSHOOT`）保留。复核行：`:130` `SHEET_DETENT_LOW`、`:134` `SHEET_DETENT_MID`、`:144` `SHEET_LOW_OVERSHOOT`、`:146` `sheetDetents`。
- 以上建议需总控确认后由总控执行；本单未执行、也不代为执行任何 git 写操作。

### 6.3 流程层建议（交总控裁定，已入队）

- 提交前强制核对暂存清单：`git diff --cached --name-only` 逐件过目；index 与 worktree 不一致（`MM`）的文件，禁止裸 `commit`。
- 给符号门禁补 index 扫描通路：在 `check-symbol-existence.py` 同类闸口里增加「对 `git show :<path>` 的 index blob 做符号存在性核对」，把本次的盲区前置到提交前拦截。
- 并发暂存纪律延续机制 §7.6：只 `git add` 显式路径，禁 `git add -A` / `git add .`；commit 前比对声明文件表与 `--cached` 清单。

## 七、二阶 / 三阶影响

- 直接效果：主案 index 污染已清，当前 `git commit`（不带 -a）不会再把悬空符号带进树。
- 二阶：Palette 陈旧 index 若不复位，下次提交存在「常量名回潮」风险；worktree 门禁 PASS 不能证明 index 干净（本次正是 worktree 绿、index 红）。
- 三阶：并发共用 index 是结构性条件，只要多代理同机写同一仓，单靠人工记得 reset 不可靠；需要门禁在提交前机械拦截 index 悬空符号。

## 八、改坏推演与自查反例（边界假设）

- **反例 1：若方向判反，把 worktree 当陈旧**。实际 `git ls-files -s` 与 `git hash-object` 双侧比对：worktree blob = HEAD blob `83046f32`，旧名只出现在 index blob `850b18fd`；若按 index 提交才会编译红。已排除「worktree 是半成品」的可能。
- **反例 2：担心 `reset HEAD --` 覆盖 worktree**。该命令只写 index；只有 `git checkout --` / `git restore --worktree` 才覆盖磁盘。边界：若 worktree 当时含未提交新改动，本命令不会回滚它——本次 worktree 与 HEAD 同 blob，无未保存改动损失。
- **反例 3：扫描假阴性**。静态闸不做类型推断，解析不出接收者类型时不硬判；嵌套类型、扩展函数、SDK 成员可能漏网。本单「0 真悬空」结论的边界是 `Owner.Member` 文本级匹配，最终编译真值仍以云端 CI 为准。
- **边界 4：空数据 / 断网不适用本只读排查**；扫描面限 `.kt`，暂存的 docs、`data_scripts/`、资源文件不参与 Kotlin 编译，未纳入符号悬空判定。
- **边界 5：同名消歧**。`DISMISS_THRESHOLD`（core `Contract.DISMISS_THRESHOLD=0.15f`，`SheetHostContract.kt:93`）与 app 旧名 `SHEET_DISMISS_THRESHOLD` 不是同一符号；`ComponentPalette.kt:141-144` 注释已注明两者语义不同禁混用，复核时勿互相改名归并。

## 九、新发现问题

1. **index blob 不在现有符号门禁扫描面内** —— 已入队。`check-symbol-existence.py` 只读磁盘 worktree，本次 worktree PASS 而 index 悬空；建议门禁补 index blob 通路（§6.3）。
2. **`ComponentPalette.kt` 陈旧 index 草稿** —— 待裁。旧名 `SHEET_DISMISS_THRESHOLD` 留在 index blob `30e0497f:139`，建议总控 `reset HEAD -- <file>` 复位，worktree U6 终态保留（§6.2）。
3. **28 个暂存 `.kt`（快照口径）index≠worktree 未逐件核语义** —— 待裁。建议提交前逐件 `git diff --cached -- <file>` 核对，排除其余陈旧草稿；计数以提交前实时 `git status` 为准。

## 十、自检真实输出（命令回证）

```
# 主案处置后状态（§3.2）
$ git status --porcelain -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空）
$ git diff -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空）
$ git diff --cached -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
（空）
$ git ls-files -s app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
100644 83046f3262174b12df14bf62005f7cd2ca5ff1b4 0	app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt

# 退役符号双侧零命中（§2.5）
$ git grep -n "SHEET_DISMISS_THRESHOLD" $(git rev-parse HEAD) -- '*.kt'   # exit=1 无输出
$ grep -rn "SHEET_DISMISS_THRESHOLD" app/src/main --include=*.kt          # exit=1 无输出

# 扫描计数（§5.2）
暂存 .kt=31；index≠worktree=29；index 内退役符号命中=1（ComponentPalette.kt）；真悬空=0

# 既有门禁（§5.2）
$ python3 data_scripts/check-symbol-existence.py
SYMBOL-EXISTENCE: PASS（2300 文件 / 144318 调用，NODEF 0 / ARITY 0 / PACKAGE 0）
```

## 十一、未验证项声明

- 未编译（禁本地编译，编译只走云端 CI）；未跑 JVM 单测；未真机 / 手势验证。
- 「并发写手造成 index 污染」为时间线推断，未定位到具体代理 / 工单（index 不记录 add 者身份）。
- 28 个待核 `.kt`（快照口径）未逐件比对 index/worktree 语义；扫描为文本级静态匹配，不替代类型推断与编译。
- Palette 陈旧 index 的处置建议未经总控执行，复位后需再跑一次 `git status` 与符号 grep 复核。

## 守则回执块

- 指纹：`docs/机制-子代理必读.md=393f2d9f249f`（sha256 前 12 位，`sha256sum` 实测）。
- 逐字引用 1：`docs/机制-子代理必读.md:14`：「**R57 一条缺陷一单**：只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」
- 逐字引用 2：`docs/机制-子代理必读.md:13`：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」
- 逐字引用 3：`docs/机制-子代理必读.md:15`：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」
- 适用条款：R57（一单一条，跨模块问题只登记不动手）；禁 git 写操作（本单零 add/commit/checkout/restore/stash/rm）；文件域独占（未改任何 sibling 在途件）。
- 回查命令：`python3 data_scripts/check-report-fields.py docs/排查-InkBottomSheet悬空符号-2026-11-30.md`；`python3 data_scripts/check-report-receipt.py docs/排查-InkBottomSheet悬空符号-2026-11-30.md`；`python3 data_scripts/check-problem-finding.py`。
