# core / timeline 类清单（机检）

类 4 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `EraAxisTicks` object，`core/timeline/EraAxisTicks.kt:28`，文件 423 行 —— 纪年时间轴刻度分段纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。 为什么归 core：把一段纪年区间切成时间轴刻度、并把朝代分段
- `MarxEntry` data class，`core/timeline/MarxTable.kt:26`，文件 97 行 —— 马克思年表条目：一条时间地点事件记录。 *
- `ParseResult` data class，`core/timeline/MarxTable.kt:42`，文件 97 行 —— 解析结果：条目清单 + 告警字符串清单；两类清单均不可变快照。 *
- `MarxTable` object，`core/timeline/MarxTable.kt:48`，文件 97 行 —— 年表解析器：纯函数，重复调用结果一致，无全局可变状态。 *
