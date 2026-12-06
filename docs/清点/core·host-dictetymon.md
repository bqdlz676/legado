# core / host/dictetymon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DictetymonHost` class，`core/host/dictetymon/DictetymonHost.kt:21`，文件 157 行 —— 词源链状态机迁移器（纯 JVM，可单测）：事件进、不可变快照出；归一规则全部收口在本类，不读系统时钟。 迁移要点（对应派单判据）： - 判据
- `EtymonStep` data class，`core/host/dictetymon/DictetymonModel.kt:14`，文件 61 行 —— 单个词源代际节点：[era] 为代际标签，[gloss] 为本义  释义；空白释义由 Host 过滤，不进快照。 @property era
- `EtymonState` data class，`core/host/dictetymon/DictetymonModel.kt:23`，文件 61 行 —— 词源链快照：[word] 为查词条目，[steps] 为归一后的代际链，[collapsed] 为折叠态。 不可变，外部只读；链上节点顺序即
- `EtymonEvent` sealed interface，`core/host/dictetymon/DictetymonModel.kt:30`，文件 61 行 —— 事件封闭集合：查词侧发动作，代际归一与折叠收口在 [DictetymonHost]。 *
- `EtymonMark` enum class，`core/host/dictetymon/DictetymonModel.kt:46`，文件 61 行 —— 本包内收口标记。 [PLAIN] 常规接受；[REJECTED] 无词条时切换折叠被拒；[DROPPED] 空白释义节点被过滤； [INVA
- `EtymonStage` enum class，`core/host/dictetymon/DictetymonModel.kt:55`，文件 61 行 —— 宿主四态：Ready  Degraded（有 droppedinvalid） Empty（无词条） Failed（契约对称预留）。 *
- `DictetymonStats` data class，`core/host/dictetymon/DictetymonStats.kt:11`，文件 35 行 —— 词源链统计只读快照（累计计数，不参与状态判定）；data class 由编译器生成 copyequalshashCodetoString，本
