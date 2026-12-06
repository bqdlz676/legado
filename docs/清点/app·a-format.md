# app / a/format 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Clock` object，`a/format/Clock.kt:9`，文件 45 行 —— 相对时间格式化：刚刚  x秒前  x分钟前  x小时前  昨天  日期。 非法口径：未来时间（[epochSecond] 晚于 [now]）
- `FormatStats` data class，`a/format/FormatStats.kt:10`，文件 53 行 —— 格式化画像只读快照。 @param formatted 格式化调用总次数（含 invalid  future 兜底） @param inva
- `FormatStatsRecorder` class，`a/format/FormatStats.kt:27`，文件 53 行 —— 格式化计数累加器：三路分别上报，快照冻结一帧。 为什么分三个 record 入口：普通、invalid、future 来自不同判定分支， 到
- `SizeUnit` object，`a/format/Unit.kt:14`，文件 47 行 —— 数值单位格式化：字节（BKBMBGB）与中文量级（万亿）两套。 为什么对象名不用 `Unit`：`Unit` 与 kotlin.Unit 同
