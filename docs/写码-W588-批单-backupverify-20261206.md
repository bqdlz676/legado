# W588 备份恢复「校验与检索」层 · 写码回执（20261206）

范围：`core/src/main/java/io/legado/app/core/backup/verify/` 三包 12 件主代码 + 3 件 JUnit 测试；只新增，未改旧文件，未 git add/commit/push，未本地编译，未联网。纯 JVM：无 android/ui/io/nio/协程/日志/随机/系统时钟，时刻由 `nowMs: Long` 入参；测试只用 org.junit。

## 1. 12 件清单与行数

- hash（4）：`DigestSpec`(27) 算法标识+摘要长度；`DigestCalc`(31) 对 ByteArray 纯函数摘要；`DigestCompare`(26) 恒定时间比较；`DigestManifest`(50) 路径→摘要不可变清单+重复路径判定。
- check（4）：`VerifyItem`(40) 单条四态裁决；`VerifyResult`(51) 整批四态+失败项列表；`VerifyPolicy`(35) 首败是否继续+失败上限；`VerifyReport`(47) 中文人读报告行。
- index（4）：`BackupEntry`(30) 书 id/书名/章数/产生时刻/分卷号/大小；`BackupIndex`(54) 按 id 分桶 add/remove/查询；`IndexQuery`(44) id/时间段/大小阈值过滤；`IndexSort`(22) 时间倒序+同名 id 兜底稳定排序。
- 测试 3 件：`DigestHashTest`(136，17 @Test / 25 断言)、`VerifyCheckTest`(148，16 @Test / 34 断言)、`BackupIndexQuerySortTest`(178，15 @Test / 33 断言)。

## 2. 契约与判据

- hash：规格不自洽、算法不可用、产出宽度与规格不符 → 摘要 null，禁当通过；比较长度不等直接 false，等长不短路扫完累计差值；重复路径先到摘要入册，路径名进 `duplicatePaths` 留痕。
- check：仅 MATCH 计通过；四态 EMPTY/ALL_PASS/ALL_FAIL/PARTIAL_FAIL 按通过数归组；`shouldStop` 先判上限再判首败；报告首行结论、次行汇总、失败逐条，null 摘要写「无」。
- index：六字段全等重复登记幂等；查询 null/空白即该维不限，颠倒上下界为空集；排序链 时刻倒序→书名→id→分卷号→体积，键全等保留原序（稳定）。

## 3. 边界与兜底

- 空数据：空清单落 EMPTY 两行报告；空索引 `all/byBookId` 返空表；空列表排序仍为空，不抛异常、不留空白态。
- 非法入参：章数/分卷号/体积负数、id/书名空白由 `isValid` 标记；规格长度 0、算法名空白不出摘要；颠倒区间不崩返空集。
- 不可变：清单摘要入册与回查均拷贝，外部改不到表内字节；条目为不可变快照，索引不把可变集合对外暴露。

## 4. 未验证项

- 编译与单测未本地跑（禁 gradle/javac/kotlinc），待云端 CI；断言仅静态走查括号/when 穷尽/后缀。
- 本层不读盘、不联网、不读时钟；落盘读写、分卷计划归既有 model/plan/io 件，本层不重做。
- 暂无生产调用方，待后续接线单；摘要走 JDK `MessageDigest`，口径与既有 pack 包一致。

DUP: 只做校验与索引，不重做既有读写与分卷计划；新符号除 `VerifyResult` 简单名外全仓 core/main 无同名主件。`VerifyResult` 与 `core.pack.VerifyResult`、`core.backup.BackupSegmenter.VerifyResult` 简单名相同、FQN 不同，本包 `...backup.verify.check.VerifyResult` 未 import 既有两件；`index.BackupEntry` 与 `model.BackupEntry` 同理 FQN 区分。

RECEIPT: W588 | 新建 15（main 12 + test 3）| 测试 48 条 @Test / 92 断言 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W588-批单-backupverify-20261206.md
