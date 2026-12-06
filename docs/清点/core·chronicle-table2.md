# core / chronicle/table2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `KeySpec` data class，`core/chronicle/table2/Order.kt:9`，文件 44 行 —— 排序键：字段名与升降序；空值恒排末位，不受方向影响。 @param field 行表中的字段名 @param descending true
- `RowOrder` object，`core/chronicle/table2/Order.kt:17`，文件 44 行 —— 多键排序：主键先比，同键回落次一键；空值（null  空白串）一律排末位。 行表为 字段 → 可空字符串 的映射；[sort] 返回新列表，
- `Row` data class，`core/chronicle/table2/Row.kt:9`，文件 27 行 —— 对齐后的一行。 @param cells 补齐后的各列文本；超宽单元格保留全文，不截断 @param overflow 任一列单元格原始长度
- `TableRowStats` data class，`core/chronicle/table2/TableStats.kt:11`，文件 56 行 —— 表格批次只读统计快照。 @param rowCount 行数 @param overflowCount 含超宽单元格的行数 @param n
- `TableRowStatsRecorder` class，`core/chronicle/table2/TableStats.kt:28`，文件 56 行 —— 表格统计累加器：对齐行就地上报，[snapshot] 冻结一帧只读快照。 行长均值按行摊：行长反映「一行占多少版面」，按单元格摊会被列数多的
