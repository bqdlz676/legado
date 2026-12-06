# core / render/flow2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Box2` class，`core/render/flow2/Box.kt:12`，文件 60 行 —— 行盒装填：按可用宽与词宽表把词序列折成若干行。 口径：当前行放得下就放；放不下另起一行；单词超宽时独占一行。 兜底理由：超宽词若截断或丢弃，
- `FlowStats2` data class，`core/render/flow2/FlowStats.kt:13`，文件 59 行 —— 折行链路画像只读快照：装填次数、超宽独占数、空行数、平均行宽。 口径：计数在装填链路里持续累加，快照冻结一帧，对账基于同一帧数字。 @par
- `FlowStats2Recorder` class，`core/render/flow2/FlowStats.kt:30`，文件 59 行 —— 可变累加器：装填事件与行宽就地上报，[snapshot] 冻结一帧。 本层只计数与求均值，折行归 [Box2]、摊白归 [Justify2]
- `Justify2Result` data class，`core/render/flow2/Justify.kt:9`，文件 45 行 —— 两端对齐结果。 @param extraPerGap 每个词间间隙额外摊到的空白（行内单位宽） @param ragged true＝间隔数
- `Justify2` object，`core/render/flow2/Justify.kt:21`，文件 45 行 —— 两端对齐：遗留空白按间隔数摊到间隙。 口径：spare = 可用宽 − 实占宽，均摊到 gaps = 词数 − 1 个间隙； 间隔为 0 时
