# core / host/dictwordcard 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DictWordCardHost` class，`core/host/dictwordcard/DictWordCardHost.kt:20`，文件 150 行 —— 词条卡片状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 音标为 null 时展示侧回落空串、不占位斜杠，载入计 nul
- `WordSense` data class，`core/host/dictwordcard/DictWordCardModel.kt:14`，文件 86 行 —— 单个义项。 @property pos 词性标签（如 n.  v.  adj.）。 @property meaning 释义文本；空白释义在
- `WordCard` data class，`core/host/dictwordcard/DictWordCardModel.kt:27`，文件 86 行 —— 词条卡片。 @property word 词条头。 @property phonetic 音标；null 表示缺音标，展示侧回落空串、不占位
- `WordCardState` data class，`core/host/dictwordcard/DictWordCardModel.kt:41`，文件 86 行 —— 卡片快照（不可变，外部只读）。 @property card 当前卡片；null 表示无卡片。 @property expanded 义项区
- `DictWordCardEvent` sealed interface，`core/host/dictwordcard/DictWordCardModel.kt:48`，文件 86 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [DictWordCardHost]。 *
- `DictWordCardMark` enum class，`core/host/dictwordcard/DictWordCardModel.kt:70`，文件 86 行 —— 本包内收口标记。[PLAIN] 常规；[REJECTED] 无卡片触发收藏  展开；[NOOP] 义项过少展开无效； [DROPPED] 空
- `DictWordCardStage` enum class，`core/host/dictwordcard/DictWordCardModel.kt:80`，文件 86 行 —— 宿主四态：Ready  Degraded（有 dropped  nullPhonetic） Empty（无卡片） Failed（预留）。 *
- `DictWordCardStats` data class，`core/host/dictwordcard/DictWordCardStats.kt:10`，文件 34 行 —— 词条卡片统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 无卡片触发收藏  展开； 丢弃数 
