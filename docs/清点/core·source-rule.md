# core / source/rule 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `RuleExpr` sealed interface，`core/source/rule/RuleExpr.kt:15`，文件 83 行 —— 单步取数规则表达式（sealed 封闭四态）。 〔分工边界〕本层只做**规则表达**：把一条规则原文归类成带前缀的表达式并留存原文， **不
- `RuleStats` data class，`core/source/rule/RuleStats.kt:19`，文件 43 行 —— 规则计数单体（monoid）：正常解析步数 [parsed] 与降级 Literal 步数 [degraded] 的纯数值累加。 〔代数口径
- `SelectorChain` data class，`core/source/rule/SelectorChain.kt:12`，文件 41 行 —— 规则选择链：一条取数规则拆成多步表达式，按顺序串联（纯表达，不执行链式取值）。 〔分工边界〕本件只做 `>>` 切分、逐步 [parseEx
- `UrlTemplate` data class，`core/source/rule/UrlTemplate.kt:15`，文件 53 行 —— URL 模板：把 `{key}` 占位符按变量表展开为最终地址（纯字符串替换，纯 JVM）。 〔分工边界〕本件只做占位符替换与绝对地址判定，
