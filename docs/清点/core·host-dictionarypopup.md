# core / host/dictionarypopup 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DictionaryPopupHost` class，`core/host/dictionarypopup/DictionaryPopupHost.kt:24`，文件 174 行 —— 词典弹窗状态机迁移器（纯 JVM，可单测）。 职责：接收 [DictionaryEvent]，依据本包冻结的迁移规则产出下一个相位与显式 [
- `PopupPhase` enum class，`core/host/dictionarypopup/DictionaryPopupModel.kt:12`，文件 79 行 —— 弹窗五相位：空闲  加载中  释义就绪  未查到  失败。 *
- `DictResult` data class，`core/host/dictionarypopup/DictionaryPopupModel.kt:28`，文件 79 行 —— 词典查询结果快照。 @property word 命中词形；与当前查询词不一致的结果按 stale 丢弃。 @property phonet
- `DictionaryEvent` sealed interface，`core/host/dictionarypopup/DictionaryPopupModel.kt:38`，文件 79 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `DictMark` enum class，`core/host/dictionarypopup/DictionaryPopupModel.kt:60`，文件 79 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 空词被拒；[DEDUP] 同词加载中重复查询未重发； 
- `DictStage` enum class，`core/host/dictionarypopup/DictionaryPopupModel.kt:73`，文件 79 行 —— 宿主四态：必须显式落态。 [Ready] 常规；[Degraded] 曾有 stale 结果被丢弃；[Empty] 空闲无词；[Failed
- `DictionaryPopupStats` data class，`core/host/dictionarypopup/DictionaryPopupStats.kt:10`，文件 32 行 —— 词典弹窗统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 空词查询；去重数 = 同词加载中重
