# core / provider/measure 类清单（机检）

类 4 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `CurrencyProvider` interface，`core/provider/measure/CurrencyProvider.kt:14`，文件 83 行 —— 历代钱币查询接缝（纯 JVM、确定性、零平台依赖）。 归属边界：条目检索与朝代过滤复用既有 [MeasureCurrencyTables]；
- `DefaultCurrencyProvider` class，`core/provider/measure/CurrencyProvider.kt:40`，文件 83 行 —— 默认装配实现：内部持有一张解析表；进位常量委托解析层 companion，避免两处各写一份。
- `MeasureProvider` interface，`core/provider/measure/MeasureProvider.kt:15`，文件 63 行 —— 度量衡查询接缝（纯 JVM、确定性、零平台依赖）。 归属边界：解析与线性换算口径复用既有 [MeasureCurrencyTables]，本
- `DefaultMeasureProvider` class，`core/provider/measure/MeasureProvider.kt:32`，文件 63 行 —— 默认装配实现：内部持有一张解析表；查询口径全部委托给解析表，保证两层不漂移。
