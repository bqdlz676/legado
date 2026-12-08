# 写码批单 W715 bookidentity（同名书合并）20261208

## 一、背景与范围
- 目标：为同名书合并提供纯 JVM 归一/匹配/归组三段能力，不依赖 Legado 既有界面。
- 约束：纯 JVM Kotlin；禁 android/androidx/java.io/java.time/coroutines/日志/随机/系统时钟；时间经入参（本单无时钟需求）。
- 范围：bookidentity 下 norm/match/merge 各 4 件生产件 + 3 件测试；全部新建，不改既有文件。

## 二、生产件清单
### norm（归一）
1. norm/TitleNormalizer.kt — 全角半角/标点/版本后缀/繁简小表/小写
2. norm/AuthorNormalizer.kt — 著译尾缀/国籍括号/多作者排序拼接
3. norm/IsbnCheck.kt — 10/13 位提取与校验位复核，非法回 null
4. norm/NormPair.kt — title/author 规范串数据类
### match（匹配）
5. match/CandidateScore.kt — 总分 + 三项命中布尔位
6. match/Matcher.kt — ISBN +0.6 / 书名相同 +0.35 / 包含 +0.2 / 作者 +0.2，夹紧 0..1
7. match/MatcherBatch.kt — topK 降序、同分下标升序、k<=0 回空
8. match/Threshold.kt — score >= min 判定，默认 0.75f
### merge（合并）
9. merge/MergePlan.kt — keepIndex/dropIndexes/reason
10. merge/Planner.kt — 过阈值最高分归组，未过阈值不合并
11. merge/MergeReport.kt — plans/unmatched 数据类
12. merge/ReportBuilder.kt — unmatched=total-并入数，负值夹 0

## 三、测试清单
- TitleNormalizerTest.kt：全角半角、标点/后缀、繁简、小写、作者尾缀、多作者排序、ISBN 校验位
- MatcherTest.kt：ISBN/标题/作者加分、标题包含、总分夹紧、topK 排序与 k=0、阈值接受拒绝
- PlannerTest.kt：最高分归组、未过阈值不合并、unmatched 夹 0、空矩阵、边界分

## 四、验收标准
- 每子包恰好 4 个生产件；测试断言 ≥11 条/件；每条规则带一行注释说明为什么/适用条件。
- 禁本地编译；云端 CI 编译 + 单测全绿后方可交付。

## DUP 重复约束
- 全部新建，不改/不覆盖任何既有文件；不留旧格式兼容层；无日志、无随机、无系统时钟。

## RECEIPT / CI / OUT
- RECEIPT：子 AI 回报每文件绝对路径 + 行数、三个测试断言条数、批单路径。
- CI：云端 CI 绿 + 单测全绿；本地禁跑 gradlew/gradle/javac/kotlinc，禁任何 git 命令。
- OUT：未过阈值项保持独立；unmatched 负值夹 0；各边界均有兜底，无空白态。
