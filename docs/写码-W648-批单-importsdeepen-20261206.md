# W648 批单 · 导入深化（元数据抽取 / 编码嗅探 / 批量进度）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 53 行「导入」面（旧已入库 117 / 新已入库 541），本轮已落 imports 三包，此为二次深化。
- 批号 W648；主题：元数据抽取、编码嗅探、批量导入进度；全新建，未改 / 未删任何既有文件；core/imports/{path,sniff,dup}（W628）不动。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- meta（core/src/main/java/io/legado/app/core/importsdeepen/meta/）：MetaRules.kt、MetaNote.kt、MetaResult.kt、MetaExtractor.kt
- encoding（core/src/main/java/io/legado/app/core/importsdeepen/encoding/）：EncodingKind.kt、EncodingCandidate.kt、EncodingNote.kt、EncodingSniffer.kt
- progress（core/src/main/java/io/legado/app/core/importsdeepen/progress/）：ProgressCount.kt、ProgressNote.kt、ProgressReport.kt、ProgressTracker.kt
- 测试（core/src/test/java/io/legado/app/core/importsdeepen/）：MetaTest.kt、EncodingTest.kt、ProgressTest.kt

## 三、口径与硬约束
- meta：首尾若干行按标签模式抓书名 / 作者 / 简介；同名候选取先出现（先头后尾）；抓不到给「未知」兜底并留痕；空值按未命中；标签表集中在 MetaRules。
- encoding：BOM 判定 UTF-8 / UTF-16LE / BE；无 BOM 走 UTF-8 严格校验 + GB18030 双字节打分 + UTF-16 零字节模式；不确定给候选列表按置信度降序；null / 空数组兜底，绝不抛异常。
- progress：总数 / 成功 / 跳过 / 失败四计数；失败按原因分组（空原因归「未知原因」）；进度分位单调不回退；空批次给「无内容」；时间经 nowMs: Long 入参，不读系统钟。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；测试只用 org.junit.Test + Assert.*；每包断言 ≥11；每条规则写简短注释说明为什么。

## 四、自测结论
- 逐件 grep 确认 15 件全部落盘；main 件零第三方 import，仅用 Kotlin stdlib；禁词扫描零命中。
- 断言实调点计数：MetaTest 27、EncodingTest 26、ProgressTest 20，合计 73。
- 禁本地编译：未跑 gradlew/gradle/javac/kotlinc；编译只走云端 CI。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: io.legado.app.core.importsdeepen.meta.MetaResult ≡ io.legado.app.core.meta.BookMetadataMerger（元数据近名，分属两包，FQN 隔离）。
- DUP-2: io.legado.app.core.importsdeepen.encoding.EncodingSniffer ≡ io.legado.app.core.charset.CharsetDetector（编码嗅探近名，FQN 隔离）。
- DUP-3: io.legado.app.core.importsdeepen.encoding.EncodingCandidate ≡ io.legado.app.core.charset.CharsetCandidate（候选近名，FQN 隔离）。
- DUP-4: io.legado.app.core.importsdeepen.progress.ProgressTracker ≡ io.legado.app.core.importer.queue.ImportStats（计数近名，FQN 隔离）。
- DUP-5: io.legado.app.core.importsdeepen.progress.ProgressReport ≡ io.legado.app.core.importer.runner.ImportReport（报告近名，FQN 隔离）。
- DUP-6: io.legado.app.core.importsdeepen.progress.ProgressCount ≡ io.legado.app.core.importer.model.ImportProgress（进度计数近名，FQN 隔离）。

## RECEIPT
W648 | 新建 15 | 测试 73 断言 | 判废 0 | 对照组 0

## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节清单；测试断言分布：meta 27 / encoding 26 / progress 20。
