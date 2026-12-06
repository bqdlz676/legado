# core / host/searchhitnav 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SearchHitNavHost` class，`core/host/searchhitnav/SearchHitNavHost.kt:23`，文件 167 行 —— 命中跳转状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - Next  Prev 沿拍平序列步进：组内到底进下一组
- `Cursor` data class，`core/host/searchhitnav/SearchHitNavModel.kt:11`，文件 81 行 —— 命中定位游标：[groupIndex] 分组序号，[hitIndex] 组内命中序号。
- `NavState` data class，`core/host/searchhitnav/SearchHitNavModel.kt:23`，文件 81 行 —— 跳转快照（不可变，外部只读）。 @property cursor 当前命中游标；无命中为 null。 @property pendingJu
- `NavHit` data class，`core/host/searchhitnav/SearchHitNavModel.kt:30`，文件 81 行 —— 单条命中的定位载体（本包自声明，不依赖结果包类型）。 *
- `NavGroup` data class，`core/host/searchhitnav/SearchHitNavModel.kt:36`，文件 81 行 —— 一组命中：[bookId] 书籍标识，[hits] 组内命中清单。 *
- `NavEvent` sealed interface，`core/host/searchhitnav/SearchHitNavModel.kt:42`，文件 81 行 —— 跳转链封闭事件集合：视觉侧发动作，收口规则落在 [SearchHitNavHost]。 *
- `NavMark` enum class，`core/host/searchhitnav/SearchHitNavModel.kt:68`，文件 81 行 —— 本包内收口标记。 [PLAIN] 常规步进  跳转；[REJECTED] 零命中步进被拒；[INVALID] JumpTo 越界不动作； [
- `NavStage` enum class，`core/host/searchhitnav/SearchHitNavModel.kt:76`，文件 81 行 —— 宿主三态：[Ready] 有命中；[Degraded] 命中列表为空但曾有过；[Empty] 从未有命中。 *
- `SearchHitNavStats` data class，`core/host/searchhitnav/SearchHitNavStats.kt:9`，文件 33 行 —— 命中跳转统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 零命中时步进被拒；非法数 = Ju
