# 验收报告 · Q-745 InkHalfSheetBare 拖拽 fraction 除零兜底（独立验收，2026-11-30）

锚点卡：docs/锚点/验收-InkHalfSheetBare除零兜底-2026-11-30.md

- 被验提交：`31e0cba252e5bd46096de5c0280f9edcf3f44cbc`（分支 `wip/q549-q553-20261129`）
- 提交标题：`fix(sheet): InkHalfSheetBare 拖拽 fraction 分母兜底，防 maxHeightPx=0 除零出 -Inf`
- 被验文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`
- 配套实现报告（仅作参照，不作证据）：`docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`、`docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md`、`docs/反思-InkHalfSheetBare除零兜底-2026-11-30.md`
- 验收方式：只读静态核对（`git show` / `grep` / `sed` / `python3` numpy float32 复算 IEEE 754 语义）；未跑 gradle / gradlew / javac / kotlinc，未改任何 `.kt`，未创建子代理。
- 环境观察（不计入代码缺陷）：开工时 `git diff --cached HEAD -- app/.../InkHalfSheetBare.kt` 显示暂存区被并发写手回退成旧裸除式，工作区与 HEAD 一致；按规矩未 `add`、未 reset 暂存区，本验收一律以 HEAD 提交 `31e0cba2` 与工作区现版为准。

## 守则回执

- 指纹：`docs/机制-子代理必读.md=393f2d9f249f`
- 逐字引用 1：「禁 git 写操作：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「禁本地编译：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 3：「未验证项声明：没编译、没跑测试、没真机 —— 一律显式写出来，不许用"应该没问题"代替。」（docs/机制-子代理必读.md:22）
- 适用条款：R57 一条缺陷一单（发现别的缺陷只登记不改动）；证据链 grep 回证；未验证项显式声明；验收只读不改源码。

## 一、提交范围核对

命令：`git show 31e0cba2 --numstat`
真实输出：

```
2	1	app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt
```

命令：`git show 31e0cba2 -- app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`
真实输出（唯一 hunk）：

```
@@ -135,7 +135,8 @@ fun InkHalfSheetBare(
                         state = draggableState,
                         orientation = Orientation.Vertical,
                         onDragStopped = { velocity ->
-                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx
+                            // 分母兜底 1px：测量高度尚未成型/被压成 0 的坏帧避免除零出 ±Inf（core 的 Drag 守卫只挡 NaN，不挡 Inf）。
+                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
                             state = SheetHostReducer
```

核对结论：numstat 为 2 增 1 删，与任务书口径一致；改动仅一处表达式加一行注释，core、视觉参数、旧冻结件零触碰。父提交版本原式经 `git show 31e0cba2^:app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt` 回读，确为裸除 `(maxSheetHeightPx - dragOffsetPx) / maxHeightPx`。

## 二、维度 1：风险是否真实成立

### 2.1 分母来源链

文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`

命令：`grep -n "maxHeightPx\|maxSheetHeightPx" app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`
真实输出：

```
98:        val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
99:        val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION
101:            with(LocalDensity.current) { maxSheetHeightPx.toDp() }
139:                            val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)
```

- `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:97` 为 `BoxWithConstraints(modifier = modifier.fillMaxSize())`；`:98` 的 `maxHeight` 是 `BoxWithConstraintsScope.maxHeight: Dp`，取的是父级测量约束上界 `constraints.maxHeight`，不是测量后的实际高度；`:99` `maxSheetHeightPx` 是 `maxHeightPx` 乘 `0.60f` 的派生量，不独立取约束。
- 既有防护排查：命令 `grep -nE 'coerceAtLeast|coerceAtMost|<= 0f|> 0f|isNaN' app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt` 真实输出仅两行——`:116` 的正 delta 累加判断、`:139` 新增兜底；除新增注释与表达式外，本文件此前无任何分母防护。

### 2.2 约束上界能否为 0

- Compose `Constraints.maxHeight` 取值域为 `0 .. Infinity`，约束上界 0 是合法约束：父级把容器压成零高度、或测量帧高度尚未成型时都可能给出 0；`Dp(0).toPx() = 0f`。Compose 生命周期不保证该约束非 0，`onDragStopped` 回调也不绑定一次成功测量契约，拖拽起止之间经历重组 / 测量（旋转、IME 弹收、内容塌缩）后，停止帧约束可能已变为 0。
- 反向止损条件复核：`maxHeightPx` 在本文件别处未做 `coerceAtLeast` 或非 0 判断；core 侧守卫也不兜底 Inf（见维度 2）。两条「若已有防护则判不成立」的止损条件均不满足。
- 可达性边界（如实记录）：命令 `grep -rn 'InkHalfSheetBare' app/src/main --include='*.kt'` 仅命中 `app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:10`、`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:61` 两处注释提及与本文件定义，当前无生产接线调用方。`maxHeightPx = 0` 是约束层面的可达性推演，未在真机 / 运行时观测到真实复现路径；风险结构性成立，但触发概率未实测。实现报告 §六 已如实声明这一点，未夸大为已复现缺陷。

维度 1 结论：**风险成立（窄路径、未运行时复现）**；无既有防护，Compose 不保证约束非 0。

## 三、维度 2：数学分支穷举（改前裸除，IEEE 754 / float32 复算）

复算工具：`python3` numpy 1.26.4，`np.float32` 对齐 Kotlin `Float` 的单精度语义；夹持口径按 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt` 现版逐行复刻。

契约落点（只读参照）：

- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154`：Drag 早退条件 `if (!state.open || action.fraction.isNaN())` —— 只挡 NaN，不挡 ±Inf。
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:159`：`progress = action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION)`。
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:203`：`shouldDismiss` 仅前置短路 NaN。
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:205`：`val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)`。
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:206`-`:207`：`return clamped < c.DISMISS_THRESHOLD || (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)`；常数 `:93` `0.15f`、`:96` `600f`、`:99` `0.60f`。

改前公式：`fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx`；`maxHeightPx = 0` 时 `maxSheetHeightPx = 0`，分子 `N = 0 - dragOffsetPx`。

分支 A：`maxHeightPx=0` 且 `dragOffsetPx=0`（0/0）
- IEEE 结果：`0f / 0f = NaN`（numpy 复算 `isNaN=True`）。
- 入库路径：`:154` 守卫 `isNaN()` 命中，Drag 丢弃，`progress` 保留上一合法值（打开态为 `1f`）。
- Release：`shouldDismiss(1f, v)`，夹持后 `0.6f`；`0.6f < 0.15f` 否，`0.6f < 0.60f` 否 → **保持（回弹打开）**。

分支 B：`maxHeightPx=0` 且 `dragOffsetPx>0`（负 / 0）
- IEEE 结果：负有限值 / `+0f = -Inf`（numpy 复算 `isneginf=True`）。
- 入库路径：非 NaN，穿透 `:154` 守卫；`:159` `coerceIn(0f, 0.60f)` 把 `-Inf` 夹到下界 `0f`，`progress = 0f`。
- Release：`shouldDismiss(0f, v)`，`0f < 0.15f` 成立 → **判定关闭并回调 `onDismiss()`（误关）**。

分支 C：`maxHeightPx=0` 且 `dragOffsetPx<0`（正 / 0）
- IEEE 结果：正有限值 / `+0f = +Inf`（numpy 复算 `isposinf=True`）。
- 入库路径：穿透守卫；夹持到上界 `0.6f`，`progress = 0.6f`。
- Release：`0.6f < 0.15f` 否，`0.6f < 0.60f` 否 → **保持（回弹打开）**。
- 可达性注记：本文件 `app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:116` 为 `if (delta > 0f) dragOffsetPx += delta`，只累加正 delta；`:146` 松手后 `dragOffsetPx = 0f` 复位。故 `dragOffsetPx` 构造上不可为负，分支 C 在当前实现里不可达，仅按任务书要求穷举登记。

改后公式复算（分母 `coerceAtLeast(1f)`，坏帧分母兜底为 `1f`）：

- 分支 A（off=0）：`0f / 1f = 0f` → `progress = 0f` → Release `0f < 0.15f` → **关闭**。
- 分支 B（off>0）：负有限值 / `1f` 为有限负值 → 夹持 `0f` → Release **关闭**。
- 分支 C（off<0）：正有限值 / `1f` → 夹持 `0.6f` → Release **保持**。

维度 2 结论：改前真实可观察后果为分支 B 的「零高度坏帧被误判拖到底、误关闭」，与提交信息方向一致；除零产生的 ±Inf 穿透仅挡 NaN 的守卫，链路核实成立。

## 四、维度 3：修法是否最小且无副作用

### 4.1 正常帧逐位不变

numpy 复算（`h = 812.5px`，`off = 30.0px`）：改前商 `0.56307697`，改后商 `0.56307697`，两值 `float32` 逐位相等。`Float.coerceAtLeast(minimumValue)` 标准库语义为 `if (this < minimumValue) minimumValue else this`，当 `maxHeightPx > 1f` 时返回原值，正常全屏 / 半屏测量帧（屏幕高度数百 px）分母不被改写，fraction 零变化。

### 4.2 亚像素 `(0,1)` 边界帧方向核查

numpy 复算（`h = 0.5px`，`off = 0.1px`）：改前商 `0.40000004`，改后商 `0.20000002`，改后绝对值更小——分母由 `h` 抬到 `1f`，商幅度被**缩小**，不存在 fraction 被放大的边界帧。该帧本身已是亚像素退化高度，fraction 失真属异常帧固有问题，不波及正常帧。

### 4.3 其他边界

- `maxHeightPx = NaN`：`coerceAtLeast(1f)` 对 NaN 比较恒假，原样返回 NaN；fraction 仍为 NaN，由上游 `:154` NaN 守卫兜底，行为与改前一致。
- `maxHeightPx = +Inf`（无限约束帧）：`coerceAtLeast` 不改 Inf，有限分子 / Inf = `0f`，与改前一致。
- 类型配平：`maxHeightPx` 为 `Float`，`1f` 为 `Float`，`coerceAtLeast(Float): Float`，除法 `Float / Float = Float`；标准库签名存在性未本地编译验证，编译真值以云端 CI 为准（本单不声称编译已过）。

### 4.4 二阶 / 三阶推演

- 直接效果：坏帧分母恒为有限值，不再产生 `0/0=NaN` 之外的 `±Infinity`；除零字面缺陷消除。
- 连带影响：fraction 经 `HostAction.Drag` 进入 core reducer，夹持区间 `coerceIn(0f, 0.60f)` 未变，`state.progress` 写入口径未变；core 契约、阈值常数、`shouldDismiss` 判定式零触碰。
- 残留边界（必须写明）：方案 B 只消除「除零出 Inf/NaN」，**不消除坏帧误关**。改后分支 A、B 的坏帧仍会经 `progress=0f` 走到 Release 判关；且分支 A 相对改前存在行为翻转——改前 NaN 被丢弃、进度保留 1f 保持打开，改后 `0f` 入库、判关。实现报告 §五-3、§七 登记了「负商夹 0f 仍可能误关」，但未把分支 A 的零商翻转单列（见缺陷 D-3）。

维度 3 结论：**修法最小（一处表达式 + 一行注释），正常帧逐位不变，无放大边界帧；残留误关路径已自知但披露不完整。**

## 五、维度 4：同类裸除穷举与范围归属

命令：`grep -rn '/ maxHeightPx' app/ core/ --include='*.kt'` 与 `grep -rn 'maxSheetHeightPx - dragOffsetPx' app/ core/ --include='*.kt'`。

未加兜底的同类落点共三处（本单 Bare 之外）：

1. `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx`，同式裸除，无分母防护。该件为文档注明的冻结对照件（`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:54`：旧 `InkHalfSheet` / `HalfSheetModel` 视觉面已冻结留作参考，不删不改逻辑）。
2. `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`：`val fraction = sheetHeightPx / maxHeightPx`，裸除；分母来源同为 `BoxWithConstraints` 的 `maxHeight.toPx()`（`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:137`）。该件未在冻结声明内。
3. `app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75` 与 `:85`：`progress = 1f - dragDownPx / panelHeightPx`、`draggedFraction = dragDownPx / panelHeightPx`，同类按高度 px 做分母且无 `coerceAtLeast`；属 chrono 模块跨域观察项。

对照面（已有防护，不列入遗留）：`app/src/main/java/io/legado/app/ui/book/read/ink/InkBottomBar.kt:121` 以 `if (trackWidth > 0f)` 守卫；`app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditEditor.kt:127` 以 `if (scrollState.maxValue > 0)` 守卫；地图 / 天球域 `GlobeProjection.kt`、`StarPicker.kt` 的 radius / cell 除法属不同计算域，不与本类混算。

范围归属判定：本单独占文件域仅 `InkHalfSheetBare.kt` 一件；上述三处均不属本单返工范围，但属同类除零风险，应入队另派单评估（见 D-4）。实现报告 §七 已登记前两处，方向正确；`PanelLiftStateMachine.kt` 两处未被实现报告覆盖，本验收补登。

## 六、维度 5：配套文档三件合规核对

### 6.1 主报告（`docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`）

- 「新发现问题」小节：**缺失**。正文章节为「任务与范围 / 四步判定 / grep 回证 / 二阶三阶影响 / 反例与边界 / 未验证项声明 / 交接」，无标题主体为「新发现问题」的小节；跨模块遗留写在 §七「交接」内。机检命令 `python3 data_scripts/check-problem-finding.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 真实退出码 `1`，判词：`缺「新发现问题」小节`。
- 处置状态词：§七 三条遗留（冻结件两件裸除、方案 B 残留、行号漂移登记）逐条均未带 mandated 状态词（已修 / 已入队 / 判废 / 待裁 / 已闭环 / 已处置）；全文唯一「已修」子串出现在否定句「本单不声称『已修复』」中，不构成处置状态。
- 锚点卡指针：**缺失**。主报告首三行无 `锚点卡：docs/锚点/...` 行，正文亦无 `docs/锚点/` 路径；机检 `python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 退出码 `1`，判词含 `A 首行缺锚点卡`。
- 证据锚点数量：连写形式 `文件.ext:行号` 共 7 处（`app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:10`、`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:61`、`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`、`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`、两份历史 `.md:359` / `.md:17`、`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt:138`），≥5 达标；但大量行号以裸 `:98`、`:139` 形式与文件名分离，机检正则不计入，可读性回源成本偏高。
- 守则回执块：**缺失**。机检 `python3 data_scripts/check-report-receipt.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 退出码 `1`，判词：`缺「守则回执」块`。

### 6.2 锚点卡（`docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md`）

逐行回源核对：卡内 `:98` 分母来源、`:99` 派生量、`:116` 偏移只增、`:137` `onDragStopped`、`:138` 兜底注释、`:139` fraction 改后式、`:140-141` Drag 入库、`:142-145` Release 判定、`:146` 偏移复位、`:147` `onDismiss` 回调，与工作区现版一致；core 侧 `:61`、`:154`、`:159-162`、`:203`、`:205`、`:206-207` 及常数 `:93` / `:96` / `:99` 行号与 `SheetHostContract.kt` 现版一致。卡内指向主报告，落点可回源。

### 6.3 反思（`docs/反思-InkHalfSheetBare除零兜底-2026-11-30.md`）

如实记录了三点：任务书浮点方向需按源码公式重推（-Inf 非 +Inf）、Python float 除零抛异常不等于 JVM IEEE 语义、并行工作区须按文件单独取 numstat；「我可能判断错的地方」一节明确列出零高度帧未实测、方案 B 未消除误关、类型配平仅过静态闸。无编造数字或放宽判据表述。

## 七、缺陷清单与返工要求

- **D-1（文档合规·必返）**：主报告缺「新发现问题」小节，跨模块遗留未逐条挂处置状态词。返工要求：补该小节，将冻结件裸除、方案 B 残留、行号漂移三条逐条列出并各标一个处置状态词（已入队 / 待裁 / 已闭环 之一），不得用一条状态词给整节兜底。
- **D-2（文档合规·必返）**：主报告缺锚点卡指针与守则回执块。返工要求：报告头首行补 `锚点卡：docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md`；按规范补四行回执块（指纹行 + 三条逐字引用 `文件:行` + 适用条款）。
- **D-3（披露完整性·应补）**：方案 B 的目标边界被表述为「防除零出 -Inf」，但报告未写明该修复不消除坏帧误关，且未单列分支 A 行为翻转（改前 NaN 丢弃保持打开 → 改后 0f 入库判关）。返工要求：在交接 / 反思节补记该分支翻转与残留口径，明确「本单消除的是 Inf/NaN 字面量，坏帧整帧丢弃、进度保留上一合法值属方案 A 升级项」。
- **D-4（范围外观察项·入队另单，不阻塞本单）**：`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`、`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`、`app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75` / `:85` 同类裸除未兜底；另派单评估是否同步 `coerceAtLeast(1f)` 或入口早退守卫。

## 八、新发现问题（验收侧登记）

- 旧冻结件 `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272` 与 `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217` 同类裸除无分母防护 —— 已入队（建议另立 Sheet 除零专项单，本单不改动）。
- `app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75` / `:85` 按 `panelHeightPx` 做分母无兜底，跨 chrono 域 —— 待裁（是否并入同一专项单由总控排期）。
- 方案 B 残留：坏帧负 / 零商被夹 0f 后 Release 仍可能误关，分支 A 存在改前保持、改后判关的行为翻转 —— 待裁（待组件接入真实宿主、有真机复现路径后再评估升级方案 A 早退守卫）。
- core `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:154` Drag 守卫只挡 NaN 不挡 Inf 的入口缺口 —— 已入队（归 Q-742 后续口径，本单文件域不可碰 core）。
- 穷举面已闭环：`app/`、`core/` 全量 `.kt` 内 `/ maxHeightPx`、`maxSheetHeightPx - dragOffsetPx`、`/ panelHeightPx` 及 `fraction =` 除法赋值均已扫描；除上述落点外，其余 fraction 除法已有 `> 0` 前置守卫。

## 九、未验证项声明

- 本验收为静态走查结论：未跑云端 CI 编译、未跑单测、未上真机；`coerceAtLeast(1f)` 类型配平、真机零高度帧手感真值，须以云端 CI 与后续真机回证为准。
- 零高度坏帧的触发路径未在运行时观测到；维度 2 的三分支行为为按 IEEE 754 语义与契约代码推演的结论。

## 十、自检脚本退出码（落盘后实跑）

- `python3 data_scripts/check-report-fields.py docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`：真实输出 `PASS docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md` / `REPORT-FIELDS: PASS（1 份，0 份不合格）`，退出码 `0`。
- `python3 data_scripts/check-report-receipt.py docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`：真实输出 `PASS docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md` / `REPORT-RECEIPT: PASS（1 份报告均含守则回执块）`，退出码 `0`。
- `python3 data_scripts/check-problem-finding.py docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`：真实输出 `PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）`，退出码 `0`。

对照记录：被验方主报告 `docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md` 同三脚本实跑退出码均为 `1`（fields：缺锚点卡 / 缺反例节；receipt：缺守则回执块；problem-finding：缺新发现问题小节），判词见 §6.1。

## 总判定

**有条件通过。**

代码修复维度：风险判定成立，修法最小（一处表达式 + 一行注释，2 增 1 删），正常帧 fraction 逐位不变，无放大边界帧，除零产生 Inf/NaN 的字面目标达成；core 与视觉参数零触碰。

放行条件：D-1、D-2 文档合规项返工补齐（新发现问题节 + 状态词、锚点卡指针、守则回执块）；D-3 补记分支 A 行为翻转与残留口径；D-4 入队另单跟踪，不阻塞本单代码结论。代码本身不再返工；编译与真机真值仍待云端 CI 回证，本验收不声称「已修复」。
