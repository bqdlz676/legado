# W611 统计报表文本导出（纯 JVM Kotlin）· 写码回执（20261206）

范围：`core/src/main/java/io/legado/app/core/stats/exporttext/{cell,csv,lines}` 三包 12 件主代码 + 3 件 JUnit 测试；只新增，未改既有文件，未 git 写，未本地编译，未联网。缺口来源：`docs/清点-功能面总账-20261206.md` 第 11 行统计未入库段。

## 1. 清单（主代码合计 475 行）
- cell：CellText(32) 单格转义，null→空串，含逗号/引号/换行整体加引号、内部引号翻倍；CellWidth(32) 可见宽度，全角记 2；CellNumber(47) 整数无小数、定点小数、负零归一；CellPercent(19) 0..1 转一位小数百分号，越界钳 0..100。
- csv：CsvTable(48) 不可变表，短行补空列、长行截断并计 droppedCells；CsvBuild(39) 整段拼装，行尾统一 `\n`、末行带换行、BOM 两档；CsvQuote(23) 整行引号判定与包裹，口径同 CellText；CsvLimit(93) 行数/单行宽度双上限，截断后表尾追加说明行，计数留痕。
- lines：LineRow(28) 标签+值+缩进档，负档钳 0；LineBuild(45) 标签列宽取最长，左/右对齐，缩进每档两空格；LineEmpty(24) 空表兜底一行说明，恒非空；ExportTrace(45) 行数、UTF-8 字节估算、截断标记。

## 2. 口径规则
- 转义：逗号、双引号、`\n`、`\r` 触发包裹；包裹内 `"` 翻倍；CellText 与 CsvQuote 同一判定字符集。
- 宽度：CJK/假名/谚文/全角形式记 2，其余记 1；限额裁字按整字符丢弃，不全角切半。
- 数字：负零经 `== 0.0` 折正零；四舍五入走 kotlin.math.roundToLong，不依赖 Locale；百分比钳制后再乘 100。
- 表归一：列数取表头；补齐用空串，超出格子计入 droppedCells；限额说明行单格入表，由表归一补空列。
- 排版：标签列宽取最长标签可见宽度；空批 LineBuild 返空串，LineEmpty 兜底；留痕行数按 `\n` 计数，字节按 ASCII 1 / 其余 3 估算。

## 3. 测试条数（org.junit，禁 kotlin.test）
- CellExportTest 16 例 21 断言：逗号/引号/换行转义、null 空串、全角列宽、混排、最宽、整数、定点、负零、百分比正常/越上限/越下限。
- CsvExportTest 12 例 28 断言：列数、短行补空、长行截断留痕、末行换行、BOM 两档、逗号转义、整行引号翻倍、行数截断说明、宽度截断计数、未超限无留痕。
- LinesExportTest 14 例 23 断言：缩进钳零、左右对齐、缩进空格、空批空串、兜底非空、空白提示回落、非空不套兜底、行数计数、ASCII/汉字字节、截断留痕、空文本零行。合计 42 例 72 断言。

## 4. 未验证项
- 编译与单测运行待云端 CI（本地禁编译、禁联网）；文件写入、编码落盘、上层接线索取归接线层，本包不做 IO；不碰 host/statsheet、stats/heat、stats/rank 三层既有件。

DUP: 已对照 milestone/StatsExport、rank/view、statsheet/view 既有件；本包为独立纯字符串拼装工具层，未复用既有实现，无重复入库，未删改既有。
RECEIPT: W611 | 新建 12 | 测试 72 断言 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W611-批单-statsexport-20261206.md
