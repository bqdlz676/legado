# core / host/bookcovermosaic 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookCoverMosaicHost` class，`core/host/bookcovermosaic/BookCoverMosaicHost.kt:20`，文件 183 行 —— 封面马赛克状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 列数只接受 2..6，其余回落默认 [DEFAULT
- `CoverCell` data class，`core/host/bookcovermosaic/BookCoverMosaicModel.kt:15`，文件 76 行 —— 单枚封面格子（不可变）。 @property id 格子稳定标识，同权重排序时按字典序兜底，保证输出确定性。 @property cover
- `MosaicState` data class，`core/host/bookcovermosaic/BookCoverMosaicModel.kt:28`，文件 76 行 —— 马赛克当前快照（不可变，外部只读）。 @property cells 已排定的格子序列：weight 降序，同 weight 按 id 字典
- `MosaicEvent` sealed interface，`core/host/bookcovermosaic/BookCoverMosaicModel.kt:35`，文件 76 行 —— 马赛克链封闭事件集合：视觉侧发动作，收口规则落在 [BookCoverMosaicHost]。 *
- `MosaicMark` enum class，`core/host/bookcovermosaic/BookCoverMosaicModel.kt:61`，文件 76 行 —— 本包内收口标记。 [PLAIN] 常规更新； [INVALID] 非法列数或非正权重被归一； [CLAMPED] 间距越界被钳制； [PLA
- `MosaicStage` enum class，`core/host/bookcovermosaic/BookCoverMosaicModel.kt:70`，文件 76 行 —— 宿主三态：[Ready] 就绪；[Degraded] 出现过 invalidclampedplaceholder；[Empty] 无格子；[
- `BookCoverMosaicStats` data class，`core/host/bookcovermosaic/BookCoverMosaicStats.kt:10`，文件 34 行 —— 封面马赛克统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 被规则拦下不改快照的事件（本包当
