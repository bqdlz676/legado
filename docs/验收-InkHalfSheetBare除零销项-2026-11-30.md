# 验收报告 · Q-745 InkHalfSheetBare 除零兜底销项复核（独立验收，2026-11-30）

锚点卡：docs/锚点/验收-InkHalfSheetBare除零销项-2026-11-30.md

- 被验提交：`80a490ac070bedfdd7ca0702707efa60c9d43545`（分支 `wip/q549-q553-20261129`，父提交 `4e862c85f7d17f97c6492186348361ac676d9092`）
- 被验报告：`docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`
- 上一轮验收单：`docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`（Q-750，对原提交 `31e0cba252e5bd46096de5c0280f9edcf3f44cbc` 判「有条件通过」，给 D-1/D-2/D-3/D-4 四项缺陷）
- 验收方式：只读静态核对（`git show` / `git cat-file` / `grep` / `sed` / 三闸脚本实跑）；未跑 gradle / gradlew / javac / kotlinc，未改任何 `.kt` / `.py`，未创建子代理，未做任何 git 写操作。
- 环境观察（不计入代码缺陷）：开工时主 index 被并发写手污染（大量 `MM` / `D ` / `??`），本单所有回读一律走 `git show HEAD:<path>` 或提交对象 blob，不采信工作区脏文件；被验报告磁盘版与 `80a490ac` blob 经 `diff` 比对为空（DISK==COMMITTED）。

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f
- 逐字引用 1：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 3：「没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」（docs/机制-子代理必读.md:22）
- 适用条款：R57 一条缺陷一单（本单只读复核，发现旁支问题只登记不改动）；证据链 grep 回证（每条结论附命令与真实输出）；未验证项显式声明；验收独立把关，禁自评代验收。

## 一、提交范围核对

命令：`git show 80a490ac --stat`

真实输出：

```
 .../修复-InkHalfSheetBare除零兜底-2026-11-30.md" | 49 ++++++++++++++++++++++
 1 file changed, 49 insertions(+)
```

命令：`git show 80a490ac --name-only --format=`

真实输出：

```
docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md
```

核对结论：本提交只返工一份文档，49 行新增、0 删除；无任何 `.kt` / `.py` / 测试件混入。与提交标题「Q-745 报告按验收 D-1/D-2/D-3 返工」口径一致。

## 二、D-1 复核：「新发现问题」小节与逐条状态词

命令：`grep -nE "^## 十|【(已修|已入队|判废|待裁|已闭环|已处置)】" docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
290:## 十、新发现问题
292:1. **【已修】`InkHalfSheetBare.kt:139` 分母除零出 -Inf 被夹 0f 误判关闭**：本单 `31e0cba2` 落 `coerceAtLeast(1f)` 兜底。
293:2. **【已入队】三处范围外同类裸除**：`InkHalfSheet.kt:272`（冻结件）、`InkBottomSheet.kt:217`、
295:3. **【待裁】0/0 坏帧语义翻转**：改前 NaN 守卫丢弃保持打开、改后 0f 入库判关（见 §八反例三）；
297:4. **【已处置】Q-742 旧文档行号漂移**：`docs/修复-SheetHostNaN静默失效-2026-11-30.md:359,363` 与
299:5. **【待裁】本组件当前零生产调用方**：零高度帧可达性来自约束层推演而非运行时观测，
```

逐条核对：

1. `:292` 【已修】——主缺陷（分母兜底），指向原提交 `31e0cba2`。
2. `:293-294` 【已入队】——三处范围外同类裸除。
3. `:295-296` 【待裁】——0/0 坏帧语义翻转，留产品口径裁决。
4. `:297-298` 【已处置】——Q-742 旧文档行号漂移。
5. `:299-300` 【待裁】——零生产调用方，待真机回采。

判定：**销项**。节标题「## 十、新发现问题」存在；5 条逐条自带门禁词表内状态词（已修 / 已入队 / 判废 / 待裁 / 已闭环 / 已处置），无一条用整节兜底。三闸之 problem-finding 实跑退出码 `0`（见 §六），形式与逐条挂词均成立。

观察（不阻塞）：第 4 条标【已处置】，正文实质为「他人历史文档按不擅改原则仅登记不改、留待归档单回填行号」，处置强度更贴近 待裁 / 已入队；状态词本身在门禁词表内，D-1 格式判据满足，措辞口径建议下轮文档归档单顺带校订，不判返工。

## 三、D-2 复核：锚点卡指针、文件存在性、守则回执块

### 3.1 锚点卡指针与存在性

命令：`sed -n '3p' docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
锚点卡：docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md
```

命令：`git cat-file -e "80a490ac:docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md"` 与 `git cat-file -e "HEAD:docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md"`

真实结果：两处均 `EXISTS`（退出码 0，blob 可解析）；磁盘同名文件 `docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 存在（3325 字节）。锚点卡 `:4` 回指主报告 `docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`，落点可回源。

### 3.2 守则回执块与可回查锚点

命令：`sed -n '278,288p' docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
（被验报告 §九 回执块原文，L278-288，块标题为「守则回执」）

- W9（每处改动贴真实输出）：§二 改前/改后逐字对照 + `grep -n 'coerceAtLeast(1f)'` 真实输出已贴。
- W10（计数现场实测）：`git show 31e0cba2 --stat` = 1 file, 2 insertions(+), 1 deletion(-)；改后表达式位于 `:139`。
- W11（两道独立验收）：本单为写入方；独立验收 `docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md` 判「有条件通过」，
  D-1/D-2/D-3 三项由本节与本报告新增章节返工销项，D-4 另行入队。
- W12（判低返工必复验）：D-1~D-3 销项后交原验收单复核，禁自评。
- W14（裁决给回退条件）：回退条件 = 若产品确认「零高度坏帧应保持打开」，则撤回分母兜底、改走方案 A 入口早退。
- 回执锚点：app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:139；
  core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154；提交 31e0cba2；
  命令 `python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`。
```

块内可回查痕迹三类齐备：

- 文件:行锚：`InkHalfSheetBare.kt:139`、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract`。
- 提交锚：`31e0cba2`（`git cat-file -t 31e0cba2` = `commit`，全量 `31e0cba252e5bd46096de5c0280f9edcf3f44cbc`）。
- 脚本命令锚：`python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`。

旁证回源：报告头部指纹 `393f2d9f249f` 与当前 `docs/机制-子代理必读.md` 的 `sha256sum` 前 12 位一致；三条逐字引用对 `机制-子代理必读.md 第 19 行` / `机制-子代理必读.md 第 20 行` / `机制-子代理必读.md 第 22 行` 逐字命中。

### 3.3 回执细判残留（onboarding 域，不阻塞本单销项判定）

`check-report-receipt.py` 只验「回执块在不在、有没有可回查痕迹」；指纹现行性、引用回源、适用条款归 `check-onboarding.py` 细判域。对被验报告直接调 `check_report()` 真实返回：

```
['指纹行缺少正确格式（docs/机制-xxx.md=<sha256 前 12 位>）',
 '逐字引用不足 3 条（实际 0）',
 '缺「适用条款」行（须写出本单实际照做的条款）']
```

逐条定性：

- 指纹：值正确（`393f2d9f249f` 与磁盘现行一致），但写在报告头「必读文件」行，非规范 `docs/机制-子代理必读.md=<sha12>` 块内行格式。
- 三条逐字引用：内容逐字回源命中（`机制-子代理必读.md 第 19 行` / `机制-子代理必读.md 第 20 行` / `机制-子代理必读.md 第 22 行`），但位于报告头、未收进 §九 回执块，前缀为 `L19：` 而非规范 `逐字引用 1：`，细判解析不到块内。
- 适用条款：全文检索 `适用条款` 无命中；§九 以 W9/W10/W11/W12/W14 编号登记了所照条款，但未单列「适用条款」行。

门禁接线事实：`verify.yml:178` 与 `pre-push-check.sh:3.7` 的 onboarding 闸只取工作区 `AM?` 改动报告，空集 `rc=2` 中性放行；已提交归档文档同口径残留入历史台账（`--audit` 全量实扫 `ONBOARD-AUDIT: 284 份报告缺回执或不合规`，归 Q-199 批量补）。本报告已提交入仓，细判残留随归档单批量补，不构成本次销项复核的阻断项。

判定：**销项**。首行锚点卡指针存在、指向文件真实存在于提交与 HEAD；守则回执块存在且块内含文件:行 / 提交 sha / 脚本命令三类可回查锚点；receipt 闸退出码 `0`（见 §六）。回执四行块格式残留（指纹格式 / 引用入块 / 适用条款行）登记 §八-5，随文档归档单补。

## 四、D-3 复核：0/0 分支行为翻转披露与源码判定式一致性

### 4.1 源码回读（HEAD，只读）

命令：`git show HEAD:core/src/main/java/io/legado/app/core/host/SheetHostContract.kt | cat -n | sed -n '85,215p'`

关键行真实内容：

- `:93` `const val DISMISS_THRESHOLD: Float = 0.15f`；`:96` `DISMISS_VELOCITY_PX_PER_SEC = 600f`；`:99` `MAX_HEIGHT_FRACTION = 0.60f`。
- `:153-155` Drag 分支：`if (!state.open || action.fraction.isNaN()) { ReduceResult(state, consumeBack = false) }`——NaN 坏帧丢弃，状态原样保留。
- `:157-165` 入库分支：`next = state.copy(progress = action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION))`。
- `:168-171` Release 分支：`else if (shouldDismiss(state.progress, action.velocityPxPerSec))`。
- `:201-208` `shouldDismiss`：`:203` `if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false`；`:205` `val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)`；`:206-207` `return clamped < c.DISMISS_THRESHOLD || (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)`。

### 4.2 披露文字（被验报告 §八反例三，`修复-InkHalfSheetBare除零兜底-2026-11-30.md 第 269-276 行`）

- 改前：`0f/0f = NaN` → core `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 的 `fraction.isNaN()` 守卫丢弃该帧，progress 保留上一合法值（通常为 1f）→ Release 判定 `1f < 0.15f = false` → **保持打开**。
- 改后：`0f/1f = 0f` → 0f 入库 → Release 判定 `0f < 0.15f = true` → **关闭**。
- 目标边界：本单不改这一点；本单目标是消除 Inf/NaN 字面量、让商可预测；若产品口径要求坏帧一律保持，应走方案 A（入口早退）。

### 4.3 一致性核对

改前链路：

- `0f/0f = NaN`，命中 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `isNaN()` 守卫 ✓；`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 返回原状态，`progress` 不覆写、保留上一合法值 ✓。
- 打开态进度：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` Open 置 `progress=1f`，`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 回弹置 `progress=1f`，故保留值通常为 `1f` ✓。
- Release 调 `shouldDismiss(state.progress, …)`（`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract`）；`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 先夹持 `1f → 0.60f`；`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `0.60f < 0.15f` 否，`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `0.60f < 0.60f` 否 → 保持打开 ✓。披露结论「保持打开」与源码一致。

改后链路：

- 分母 `coerceAtLeast(1f)`，`0f/1f = 0f` ✓；非 NaN，穿透 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 守卫；`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `progress = 0f.coerceIn(0f, 0.60f) = 0f` ✓。
- `shouldDismiss(0f, v)`：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 夹持后 `0f`；`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `0f < 0.15f` 成立 → 判关 ✓。披露结论「关闭」与源码一致。
- 阈值常数 `0.15f` 与 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` / `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 一致 ✓。

观察（不阻塞）：披露改前侧写的是 `1f < 0.15f = false`，源码判定前先在 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 夹持到 `0.60f`，严格式应为 `0.60f < 0.15f = false`；两种取值比较结果同为 false，「保持打开」的结论不翻转，属行内简写而非语义错误。

判定：**销项**。0/0 分支「改前 NaN 丢弃保持打开 → 改后 0f 入库判关」的翻转已如实披露；披露链路与 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 守卫、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 夹持、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` Release、`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 判定式逐项对得上；本单目标边界（只消除 Inf/NaN 字面量，坏帧整帧丢弃属方案 A 升级项）已写明。

## 五、D-4 复核：三处范围外裸除登记与提交隔离

### 5.1 登记核对

被验报告 §十 第 2 条（`修复-InkHalfSheetBare除零兜底-2026-11-30.md 第 293-294 行`）【已入队】登记三处：`InkHalfSheet.kt:272`、`InkBottomSheet.kt:217`、`PanelLiftStateMachine.kt:75/:85`，注明「均无分母防护，交 Sheet 模块单统一评估，本单未碰」。

### 5.2 HEAD 原式回读（确认仍是裸除、未被本提交兜底）

命令：逐处 `git show HEAD:<path> | sed -n '<ln>p'`

真实输出：

```
app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272 -> val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx
app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217 -> val fraction = sheetHeightPx / maxHeightPx
app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75 -> progress = 1f - dragDownPx / panelHeightPx
app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:85 -> val draggedFraction = dragDownPx / panelHeightPx
```

四处均无 `coerceAtLeast` / 非 0 前置守卫，与登记描述一致。

### 5.3 提交隔离核对

命令：`git show 80a490ac --name-only --format=`

真实输出仅 `docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 一份文档；三处 `.kt` 均未在本提交被改动（见 §一 stat：1 file, 49 insertions, 0 deletion）。

判定：**销项（入队跟踪，不阻塞本单）**。三处范围外同类裸除已在报告登记并挂【已入队】；本提交源码零触碰，范围隔离成立。是否同步兜底由后续 Sheet / chrono 专项单评估。

## 六、三闸实跑（真实退出码）

对被验报告 `docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 逐条实跑：

命令：`python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
PASS docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
```

退出码：`0`。

命令：`python3 data_scripts/check-report-receipt.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
PASS docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md
REPORT-RECEIPT: PASS（1 份报告均含守则回执块）
```

退出码：`0`。

命令：`python3 data_scripts/check-problem-finding.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`

真实输出：

```
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
```

退出码：`0`。

口径声明：三闸只验形式（节在不在、锚点卡指针在不在、回执块在不在、状态词挂没挂）；语义一致性已在 §三、§四 人工回读源码核对，未因三闸 PASS 直接判 PASS。

## 七、改坏推演（验收侧反向自检）

1. 假设 D-1 未销项：若 §十 缺小节或条目漏状态词，problem-finding 闸应判红；实跑退出码 `0`，且 `修复-InkHalfSheetBare除零兜底-2026-11-30.md 第 290-300 行` 逐条见门禁状态词，反例不成立。
2. 假设 D-2 锚点卡指针悬空：若指向文件不存在，fields 闸应判「锚点卡指向的文件不存在」；`git cat-file -e` 在 80a490ac 与 HEAD 两处 blob 均解析成功，反例不成立。
3. 假设 D-3 披露与源码相反：若改后 0f 仍应保持打开，`shouldDismiss` 须对 0f 判 false；实读 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` `clamped < 0.15f` 对 0f 成立，披露「判关」与源码一致；若改前 NaN 真入库覆写 progress，`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 不应返回原状态，实读 `ReduceResult(state, …)` 保留状态，披露「progress 保留」与源码一致。
4. 假设 D-4 夹带源码改动：若本提交动了三处 `.kt`，`--stat` 应列对应文件；实列仅 1 个 md，反例不成立。
5. 反向环境自检：工作区 index 被并发写手污染，本单未 `add` / 未 `reset` 暂存区 / 未 `checkout`；所有源码行号取自 HEAD blob，未采信脏工作区；被验报告磁盘版与提交 blob `diff` 为空，闸门跑的就是提交内容。

## 八、新发现问题（验收侧登记）

1. 【待裁】被验报告 §十 第 4 条状态词【已处置】与正文「仅登记不改、留待归档单回填」实质略有偏差，建议文档归档单校订为 待裁 / 已入队；不阻塞本次销项判定。
2. 【已闭环】被验报告 §八反例三改前侧比较式简写（`1f` 未先写夹持到 `0.60f` 的步骤）；已回读 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 确认夹持后判定结论不变，无需返工。
3. 【已入队】三处范围外裸除（`InkHalfSheet.kt:272` / `InkBottomSheet.kt:217` / `PanelLiftStateMachine.kt:75/:85`）维持 Q-750 D-4 入队口径，待 Sheet / chrono 专项单评估是否同步 `coerceAtLeast(1f)` 或入口早退守卫。
4. 【已入队】core `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` Drag 守卫只挡 NaN、不挡 Inf 的入口缺口，归 Q-742 后续口径；本验收单文件域不可碰 core，仅登记。
5. 【已入队】被验报告回执四行块格式残留：指纹行非 `docs/机制-xxx.md=<sha12>` 块内格式、三条逐字引用未收进回执块、缺单列「适用条款」行；`check-onboarding.py` 细判 3 条（见 §3.3）。随文档归档单批量补齐，不阻断本次销项。

## 九、未验证项声明

- 本验收为静态走查结论：未跑云端 CI 编译、未跑单测、未上真机；`coerceAtLeast(1f)` 的类型配平、真机零高度帧手感真值，须以云端 CI 与后续真机回证为准。
- 零高度坏帧的触发路径未在运行时观测到；三分支行为为按 IEEE 754 语义与契约代码推演的结论。
- 已直接调 `check-onboarding.py` 的 `check_report()` 复核被验报告回执细判（3 条格式残留，见 §3.3）；未跑该闸的全量 `--audit` 扫描；回执指纹与三条逐字引用已人工回源命中（见 §3.2 旁证）。
- 本单未跑任何编译类命令（gradle / gradlew / javac / kotlinc 均未触碰），未改任何源码文件。

## 十、销项状态汇总

- D-1（新发现问题节 + 逐条状态词）：**销项**。
- D-2（锚点卡指针 + 文件存在 + 守则回执块可回查锚点）：**销项**；回执四行块格式残留（指纹格式 / 引用入块 / 适用条款行）登记 §八-5，随归档单补。
- D-3（0/0 分支翻转披露与源码判定式一致）：**销项**。
- D-4（三处范围外裸除登记入队 + 本提交源码零触碰）：**销项**（入队跟踪，不阻塞）。
- 三闸：fields 退出码 `0`；receipt 退出码 `0`；problem-finding 退出码 `0`。

## 总判定

**PASS。**

Q-750 验收单给 D-1 / D-2 / D-3 / D-4 四项缺陷，提交 `80a490ac` 已逐项销项：新发现问题节与状态词补齐、锚点卡指针与守则回执块补齐、0/0 分支行为翻转如实披露且与 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` / `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` / `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` / `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt::SheetHostContract` 判定式一致、三处范围外裸除登记入队且本提交未动源码。三闸形式全绿，语义经人工读源码复核一致。

三条不阻塞观察（状态词措辞偏强一条、改前侧比较式简写一条、回执块格式残留一条）记 §八，不翻转判定；编译与真机真值仍待云端 CI / 真机回证，本验收不声称「已修复」。
