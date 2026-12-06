# core / host/overlaystack 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `OverlayStackHost` class，`core/host/overlaystack/OverlayStackHost.kt:23`，文件 206 行 —— 浮层栈状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - 同 id 重复 Push 只置顶不新增； - TOAST
- `OverlayKind` enum class，`core/host/overlaystack/OverlayStackModel.kt:9`，文件 93 行 —— 浮层种类；[TOAST] 为非阻断提示，不入栈。 *
- `Overlay` data class，`core/host/overlaystack/OverlayStackModel.kt:24`，文件 93 行 —— 一个浮层。 @property id 浮层唯一标识；同 id 重复 Push 只置顶不新增。 @property kind 浮层种类。 @p
- `StackState` data class，`core/host/overlaystack/OverlayStackModel.kt:34`，文件 93 行 —— 栈快照（不可变，外部只读）。下标 0 为栈底，末位为栈顶。
- `StackEvent` sealed interface，`core/host/overlaystack/OverlayStackModel.kt:39`，文件 93 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [OverlayStackHost]。 *
- `StackMark` enum class，`core/host/overlaystack/OverlayStackModel.kt:63`，文件 93 行 —— 最近一次事件的处置标记。 *
- `StackStage` enum class，`core/host/overlaystack/OverlayStackModel.kt:87`，文件 93 行 —— 宿主四态：Ready  Empty（栈空） Degraded（栈顶不可关闭，返回键退不出） Failed（携带 reason）。 *
- `OverlayStackStats` data class，`core/host/overlaystack/OverlayStackStats.kt:11`，文件 33 行 —— 浮层栈统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件
