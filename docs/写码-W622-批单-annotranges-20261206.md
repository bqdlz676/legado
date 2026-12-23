# W622 高亮标注·区间合并 / 重叠裁切 / 色阶选择（纯 JVM Kotlin）· 写码回执（20261206）

范围：`core/src/main/java/io/legado/app/core/annotate/ranges/{merge,clip,palette}` 三包 12 件主代码 + 3 件 JUnit 测试；只新增，未改既有，未 git 写，未本地编译，未联网。

## 12 件清单
- merge：RangeSegment(半开 [start,end) 段 + 零长判定)；MergePolicy(相接并 / 越界钳 / 章长表策略)；MergeReport(处置计数 + RangeMergeTrace 留痕)；RangeMerger(逆序归一、越界钳制、零长剔除留痕、同章贪心合并、跨章不并、noteId 留首非空)。
- clip：ClipSegment(旧段 + 注 id)；ClipReport(存活 / 全盖 / 裂片 / 新段零长计数 + ClipTrace 留痕)；ClipResult(存活片 + 全盖快照)；RangeClipper(新段并集遮罩、同章求差集、左右残片、整盖留痕、跨章不相交)。
- palette：HighlightKind(类型语义常量 + KNOWN 清单)；PaletteScheme(类型→条目映射 + 兜底条目 + ShadePair 深浅套配)；PaletteEntry(选定 token + 原类型键 + 兜底标记)；PalettePicker(单选兜底、批量同名 token 去重、按名升序确定性)。

## 口径与规则
- 纯度：纯 JVM，不 import android/androidx/java.io/java.time/协程/日志/随机/系统钟；本层不涉时间，无 nowMs 入参；同输入两次调用逐字一致。
- merge：半开区间；相接并入口径 next.start<=cur.end，仅重叠口径 <；章长未知只钳负起点不裁尾；钳后零长归零长剔除；脏章序剔除留痕。
- clip：旧段 - 新段并集；残片非零长才输出；全盖段进 covered 留痕；新段逆序归一、零长忽略计数；输出按章序 / 起点 / 终点 / id 升序。
- palette：输出语义 token 名非颜色值；未知 / 空串落兜底并标 matchedFallback；去重保留首条，再按 tokenName 升序；深浅成对不临时拼名。

## 测试条数（org.junit.Test + Assert.*，禁 kotlin.test）
- MergeTest 12 例 31 断言；ClipTest 13 例 28 断言；PalettePickTest 12 例 18 断言；合计 37 例 77 断言。

## 未验证项
- 编译与单测运行、与上层接入层 / UI 对接待云端 CI 与后续单（本地禁编译、禁联网）；色值解析、持久化、回显归接线层，本层不定义。

DUP: 对照 annotate 既有件（AnchorRelocator/AnnotationAnchor/AnnotationExport/AnnotationThread/AnnotationValidity/BookmarkCluster/HighlightLayerGrouping）与 core 其他子包：拟建简单名 RangeSegment/MergePolicy/MergeReport/RangeMerger/RangeMergeOutcome/RangeMergeTrace/ClipSegment/ClipReport/ClipResult/RangeClipper/ClipTrace/HighlightKind/PaletteScheme/KindTokenSpec/ShadePair/PaletteEntry/PalettePicker 无重名；避让既有 MergeOutcome/TraceEntry/MergeResult/ColorToken/MergeTrace/PaletteToken，未复用其实现，无需 FQN 隔离。

RECEIPT: W622 | 新建 15 | 测试 77 断言 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W622-批单-annotranges-20261206.md
