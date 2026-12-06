# core / data/parse 类清单（机检）

类 19 个，跨文件 5 个，其中简单类名在他处另有同名 4 个。

- `AncientPlace` data class，`core/data/parse/AncientCoords.kt:32`，文件 179 行 —— 古地名条目：名  类别  经纬度  定位方法  锚点说明  置信度。 *
- `AncientCoords` class，`core/data/parse/AncientCoords.kt:46`，文件 179 行 —— 古地名坐标表：条目经构造注入；生产经 [fromRegistry] 接注册表句柄， 测试经 [fromText] 注入内联样本，两条路径共用
- `Asterism` data class，`core/data/parse/AsterismCatalog.kt:24`，文件 231 行 —— 星官条目：编号  名  上属分组（三垣  二十八宿） 出处。 *
- `AsterismMember` data class，`core/data/parse/AsterismCatalog.kt:32`，文件 231 行 ⚠同名2处 —— 成员条目：所属星官  位次  成员星编号  是否连下一颗  出处  置信度。 *
- `AsterismCatalog` class，`core/data/parse/AsterismCatalog.kt:45`，文件 231 行 —— 星官目录：目录与成员经构造注入；生产经 [fromRegistry] 接注册表句柄， 测试经 [fromText] 注入内联样本，两条路径共
- `CsvTable` internal object，`core/data/parse/AsterismCatalog.kt:168`，文件 231 行 —— 轻量 CSV 解析：表头 + 行映射 + 坏行清单；口径与 [TsvTable] 对齐， 仅分隔符与引号规则不同。独立成内部件，供星官目录专
- `GanzhiDay` data class，`core/data/parse/CalendarTables.kt:32`，文件 362 行 ⚠同名2处 —— 干支日条目：日期 → 日干支；weekday  儒略日为附记，可空。 *
- `GanzhiYear` data class，`core/data/parse/CalendarTables.kt:40`，文件 362 行 ⚠同名2处 —— 年柱条目：年份 → 年干支  生肖；era_ref 为附记出处，可空。 *
- `SolarTerm` data class，`core/data/parse/CalendarTables.kt:48`，文件 362 行 ⚠同名2处 —— 节气条目：公历年份 + 节气名 + 交节时刻；太阳黄经附记，可空。 *
- `NewMoon` data class，`core/data/parse/CalendarTables.kt:56`，文件 362 行 —— 朔日条目：朔望时刻 + 朔望月序号 + 月长（日）；时刻缺失整条不进就近检索。 *
- `ShushuEntry` data class，`core/data/parse/CalendarTables.kt:63`，文件 362 行 —— 术数条目：分类（liushi_jiazi  nayin  wuxing  jianchu  xun_kong）+ 键值 + 备注。 *
- `CalendarTables` class，`core/data/parse/CalendarTables.kt:74`，文件 362 行 —— 历法查询表：五表经构造注入；生产经 [fromRegistry] 接注册表句柄， 测试经 [fromText] 注入内联样本，两条路径共用同
- `MeasureEntry` data class，`core/data/parse/MeasureCurrencyTables.kt:25`，文件 202 行 —— 度量衡条目：一个古制单位折合多少基准单位（base_unit）。 *
- `CurrencyEntry` data class，`core/data/parse/MeasureCurrencyTables.kt:36`，文件 202 行 —— 钱币条目：朝代通行区间  材质  单位；ratio_note 记钱重  当值  换算背景。 *
- `MeasureCurrencyTables` class，`core/data/parse/MeasureCurrencyTables.kt:51`，文件 202 行 —— 度量衡 + 货币查询表：条目经构造注入；生产经 [fromRegistry] 接注册表句柄， 测试经 [fromText] 注入内联样本，两
- `TsvRow` data class，`core/data/parse/TsvTable.kt:25`，文件 163 行 —— 一行有效记录：行号回填 + 有序字段值（空单元格为 null）。 *
- `TsvMalformed` data class，`core/data/parse/TsvTable.kt:43`，文件 163 行 —— 坏行记录：列数不符  无法解析的行；保留行号、原因与原始行，供降级统计。 *
- `TsvTable` data class，`core/data/parse/TsvTable.kt:53`，文件 163 行 —— 解析结果：表头名序、行映射（表头名 → 字段值）、坏行清单。 *
- `TsvTableParser` object，`core/data/parse/TsvTable.kt:67`，文件 163 行 —— 解析器入口：全量收集与流式回调两套口径共用同一套行拆分规则。 为什么拆两套：干支日表实测 73,414 行，全量塞内存会抬高内核驻留； 重表
