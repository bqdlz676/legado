# core / core/card 类清单（机检）

类 6 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `CardSizeNegotiator` object，`core/card/CardSizeNegotiator.kt:16`，文件 368 行 —— 卡片尺寸协商纯 JVM 内核：给定卡片类型、标题  描述  出处三行文本与可用宽，算出 最小高、各行行数与溢出处置（截断  省略号  换行上
- `LineKind` enum class，`core/card/CardSizeNegotiator.kt:186`，文件 368 行 —— 三行槽位：标题  描述  出处；槽位决定行数上限与字号取值。
- `CardType` enum class，`core/card/CardSizeNegotiator.kt:208`，文件 368 行 —— 12 类卡片规格常量表（照切片-25 命名，不增删）；每类给标题  描述  出处字号与最小  最大高。 字号只引用原文值；规格未给 dp 高
- `CardLineLayout` data class，`core/card/CardSizeNegotiator.kt:271`，文件 368 行 —— 单行折行决策（不可变纯数据）。 @param kind 槽位（标题  描述  出处）。 @param charsPerLine 每行可容字数
- `CardSizeLayout` data class，`core/card/CardSizeNegotiator.kt:291`，文件 368 行 —— 卡片尺寸协商落定布局（不可变纯数据；各成功态的载荷）。 @param type 落定的卡片类型。 @param title 标题槽折行决策。
- `CardSizeResult` sealed class，`core/card/CardSizeNegotiator.kt:304`，文件 368 行 —— 卡片尺寸协商封闭结果：容纳  抬到下限  超上限  宽非法  未知类型  标题缺失 六态互斥，禁 `null`。 视觉样式不在本件：省略号字
