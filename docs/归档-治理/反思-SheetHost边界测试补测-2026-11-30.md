# 反思 · SheetHost边界测试补测-2026-11-30

## 1. 做了什么（一句话）

在既有 `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` 追加 5 条边界 @Test（5 → 10），锁住 shouldDismiss 三档临界等值、收起态 Drag/Release 早退、closable=false 返回键不吞并；生产件 `SheetHostContract.kt` 零写入；四闸静态机检全 PASS，编译与单测真值待云端 CI。

## 2. 踩的坑 / 教训（下任最该避开的 1–3 条）

1. **派单摘要会把分支归属说错，必须先读源码再写测试**。任务书摘要写「closable=false 时 shouldDismiss 恒 false」，但源码里 closable 只闸 BackPressed（`:185`），Release/shouldDismiss 根本不读 closable。若照摘要硬写「不可关态快甩不关闭」的断言，要么测不到真实分支，要么逼生产件长出源码没有的守卫。绕法：开工先 `grep -n "fun shouldDismiss" -A 30` 取真身，逐条缺口对源码行号核对，对不上就在报告里点名差异。
2. **private 函数不能直调，测试要走公开行为入口**。`shouldDismiss` 是 `private`，单测经 `SheetHostReducer.reduce(state, action)` 驱动，断言只绑 `next.open` / `next.progress` / `next.closable` / `next.contentSlots` / `consumeBack` 这些行为值；别为了测私有函数去改生产件可见性。
3. **工作树里有别人未提交的改动，核验生产件零改动要数 numstat 而不是只看 status**。本单开工时 `SheetHostContract.kt` 已被 Q-731 改成 ` M`（8 行注释订正）；只看 `git status --porcelain` 会误判成自己碰了生产件。正确口径：改前改后各跑一次 `git diff --numstat`，行数一致（8 8 → 8 8）才证明自己零写入。

## 3. 我可能判断错的地方（推断、未被 CI/测试证实的部分）

1. 五条用例的运行期通过性未验证：沙箱禁本地编译 / 禁跑单测，断言期望值是按源码判定式手推的（严格 `<` / `>` 方向、早退原样返回、双条件 else 分支），未由真实 JVM 执行证实；若手推与 CI 结果不符，以 CI 为准返工。
2. 用例 ①三（fraction == 0.60f + 800f）期望回弹全升，依据是第二支 `clamped < MAX_HEIGHT_FRACTION` 在等值时为 false；若产品口径实际认为「贴上限快甩也应关闭」，本用例期望值方向即错，需回产品口径复核。
3. 未对 Q-731 注释订正的内容本身做正确性复核（源头行号 37/40/28/80-84 是否与 `HalfSheetModel.kt` 现版一致），本单只确认自己没写那个文件。

## 4. 遗留未决项（挂账）

1. 审计 §3-10 第四点：Drag fraction 越界 clamp 到 0..0.60 的落点未直接断言（`SheetHostContract.kt:159-161`），本单三缺口不含，未补。
2. NaN / Inf fraction、速度输入在 SheetHost 状态机下的行为未覆盖，审计未列，未补。
3. `closable=false` 是否应同时拦拖拽 / 快甩关闭，源码当前不拦，属产品口径待确认；确认前不补生产守卫。
4. 阈值 / 速度 / 上限与 `HalfSheetAnchors` 双份常数的单源收口，源码注释已登记，未处理。

## 5. 给下任的一句话提醒

复核本单结论时必须回仓库看 `SheetHostContract.kt:201-206` 与 `:154/:169/:185` 现版行号与判定式——本反思和报告里的行号是 2026-11-30 快照，Q-731 注释订正后代码行号可能再漂；尤其别照信「closable 闸 shouldDismiss」这句摘要，以源码 `reduce` 分支为准。
