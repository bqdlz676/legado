# core / host 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `HostLifecycleState` enum class，`core/host/HostLifecycle.kt:22`，文件 127 行 —— 宿主壳生命周期契约（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。 〔为什么需要本文件〕既有 [ReadingHost]  [S
- `HostLifecycleEvent` sealed interface，`core/host/HostLifecycle.kt:39`，文件 127 行 —— 生命周期事件封闭集合；装配层把系统回调翻译成本对象，迁移器只认本集合。
- `LifecycleResult` data class，`core/host/HostLifecycle.kt:64`，文件 127 行 —— 生命周期迁移结果。 @param next 迁移后的生命周期态；非法时保持入参原态 @param legal `true` 合法迁移；`fa
- `HostLifecycleMachine` object，`core/host/HostLifecycle.kt:83`，文件 127 行 —— 宿主生命周期迁移器（纯函数，归功能侧）。 迁移表（态 × 事件 → 态；未列组合一律非法拦截，不抛异常）： - CREATED --Show
- `ReadingHost` interface，`core/host/ReadingHost.kt:18`，文件 99 行 —— Host 类接口（视觉接缝）——边界：**交互契约在功能侧，渲染在视觉侧**。 口径（2026-11-30 用户最新口径，勿误读成「UI 也
- `ReadingHostReducer` object，`core/host/ReadingHost.kt:73`，文件 99 行 —— 交互状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照。 为什么归 core：迁移规则是零 android import 的
- `SheetHostContract` interface，`core/host/SheetHostContract.kt:26`，文件 216 行 —— U6 半屏 Sheet · 交互契约（功能侧冻结项，视觉接缝）。 〔边界口径〕与 [ReadingHost] 同一纪律：本契约只声明交互状态
- `SheetHostReducer` object，`core/host/SheetHostContract.kt:131`，文件 216 行
