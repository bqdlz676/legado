# 写码批单 W704 章节标题层级

## 一、任务概述
- 范围：headinglevel 三子包（level/toc/style），纯 JVM Kotlin，全部新建，不改任何既有文件。
- 链路：LevelProbe 探测 → LevelNormalizer 归一 → LevelQuota 配额 → TocDraftBuilder 草稿 → TocRepair 偏移修复 → HeadingStyleMap/Spacing/Fallback 样式。

## 二、文件清单
- 生产 P=core/src/main/java/io/legado/app/core/headinglevel/
  - level/HeadingNode.kt、level/LevelProbe.kt、level/LevelNormalizer.kt、level/LevelQuota.kt
  - toc/TocEntryDraft.kt、toc/TocDraftBuilder.kt、toc/TocRepair.kt、toc/TocNumberStrip.kt
  - style/HeadingStyle.kt、style/HeadingStyleMap.kt、style/HeadingSpacing.kt、style/HeadingFallback.kt
- 测试 T=core/src/test/java/io/legado/app/core/headinglevel/
  - LevelProbeTest.kt、TocDraftBuilderTest.kt、HeadingStyleMapTest.kt

## 三、验收标准
- 每测试文件 ≥11 断言；覆盖五类前缀、未知 -1、不跳级、首节点提升 1、cap 兜底 4、层级过滤、前缀去除、空标题回退、修复计数、不丢条目、四档预设、越界夹紧、空表兜底、上留白非负。
- 禁 android/androidx/java.io/java.time/coroutines/日志/随机/系统时钟；无时间入参需求；测试仅 org.junit.Test + org.junit.Assert.*。

## 四、边界与迂回
- 空样式表/空目录/空标题均有兜底，不留空白态；未知层级继承前值，无前值保留 -1；maxLevel<=0 兜底 4；偏移倒退就地夹平不排序不丢条目。

## DUP
- 无跨单重复：level/toc/style 为本单新增子包，未复用或改动既有实现。

## RECEIPT
- 写码子 AI 回填：12 生产件 + 3 测试件绝对路径与行数；三测试断言条数；落盘核对结果。

## CI
- 禁本地编译（不跑 gradlew/gradle/javac/kotlinc）；云端 CI 绿 + 单测全绿方算过；红则最小改动立即 push 修红。

## OUT
- 产物：12 生产件 + 3 测试件 + 本批单；无既有文件改动；无未落盘项。
