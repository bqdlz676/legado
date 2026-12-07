# W660 批单 · 正文比对（align 段落对齐 / hunk 差异区间 / merge 按侧合并）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 53 行「导入」面（117/541，0 入库）、第 55 行「书源规则」面（378/598，0 入库），本轮补正文比对纯计算内核缺口。
- 批号 W660；主题：段落级 LCS 对齐、差异区间归并、按侧优先合并；全新建，未改 / 未删任何既有文件。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- align（core/src/main/java/io/legado/app/core/articlediff/align/）：
  AlignSide.kt、AlignPair.kt、AlignResult.kt、ArticleAligner.kt
- hunk（core/src/main/java/io/legado/app/core/articlediff/hunk/）：
  HunkKind.kt、Hunk.kt、HunkResult.kt、HunkMerger.kt
- merge（core/src/main/java/io/legado/app/core/articlediff/merge/）：
  MergePreference.kt、MergedSegment.kt、MergeResult.kt、ArticleMerger.kt
- 测试（core/src/test/java/io/legado/app/core/articlediff/）：align/AlignTest.kt、hunk/HunkTest.kt、merge/MergeTest.kt

## 三、口径与硬约束
- align：LCS 段落配对；空白段跳过并计数；超长段截到 2000 字并留痕；DP 段落上限 256，超限走位置兜底标 capped；时间 nowMs:Long 入参。
- hunk：MATCH/INSERT/DELETE/REPLACE/MOVED 五分类；同文本挪动双侧改 MOVED，不判删增；相邻同类区并并留痕并入条数；锚点上限 512 兜底。
- merge：LEFT_FIRST/RIGHT_FIRST/BOTH 三偏好；冲突段两侧原文并存；多重集合口径校验结果守恒；偏好 null 按 BOTH 兜底。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；测试只用 org.junit.Test + Assert.*；每包断言 ≥11；规则注释写明为什么 / 适用条件。

## 四、自测结论
- 逐件 grep 确认 15 件全部落盘；main 件零第三方 import，仅用 Kotlin stdlib。
- 断言实调点计数：AlignTest 23、HunkTest 22、MergeTest 32，合计 77。
- 禁本地编译：未跑 gradlew/gradle/javac/kotlinc；编译只走云端 CI。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: io.legado.app.core.articlediff.align.AlignResult ≡ io.legado.app.core.text.layout.hairline2.AlignResult（同名对齐结果，FQN 隔离）。
- DUP-2: io.legado.app.core.articlediff.merge.MergeResult ≡ io.legado.app.core.host.progressmerge.merge.MergeResult（同名合并结果，FQN 隔离）。
- DUP-3: io.legado.app.core.articlediff.merge.MergedSegment ≡ io.legado.app.core.annotate.ranges.merge.RangeSegment（段落区间近名，FQN 隔离）。
- DUP-4: io.legado.app.core.articlediff.merge.MergedSegment ≡ io.legado.app.core.dict.historyglue.merge.MergedEntry（合并条目近名，FQN 隔离）。

## RECEIPT
W660 | 新建 15 | 测试 77 断言 | 判废 0 | 对照组 0

## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节清单；测试断言分布：align 23 / hunk 22 / merge 32。
