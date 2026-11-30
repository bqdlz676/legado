# 反思 · U1 接线 app 委托 core（Q-694 第二步）

1. **做了什么**：在基线 `1657fc44`（wip/q549-q553-20261129）上，把 `ComponentState.kt` 的 `InkInteraction.resolve()` 与 `ComponentSystemContract.kt` 的 `eventsAllowed` 改为委托 core `ComponentInteractionContract`；`contentAlpha` / `accentOverlayAlpha` 视觉量留 app；改动两份 app 文件，未碰 Composable。

2. **踩的坑 / 教训**：
   - 开工先核依赖：app `build.gradle:357` 有 `implementation(project(':core'))`，app 才能 import core；写码前先确认这条，否则委托接线编译期才发现断链。
   - 枚举构造参数改成委托属性时，对外属性名 / 读取方式必须不变（`state.eventsAllowed` 调用点零改动），只把构造登记换成 `get()` 委托。
   - 工作区有其他代理未提交改动（`HalfSheetModel.kt` 等），`git diff --name-only` 要按文件域过滤，别把别人的改动算进本单。

3. **我可能判断错的地方**：
   - `ComponentInteractionContract.resolve(...)` 以接口名静态调用 companion `Default`，写法沿用 core 测试同款；本仓库 app 侧首次这样调，编译期是否完全等价未由 CI 证实。
   - `InkInteraction.toVisualState` 私有成员与 compat 扩展 `toVisualState()` 同名，是否触发 IDE / 编译器解析歧义，未编译验证。
   - selected 恒 false 的「语义可接受」结论基于仓内 grep 无 selected 调用点；若有反射 / 动态构造路径未扫到，结论不成立。

4. **遗留未决项**：
   - app / core 两套八态枚举未合并，两道映射接缝留待下一批。
   - SELECTED 优先级无仓内依据（core 契约注释已标待裁）。
   - 编译与单测真值待云端 CI；本机未跑任何编译 / 单测。

5. **给下任的一句话提醒**：接手前必须回仓库复核三点——`app/build.gradle` 是否仍依赖 `:core`；`InkInteraction` 是否已补 selected 字段；compat 扩展 `toVisualState()` 是否已删；不要照抄本反思的结论。
