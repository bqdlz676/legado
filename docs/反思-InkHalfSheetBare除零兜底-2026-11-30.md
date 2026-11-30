# 反思 · InkHalfSheetBare 除零兜底（Q-745，2026-11-30）

## 1. 做了什么

判定 `InkHalfSheetBare.kt` 拖拽 fraction 除零风险成立，在 `:139` 除法分母落 `maxHeightPx.coerceAtLeast(1f)` 一行最小守卫（+一句解释注释）；工作树未提交，编译与真机真值待云端 CI。改动文件仅 `app/.../InkHalfSheetBare.kt`，core 与视觉参数零触碰。

## 2. 踩的坑 / 教训（下任避开）

- **任务书 / hint 的浮点方向会写错，必须自己按公式推一遍。** 派单口径写「正数/0f → +Inf，夹到 0.60f 误判全展开」；实际分子是 `maxSheetHeightPx - dragOffsetPx`，零高度帧分子 ≤0，除零得 **-Inf**，夹到 0f，后果是**误判关闭**而非误展开。教训：接收缺陷描述时先回到源码公式重算符号方向，别照抄单里的 Inf 正负与后果方向。
- **Python float 除零抛 ZeroDivisionError，不等于 Kotlin Float 语义。** 想在沙箱复算 0/0、负/0 时，Python `float` 会直接抛异常；Kotlin/Java Float 走 IEEE 754 出 NaN/Inf。浮点 Inf/NaN 结论要按 JVM 语义推，别拿 Python 复算结果当证据。
- **`git diff --stat` 默认混出全工作区他人改动。** 并行代理共用工作树时，必须 `git diff --numstat -- <本单文件>` 单独证明本单范围；`git status --porcelain -- core/` 非空不代表自己越界，先对照开工基线分清哪些是既有他人改动。

## 3. 我可能判断错的地方

- **「约束上界可为 0」是 Compose 约束层面的可达性推演**，当前组件无生产调用方，未在真机 / 运行时观测到真实零高度帧；`maxHeightPx=0` 的触发概率与路径未被实测证实。
- **方案 B 未消除误关**：异常帧负商被夹 0f 后 Release 仍可能判关。我把它归为遗留交接，但「是否值得直接上方案 A 早退」取决于真实坏帧出现频率，这一点没有运行时数据支撑。
- **`coerceAtLeast(1f)` 类型配平**仅过静态闸，未编译验证；标准库 `Float.coerceAtLeast(Float)` 重载存在性由 symbol-existence 闸兜底，但真机编译仍以 CI 为准。

## 4. 遗留未决项

- core reducer 只挡 NaN 不挡 Inf 的入口未在本单扩展（core 归 Q-742 后续，本单文件域不可碰）。
- 旧冻结件 `InkHalfSheet.kt:272`、`InkBottomSheet.kt:217` 同类裸除未兜底，待另派单评估。
- 方案 A（`maxHeightPx <= 0f` 早退、进度保留上一合法值）未落地，待组件接入真实宿主、有复现路径后再定。

## 5. 给下任的一句话提醒

复核本结论时必须回仓库看 `:139` 现版公式与 `:116` 偏移方向，重算零高度帧的 Inf 符号；不要照抄本反思的「-Inf / 误关」结论——若后续 `dragOffsetPx` 方向或分子公式被改，方向结论要随之重判。core 的 Inf 守卫是否已补，也需回 `SheetHostContract.kt:154` 现版核对。
