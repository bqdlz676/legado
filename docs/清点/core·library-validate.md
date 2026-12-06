# core / library/validate 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `SourceVerdict` sealed interface，`core/library/validate/SourceValidator.kt:11`，文件 63 行 —— 书源校验封闭结论：通过  驳回（带逐条理由）。 为什么不用抛异常表达驳回：校验是「批量过清单」场景，一条坏源不应中断整批； 结论落成 sea
