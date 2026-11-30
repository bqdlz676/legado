# 反思 · SheetHostNaN与Clamp边界测试-2026-11-30

## 1. 做了什么（一句话）

在既有 `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` 追加 9 条极值 @Test（10 → 19），锁住越界 fraction（含 ±Inf）的 clamp 落点，以及 NaN fraction / progress / velocity 与 ±Inf velocity 在状态机里的实际判定行为；生产件 `SheetHostContract.kt` 零写入；四闸静态机检全 PASS，编译与单测真值待云端 CI。

## 2. 踩的坑 / 教训（下任最该避开的 1–3 条）

1. **clamp 对 NaN 是无效的，不能想当然以为「有 coerceIn 就把极值都夹住了」**。`Float.coerceIn` 内部是 `<` / `>` 比较，NaN 与任何值比较恒 false，两支都不成立 → NaN 原样返回；这和 ±Inf 能被夹到边界完全不同。写极值测试前先按标准库实现推演每个极值走哪一支，别把 NaN 和 Inf 归成一类。
2. **现状锁用例和生产修复是耦合的**。用例 5/6/7 断言的是「NaN 原样落进度、永不关闭」这个缺陷现状；将来修复单做 NaN 归一化后，这三条会按设计变红。必须在报告 / 锚点里写明「修复落地后同步改断言」，否则下任看到红会误判成回归、去把修复改回去。
3. **核验生产件零改动要数 numstat 增量，不能只看 `git status`**。工作树里 `SheetHostContract.kt` 开工前就有 Q-731 的 ` M`（注释行号订正 8 删 8 增）；只看 status 会误判成自己碰了生产件。正确口径：改前改后各跑 `git diff --numstat`，数字一致（`8 8`）才证明自己零写入；并行代理改的别的 main 文件（如 `ComponentInteractionContract.kt`）不在本单域，不碰不提交。

## 3. 我可能判断错的地方（推断、未被 CI/测试证实的部分）

1. 九条用例的运行期通过性未验证：沙箱禁本地编译 / 禁跑单测，期望值是按源码判定式 + Kotlin stdlib `coerceIn` 与浮点比较语义手推的（python 旁证与推演一致），未由真实 JVM 执行；若手推与 CI 结果不符，以 CI 为准返工。
2. 「NaN 导致永不关闭」的触发前提是视觉侧真能把 NaN 传进 `HostAction.Drag` / `Release`；本单未追视觉侧手势采样链路，NaN 在上游是否会被提前拦掉，未核实。core 层判定式恒 false 这一结论成立，但实际触发概率待上游复核。
3. 双 NaN 叠加（fraction 与 velocity 同时 NaN）未补用例；按同一语义推演结果仍为不关闭，但未写成断言锁住。

## 4. 遗留未决项（挂账）

1. 🔴 缺陷 D-1 修复未做：NaN 归一化或判定式 NaN 短路属生产件改动，需另派修复单；本单只锁现状标红。
2. `closable=false` 是否应拦拖拽 / 快甩关闭，产品口径待裁；确认前不动生产守卫。
3. 双份常数（core `Contract` 与 ui `HalfSheetAnchors`）单源收口未处理。
4. 双 NaN 组合路径、`-0.0f` 落点等边角用例未补，可在后续极值覆盖单补齐。

## 5. 给下任的一句话提醒

复核本单结论时必须回仓库看 `SheetHostContract.kt:201-206` 与 `:153/:159/:168/:185` 现版行号与判定式——本反思和报告里的行号是 2026-11-30 快照，注释订正或后续改动后行号会漂；尤其别照信「coerceIn 能夹住 NaN」，以标准库 `<` / `>` 比较语义和源码实际分支为准。
