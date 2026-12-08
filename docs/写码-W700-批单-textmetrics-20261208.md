# W700 文本度量 批单（textmetrics）2026-1208

## 一、任务范围
- 纯 JVM Kotlin 度量层：计数 count、速度 speed、装填 fit 三个子包。
- 全部新建，不改任何既有文件；不接入 UI/排版引擎，仅提供可单测的纯函数与数据类。
- 禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统时钟；时间以入参毫秒为准。

## 二、生产清单（12 件，main/java/io/legado/app/core/textmetrics/）
- count/CountReport.kt：chars/words/paragraphs 计数结果数据类。
- count/CharacterCounter.kt：visible 去空白与零宽；withSpace 留空白剔零宽。
- count/WordCounter.kt：中文按字、拉丁按词、连续数字一词、标点不计。
- count/ParagraphCounter.kt：连续空行一次分界；全空回 0。
- speed/ReadSpeedModel.kt：cjkPerMinute/latinPerMinute，companion DEFAULT。
- speed/EtaEstimator.kt：占比夹 0..1；速度 0 走默认兜底，不除零，返回毫秒。
- speed/ProgressEta.kt：remaining 夹 0..1，结果夹 0..totalMs。
- speed/SpeedSanitizer.kt：两速度夹 60..1500。
- fit/FitPlan.kt：linesPerPage/pages/overflow，overflow 绝不丢字。
- fit/LineEstimator.kt：false 向上取整，true 整行数；非法行宽兜底 1。
- fit/PageTrimmer.kt：本页/剩余两段；按码点切，代理对不切半。
- fit/FitPlanner.kt：参数 <=0 兜底 1；估算总页数并保留尾部原文。

## 三、测试清单（3 件，test/java 镜像包路径）
- count/CharacterCounterTest.kt：零宽清除、空白不计、中文按字、数字整词、连续空行、全空 0。
- speed/EtaEstimatorTest.kt：占比夹紧、零速度兜底、remaining 两端夹紧、clamp 上下限。
- fit/FitPlannerTest.kt：参数兜底 1、overflow 不丢、向上取整、代理对不切半。
- 测试仅用 org.junit.Test 与 org.junit.Assert.*；每子包断言 ≥11。

## 四、约束与验收
- 禁 gradlew/gradle/javac/kotlinc，编译只走云端 CI；禁任何 git 命令。
- 每条规则一行注释说明为什么/适用条件；边界值全部兜底，不留空白态。
- 验收：三测试全绿；生产 12 件落盘；无对既有文件的修改。

## DUP（重复与跨模块问题记录）
- 无跨模块改动；count 被 speed/fit 单向依赖，未反向引用。
- 码点切分逻辑仅 PageTrimmer 持有，LineEstimator 只做宽度估算，避免重复实现。

## RECEIPT / CI / OUT
- RECEIPT：本批单随代码一并落盘 docs/；文件清单见第二节。
- CI：本地不编译，待云端 CI 跑测试；红则最小改动修红再 push。
- OUT：产物为 12 生产件 + 3 测试件 + 本批单；无 APK 产出。
