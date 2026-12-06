# core / host/bindingthread 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `BindingThreadHost` class，`core/host/bindingthread/BindingThreadHost.kt:23`，文件 200 行 —— 线装书脊状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① holes 按 y 升序稳定排序；y 不在 [0,1] 的
- `Hole` data class，`core/host/bindingthread/BindingThreadModel.kt:16`，文件 66 行 ⚠同名2处 —— 书脊孔位（不可变，外部只读）。 @property index 孔位序号（输入顺序号，便于追溯来源）。 @property y 孔位纵向位置
- `ThreadState` data class，`core/host/bindingthread/BindingThreadModel.kt:28`，文件 66 行 —— 缝线状态快照（不可变，外部只读）。 @property holes 归一化并按 y 升序稳定排序后的孔位（判据①）。 @property t
- `BindingThreadEvent` sealed interface，`core/host/bindingthread/BindingThreadModel.kt:35`，文件 66 行 —— 事件封闭集合：书脊侧发动作，归一与缝制规则收口在 [BindingThreadHost]。 *
- `BindingThreadMark` enum class，`core/host/bindingthread/BindingThreadModel.kt:50`，文件 66 行 —— 本包内收口标记：常规接受  越界孔丢弃  张力钳制  不足三孔  空态拒入  封顶空转。 *
- `BindingThreadStage` enum class，`core/host/bindingthread/BindingThreadModel.kt:60`，文件 66 行 —— 宿主四态：Ready  Degraded（有 dropped  clamped  tooFew） Empty（无孔） Failed。 *
- `BindingThreadStats` data class，`core/host/bindingthread/BindingThreadStats.kt:11`，文件 37 行 —— 书脊缝线统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
