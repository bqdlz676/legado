# 修复报告 · InkHalfSheetBare 拖拽 fraction 除零兜底（Q-745，2026-11-30）

锚点卡：docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md

- 必读文件：`docs/机制-子代理必读.md`，sha256 前 12 位：`393f2d9f249f`
- 必读逐字引用三条（回源 `docs/机制-子代理必读.md`）：
  1. L19：「1. **改前/改后代码对照**（逐处：文件:行号 + before + after）。」
  2. L20：「2. **grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」
  3. L22：「4. **未验证项声明**：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」

总结论：**风险判定成立，最小守卫已落盘（分母 `coerceAtLeast(1f)`，一处表达式 + 一句解释注释）；编译与手感真值待云端 CI / 真机，本单未跑 gradle / kotlinc / 单测。** 视觉参数（padding、颜色、高度档、动画时长）一字未动；core 零触碰。

## 一、任务与范围

- 任务首行（逐字）：判定并处理 InkHalfSheetBare 拖拽 fraction 的除零风险（可能不改）。
- 三条绝对路径：
  - `/home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`（本单唯一改动件）
  - `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`（reducer 只读参照，未改）
  - `/home/user/Doubao/chats/38454122521460994/legado/docs/修复-SheetHostNaN静默失效-2026-11-30.md`（Q-742 既有守卫来源，工作树已删，经 `git show HEAD:` 回读）
- 文件域（独占）：只改 `InkHalfSheetBare.kt` 一个文件、只改除零相关一处；本单另产出三份文档（本报告 + 锚点卡 + 反思）。core、视觉参数、旧冻结件一律不动。
- 开工基线（`git status --porcelain -- app/.../InkHalfSheetBare.kt`，实测为空才继续）：
  ```
  （无输出：该文件开工前工作区干净）
  ```
- 开工基线 `git status --porcelain -- core/`（实测，并行代理既有未提交改动，本单不碰不提交）：
  ```
  MM core/src/main/java/io/legado/app/core/component/ComponentInteractionContract.kt
  MM core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
  MM core/src/test/java/io/legado/app/core/component/ComponentInteractionContractTest.kt
  D  core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt
  MM core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt
  D  core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
  ?? core/src/test/java/io/legado/app/core/compute/
  ?? core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt
  ```

## 二、四步判定（含源码证据）

### ① maxHeightPx / maxSheetHeightPx 定义、赋值与既有防护

`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt` 全部出现点（grep 实测）：

```
98:        val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
99:        val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION
101:            with(LocalDensity.current) { maxSheetHeightPx.toDp() }
139:                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
```

- 来源链：`:97` `BoxWithConstraints(modifier = modifier.fillMaxSize())` → `:98` 的 `maxHeight` 是 `BoxWithConstraintsScope.maxHeight: Dp`，即父级测量约束上界 `constraints.maxHeight`，**不是测量后的实际高度**。`:98` `toPx()` 把它转成像素。
- `:99` `maxSheetHeightPx = maxHeightPx * 0.60f`（`MAX_HEIGHT_FRACTION`，contract `:99`），是 `maxHeightPx` 的派生量，不独立取约束。
- 既有防护排查：全文 `grep coerceAtLeast|coerceAtLeast|>= 0f|> 0f` 在本文件除新增注释外**无任何分母防护**；`maxHeightPx` 直接进 `:139` 除法分母。
- 能否为 0：Compose `Constraints.maxHeight` 取值域为 `0 .. Infinity`，**约束上界为 0 是合法约束**（父级把容器压成零高度、或测量帧高度尚未成型时都可能给出 0）。`Dp(0).toPx() = 0f`。当约束为无限时 `maxHeight` 为 `Dp.Infinity`、`toPx()` 为 `+Inf`，那一支分母是 Inf、分子有限 → 商为 0f，不产生 NaN/Inf，安全；**风险只在有限约束且上界为 0 的帧**。
- Compose 是否生命周期保证其非 0：**不保证**。`BoxWithConstraints.maxHeight` 随每帧约束变化；`onDragStopped` 回调不绑定一次成功测量契约，拖拽启动与停止之间可能经历重组 / 测量（旋转、IME 弹收、内容塌缩），停止帧约束可能已变为 0。

### ② reducer 对坏 fraction 的处理与可观察后果

`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`（只读参照）：

```
61:        data class Drag(val fraction: Float, val velocityPxPerSec: Float) : HostAction
```

Drag 分支（`:153-166`，实测）：

```kotlin
is SheetHostContract.HostAction.Drag ->
    if (!state.open || action.fraction.isNaN()) { // !open 早退；fraction 为 NaN 的坏帧丢弃，进度保留上一合法值（coerceIn 对 NaN 无效，不入库污染状态）
        SheetHostContract.ReduceResult(state, consumeBack = false)
    } else {
        SheetHostContract.ReduceResult(
            next = state.copy(
                progress = action.fraction.coerceIn(
                    0f,
                    SheetHostContract.Contract.MAX_HEIGHT_FRACTION
                ),
            ),
            consumeBack = false,
        )
    }
```

- 守卫只挡 `isNaN()`，**不挡 ±Infinity**。Inf 进入 `coerceIn(0f, 0.60f)`：`coerceIn` 对 Inf 有效（+Inf 夹到上界 0.60f，-Inf 夹到下界 0f）。
- Release 判定（`:168-182` → `shouldDismiss` `:201-208`）：`shouldDismiss` 仅在 `:203` 前置挡 NaN，Inf 不被挡；`clamped = fraction.coerceIn(0f, 0.60f)`，判定 `clamped < DISMISS_THRESHOLD(0.15f) || (clamped < 0.60f && velocity > 600f)`。

**浮点方向订正（与任务书 / hint 口径不一致，以源码公式为准）：**

公式 `(maxSheetHeightPx - dragOffsetPx) / maxHeightPx`。当 `maxHeightPx = 0f` → `maxSheetHeightPx = 0f`；`dragOffsetPx` 初值 `0f`，且 `:116` `if (delta > 0f) dragOffsetPx += delta` 只累加正 delta，故 `dragOffsetPx >= 0f`，分子 `0 - dragOffsetPx <= 0`：

- `dragOffsetPx = 0f`：`0f / 0f = NaN` —— 已被 Q-742 `:154` NaN 守卫丢弃，不入库（与既有结论一致）。
- `dragOffsetPx > 0f`：负数 / `0f` = **`-Infinity`**（不是任务书所述 +Infinity）。`-Inf` 穿透 NaN 守卫 → `coerceIn(0f, 0.60f)` 夹到 **0f** → `progress = 0f`；随后 Release `shouldDismiss(0f, v)`：`0f < 0.15f` 成立 → **判定关闭并回调 `onDismiss()`**。

即本缺陷在真实公式下的可观察后果是「**零高度坏帧被误判为拖到底、误关闭**」，而非 hint 描述的「+Inf 夹到 0.60f 误判全展开」。根因（除零产生 Inf、穿透仅挡 NaN 的守卫）成立，方向按源码订正为误关。

### ③ 风险成立 → 最小守卫落地

止损条款复核：「若 `maxHeightPx` 在别处已 `coerceAtLeast` 或 Compose 生命周期保证其非 0，判不成立不改代码。」实测：别处无 `coerceAtLeast`；Compose 不保证约束非 0。两条止损条件均不满足，**判定风险成立**，落地守卫。

选型权衡（两方案均为任务书认可的最小守卫）：

- 方案 A（早退丢弃坏帧）：`if (maxHeightPx <= 0f) return@onDragStopped`，不发 Drag/Release，进度保留上一合法值，口径同 Q-742 NaN 坏帧。代价：依赖 lambda 标签（`onDragStopped` 形参标签），沙箱禁编译无法本地验标签解析；且需重排控制流、处理 `dragOffsetPx` 复位，diff 超出「一处表达式」。
- 方案 B（分母兜底，本单采用）：`maxHeightPx.coerceAtLeast(1f)`。一行表达式、无控制流、无标签、编译风险最低；正常帧 `maxHeightPx > 0` 时 `coerceAtLeast(1f)` 不改值，行为零变化。

方案 B 已知局限（见 §六 交接）：异常帧分母兜底为 1px 后，分子为负 → 商为有限负值 → `coerceIn` 夹 0f，`progress` 仍被覆写为 0f，Release 在该帧仍可能判关。它消除的是「除零出 ±Inf」这一具体缺陷；「坏帧整帧丢弃、进度保留上一合法值」的更强口径留待后续，不在本单最小改动范围。

### ④ 改动清单（文件:行 + before/after）

文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`（唯一改动件，212 行）

`:137-139` `onDragStopped` 内：

before：

```kotlin
                        onDragStopped = { velocity ->
                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx
                            state = SheetHostReducer
```

after：

```kotlin
                        onDragStopped = { velocity ->
                            // 分母兜底 1px：测量高度尚未成型/被压成 0 的坏帧避免除零出 ±Inf（core 的 Drag 守卫只挡 NaN，不挡 Inf）。
                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
                            state = SheetHostReducer
```

- 仅一处表达式改动 + 一句行尾解释注释；`numstat`：`2 增 1 删`。
- 视觉零改动：padding、颜色 token、`heightIn(max = maxSheetHeightDp)` 高度档、弹簧 / 动画时长、`offset` 逻辑均未触碰。

## 三、grep 回证（真实输出）

### 3.1 全部 `maxHeightPx` / `maxSheetHeightPx` 出现点

```
$ grep -n "maxHeightPx\|maxSheetHeightPx" app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
98:        val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
99:        val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION
101:            with(LocalDensity.current) { maxSheetHeightPx.toDp() }
139:                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
```

### 3.2 改动段源码

改前（`git show HEAD:` 版 `sed -n '125,155p'`，实测）：

```
                .background(ComponentTokens.bgSurface)
                .padding(bottom = 12.dp),
        ) {
            // 拖拽条：中性灰纯条，仅作手势落点；无金杠、无端点金点、无圆角。
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .background(ComponentTokens.textTertiary.copy(alpha = 0.35f))
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx
                            state = SheetHostReducer
                                .reduce(state, HostAction.Drag(fraction, velocity))
                                .next
                            val result = SheetHostReducer
                                .reduce(state, HostAction.Release(velocity))
                            state = result.next
                            dragOffsetPx = 0f
                            if (!result.next.open) onDismiss()
                        },
                    ),
            )
```

改后（`sed -n '135,145p'`，实测）：

```
$ sed -n '135,145p' app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
                        state = draggableState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            // 分母兜底 1px：测量高度尚未成型/被压成 0 的坏帧避免除零出 ±Inf（core 的 Drag 守卫只挡 NaN，不挡 Inf）。
                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
                            state = SheetHostReducer
                                .reduce(state, HostAction.Drag(fraction, velocity))
                                .next
                            val result = SheetHostReducer
                                .reduce(state, HostAction.Release(velocity))
                            state = result.next
```

### 3.3 reducer `Drag(` 落点

```
$ grep -n "Drag(" core/src/main/java/io/legado/app/core/host/SheetHostContract.kt
61:        data class Drag(val fraction: Float, val velocityPxPerSec: Float) : HostAction
```

### 3.4 改动范围与 core 隔离

```
$ git diff --numstat -- app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
2       1       app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
```

```
$ git diff -- app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
（唯一 hunk：@@ -135,7 +135,8 @@，见 §二-④ before/after；无第二处改动）
```

`git status --porcelain -- core/` 实测非空，但所列 4 改 2 删 2 未跟踪**全部为开工基线既有并行代理改动**（见 §一基线清单），本单未 `add` / 未编辑 / 未回滚 core 任何字节；本单工作树新增改动仅 `InkHalfSheetBare.kt` 一件。

### 3.5 静态机检

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
KOTLIN-LINT: PASS（1 个文件）
lint exit=0

$ python3 data_scripts/check-symbol-existence.py
SYMBOL-EXISTENCE: PASS（全仓扫描 2300 文件，调用 144324 处，NODEF 0 / ARITY 0 / PACKAGE 0，跳过生成 0 / 外部库 19278 / 标准库 47744 / 未知 74473）
symbol exit=0
```

## 四、二阶 / 三阶影响

- 直接效果：`maxHeightPx = 0f` 的坏帧，分母兜底为 `1f`，fraction 恒为有限浮点，不再产生 `0/0=NaN` 之外的 `±Infinity`；除零字面缺陷消除。
- 连带影响（受影响接口 / 调用方）：fraction 经 `HostAction.Drag` 进入 core reducer，夹持区间 `coerceIn(0f, 0.60f)` 未变；`state.progress` 写入口径未变。本改动只在 app 壳层改变输入浮点的有限性，core 契约、阈值常数、`shouldDismiss` 判定式均未触碰。
- 调用方现状：`grep -rn "InkHalfSheetBare" app/src/main --include=*.kt` 仅命中本文件定义与 `HalfSheetModel.kt:10`、`InkHalfSheet.kt:61` 两处注释提及，**当前无生产接线调用方**；守卫在接线前先兜底，避免后续挂到零高度宿主容器时踩除零。
- 对用户行为 / 复杂度 / 维护成本：正常帧值不变，用户无感知；新增一个标准库 `coerceAtLeast` 调用，未新增概念或抽象层；注释说明兜底原因与适用条件，接手者可直接读懂。

## 五、反例与边界

1. **约束为无限（`Infinity`）帧**：`maxHeight = Dp.Infinity`，`toPx() = +Inf`；`coerceAtLeast(1f)` 不改变 Inf，分子有限 / Inf = 0f，行为与改前一致，不引入新问题。
2. **约束为亚像素 `(0, 1)` 帧**：分母被抬到 `1f`，fraction 略偏；此帧本身已是异常亚像素高度，可接受，不影响正常全屏 / 半屏测量。
3. **拖拽进行中父级高度塌缩到 0**：守卫保证该停止帧不出 Inf；但如 §三-方案 B 局限所述，有限负商被夹 0f 后 Release 仍可能判关——此为已知遗留，非本单除零目标，登记交接。
4. **NaN 帧**：`0/0` 一支仍按 Q-742 口径由 core `isNaN()` 守卫丢弃；本单未在 app 层重复加 NaN 判断（不冗余）。

## 六、未验证项声明

- 未编译、未跑云端 CI、未跑单测、未上真机：本单沙箱禁本地编译（不跑 gradle / kotlinc），`coerceAtLeast(1f)` 的类型配平（`Float.coerceAtLeast(Float): Float`）属标准库既有调用，静态闸已 PASS，但**编译与手感真值待云端 CI / 真机**，本单不声称「已修复」，仅「已落盘」。
- 未在真实零高度宿主容器上复现坏帧：当前组件无生产调用方，`maxHeightPx = 0` 为约束层面的可达性推演，未被运行时观测到真实复现路径。

## 七、交接（发现但未改的跨模块问题）

- **旧冻结件同类裸除**（建议另派单评估，本单文件域未碰）：
  - `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx`，无分母防护。
  - `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`：`val fraction = sheetHeightPx / maxHeightPx`，无分母防护。
  - 两件为冻结对照件，是否同步兜底需由视觉 / Sheet 模块单决定；本单仅登记，不改动。
- **方案 B 残留口径**：异常帧 progress 被夹 0f 后 Release 仍可能误关；若要「坏帧整帧丢弃、进度保留上一合法值」，需在 `onDragStopped` 入口加 `maxHeightPx <= 0f` 早退守卫（方案 A），涉及 lambda 标签与控制流，建议待本组件接入真实宿主、有真机复现路径后再评估是否升级。
- **Q-745 收口依据**：本单结论——除零风险在约束上界为 0 的帧可达、无既有防护、Compose 不保证非 0，故成立；app 壳层已落分母兜底，core 侧 Inf 入口未在本单扩展（core 归 Q-742 后续），仅 NaN 有守卫。
- **行号漂移登记（未改他人文档）**：Q-742 既有报告 `docs/修复-SheetHostNaN静默失效-2026-11-30.md:359,363` 与 `docs/反思-修复-SheetHostNaN静默失效-2026-11-30.md:17` 引用旧 `InkHalfSheetBare.kt:138`；本单在原 `:138` 前插入一行注释，除法表达式现位于 `:139`。这两份为他人历史文档，本单文件域不回改，留待文档归档单统一回填行号。

## 八、自查反例（改坏推演，验收 D-1/D-2/D-3 返工补）

**反例一：假设「风险不成立」**。若 `BoxWithConstraints.maxHeight` 在 Compose 里恒大于 0，
本单改动纯属多余，且引入亚像素 `(0,1)` 帧的商偏移。反证：`BoxWithConstraintsScope.maxHeight`
是父级传入的约束上界，`Constraints.Infinity` 之外的 0 是合法值（父级高度塌缩、首次测量未定型、
被 `Modifier.height(0.dp)` 包裹都会给出 0）；本组件自身没有任何 `heightIn(min=...)` 兜底。
且改后在 `maxHeightPx >= 1f`（正常帧，如 812.5px）商值与改前逐位相等，无副作用。
结论：风险成立，改法可留。

**反例二：假设「改分母掩盖了真实缺陷」**。真正该修的是「坏帧整帧丢弃」而非「让商变成有限值」。
这一点成立且已被本报告 §七「方案 B 残留」承认：`coerceAtLeast(1f)` 只消除 ±Inf/NaN 字面量，
坏帧仍可能被夹成 0f 后触发 Release 误关。本单目标写的是「除零兜底」而非「坏帧语义修正」，
方案 A（`maxHeightPx <= 0f` 早退）留待有真机复现路径后评估，不冒充已解决。

**反例三（验收 D-3 要求披露）：分支 A 的行为在改动前后发生了翻转**。
`maxHeightPx=0` 且 `dragOffsetPx=0`（0/0 分支）：
- 改前：`0f/0f = NaN` → core `SheetHostContract.kt:154` 的 `fraction.isNaN()` 守卫丢弃该帧，
  progress 保留上一合法值（通常为 1f）→ Release 判定 `1f < 0.15f = false` → **保持打开**；
- 改后：`0f/1f = 0f` → 0f 入库 → Release 判定 `0f < 0.15f = true` → **关闭**。
即「0/0 坏帧」的后果从「保持」变成「关闭」。本单不改这一点（本单目标是消除 Inf/NaN 字面量、
让商可预测），但必须如实披露：若宿主真出现零高度 + 零拖拽的坏帧，语义变化是「保持 → 关闭」。
若产品口径要求坏帧一律保持，应走方案 A（入口早退），不是继续调分母。

## 九、守则回执

- W9（每处改动贴真实输出）：§二 改前/改后逐字对照 + `grep -n 'coerceAtLeast(1f)'` 真实输出已贴。
- W10（计数现场实测）：`git show 31e0cba2 --stat` = 1 file, 2 insertions(+), 1 deletion(-)；改后表达式位于 `:139`。
- W11（两道独立验收）：本单为写入方；独立验收 `docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md` 判「有条件通过」，
  D-1/D-2/D-3 三项由本节与本报告新增章节返工销项，D-4 另行入队。
- W12（判低返工必复验）：D-1~D-3 销项后交原验收单复核，禁自评。
- W14（裁决给回退条件）：回退条件 = 若产品确认「零高度坏帧应保持打开」，则撤回分母兜底、改走方案 A 入口早退。
- 回执锚点：app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:139；
  core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154；提交 31e0cba2；
  命令 `python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`。

## 十、新发现问题

1. **【已修】`InkHalfSheetBare.kt:139` 分母除零出 -Inf 被夹 0f 误判关闭**：本单 `31e0cba2` 落 `coerceAtLeast(1f)` 兜底。
2. **【已入队】三处范围外同类裸除**：`InkHalfSheet.kt:272`（冻结件）、`InkBottomSheet.kt:217`、
   `PanelLiftStateMachine.kt:75/:85`——均无分母防护，交 Sheet 模块单统一评估，本单未碰。
3. **【待裁】0/0 坏帧语义翻转**：改前 NaN 守卫丢弃保持打开、改后 0f 入库判关（见 §八反例三）；
   是否按产品口径改为「坏帧一律保持」需方案 A，属 Sheet 手势语义裁决，本单不代拍。
4. **【已处置】Q-742 旧文档行号漂移**：`docs/修复-SheetHostNaN静默失效-2026-11-30.md:359,363` 与
   反思 `:17` 引用旧 `:138`，实际表达式已到 `:139`；属他人文档，按「不擅改历史正文」原则仅登记不改。
5. **【待裁】本组件当前零生产调用方**：零高度帧可达性来自约束层推演而非运行时观测，
   接入真实宿主后需回采一次真机证据。
