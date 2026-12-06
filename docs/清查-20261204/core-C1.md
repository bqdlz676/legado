数据源：origin/wip/q549-q553-20261129 @ 5958efb4b（git archive 干净导出，不含本地未提交改动）

# core 分区前段 29 包代码量统计（C1）

| 编号 | 分区 | 模块 | 路径 | 文件数 | 代码行数 | 非空行数 | 顶层声明数 | TODO标记数 | 测试文件数 | 测试行数 | 证据锚 |
| --- | --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| C1-001 | core | a11y | core/src/main/java/io/legado/app/core/a11y | 1 | 436 | 392 | 12 | 0 | 1 | 346 | core/src/main/java/io/legado/app/core/a11y/ReadingFocusOrder.kt::ReadingFocusOrder |
| C1-002 | core | a2 | core/src/main/java/io/legado/app/core/a2 | 417 | 34450 | 30853 | 1054 | 0 | 138 | 21840 | core/src/main/java/io/legado/app/core/a2/a11y2/A11yStats2.kt::A11yStats2 |
| C1-003 | core | annotate | core/src/main/java/io/legado/app/core/annotate | 7 | 2890 | 2639 | 7 | 0 | 7 | 1600 | core/src/main/java/io/legado/app/core/annotate/AnchorRelocator.kt::AnchorRelocator |
| C1-004 | core | anomaly | core/src/main/java/io/legado/app/core/anomaly | 5 | 2230 | 2007 | 7 | 0 | 5 | 1634 | core/src/main/java/io/legado/app/core/anomaly/AnomalyDirector.kt::AnomalyDirector |
| C1-005 | core | astro | core/src/main/java/io/legado/app/core/astro | 6 | 442 | 391 | 8 | 0 | 1 | 208 | core/src/main/java/io/legado/app/core/astro/deity/Deity.kt::Deity |
| C1-006 | core | audio | core/src/main/java/io/legado/app/core/audio | 2 | 673 | 602 | 2 | 0 | 2 | 601 | core/src/main/java/io/legado/app/core/audio/GainEnvelopePlanner.kt::GainEnvelopePlanner |
| C1-007 | core | backup | core/src/main/java/io/legado/app/core/backup | 2 | 841 | 757 | 2 | 0 | 2 | 600 | core/src/main/java/io/legado/app/core/backup/BackupRestoreArbiter.kt::BackupRestoreArbiter |
| C1-008 | core | badge | core/src/main/java/io/legado/app/core/badge | 1 | 444 | 397 | 10 | 0 | 1 | 336 | core/src/main/java/io/legado/app/core/badge/BookStateBadge.kt::BookStateBadge |
| C1-009 | core | batch | core/src/main/java/io/legado/app/core/batch | 1 | 346 | 311 | 1 | 0 | 1 | 304 | core/src/main/java/io/legado/app/core/batch/BatchImpactEstimator.kt::BatchImpactEstimator |
| C1-010 | core | book | core/src/main/java/io/legado/app/core/book | 5 | 464 | 409 | 5 | 0 | 1 | 160 | core/src/main/java/io/legado/app/core/book/catalog/BookCatalog.kt::BookCatalog |
| C1-011 | core | bootstrap | core/src/main/java/io/legado/app/core/bootstrap | 5 | 560 | 499 | 8 | 0 | 0 | 0 | core/src/main/java/io/legado/app/core/bootstrap/BootReport.kt::DomainStatus |
| C1-012 | core | bubble | core/src/main/java/io/legado/app/core/bubble | 7 | 3619 | 3162 | 83 | 0 | 7 | 2578 | core/src/main/java/io/legado/app/core/bubble/BubbleAnchorPlacer.kt::BubbleAnchorPlacer |
| C1-013 | core | cache | core/src/main/java/io/legado/app/core/cache | 2 | 698 | 623 | 2 | 0 | 2 | 537 | core/src/main/java/io/legado/app/core/cache/ChapterCacheEvictor.kt::ChapterCacheEvictor |
| C1-014 | core | campaign | core/src/main/java/io/legado/app/core/campaign | 35 | 10237 | 9226 | 77 | 0 | 28 | 7006 | core/src/main/java/io/legado/app/core/campaign/BattleOutcomeSummary.kt::BattleOutcomeSummaryContract |
| C1-015 | core | caption | core/src/main/java/io/legado/app/core/caption | 1 | 448 | 398 | 1 | 0 | 1 | 324 | core/src/main/java/io/legado/app/core/caption/FigureCaptionResolver.kt::FigureCaptionResolver |
| C1-016 | core | card | core/src/main/java/io/legado/app/core/card | 1 | 367 | 323 | 6 | 0 | 1 | 253 | core/src/main/java/io/legado/app/core/card/CardSizeNegotiator.kt::CardSizeNegotiator |
| C1-017 | core | charset | core/src/main/java/io/legado/app/core/charset | 1 | 432 | 391 | 6 | 0 | 1 | 241 | core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt::CharsetDetector |
| C1-018 | core | chronicle | core/src/main/java/io/legado/app/core/chronicle | 26 | 6400 | 5761 | 51 | 0 | 20 | 4063 | core/src/main/java/io/legado/app/core/chronicle/ChronicleEntry.kt::ChronicleEntry |
| C1-019 | core | component | core/src/main/java/io/legado/app/core/component | 4 | 908 | 808 | 19 | 0 | 3 | 621 | core/src/main/java/io/legado/app/core/component/ComponentDescriptor.kt::ComponentKind |
| C1-020 | core | compute | core/src/main/java/io/legado/app/core/compute | 74 | 27137 | 24374 | 355 | 0 | 66 | 15738 | core/src/main/java/io/legado/app/core/compute/AnnotationRubyLayout.kt::AnnotationRubyLayout |
| C1-021 | core | cover | core/src/main/java/io/legado/app/core/cover | 1 | 351 | 311 | 1 | 0 | 1 | 279 | core/src/main/java/io/legado/app/core/cover/CoverPlaceholderPlanner.kt::CoverPlaceholderPlanner |
| C1-022 | core | data | core/src/main/java/io/legado/app/core/data | 31 | 3998 | 3576 | 84 | 0 | 19 | 2257 | core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt::DataDomain |
| C1-023 | core | dedupe | core/src/main/java/io/legado/app/core/dedupe | 2 | 739 | 662 | 2 | 0 | 2 | 560 | core/src/main/java/io/legado/app/core/dedupe/ContentFingerprint.kt::ContentFingerprint |
| C1-024 | core | dict | core/src/main/java/io/legado/app/core/dict | 14 | 1584 | 1409 | 34 | 0 | 4 | 1042 | core/src/main/java/io/legado/app/core/dict/DictSenseRanker.kt::DictSenseRanker |
| C1-025 | core | export | core/src/main/java/io/legado/app/core/export | 1 | 414 | 374 | 1 | 0 | 1 | 250 | core/src/main/java/io/legado/app/core/export/ExportPlanner.kt::ExportPlanner |
| C1-026 | core | font | core/src/main/java/io/legado/app/core/font | 3 | 1112 | 978 | 23 | 0 | 3 | 855 | core/src/main/java/io/legado/app/core/font/FontFallbackResolver.kt::FontFallbackResolver |
| C1-027 | core | gesture | core/src/main/java/io/legado/app/core/gesture | 1 | 293 | 251 | 1 | 0 | 1 | 261 | core/src/main/java/io/legado/app/core/gesture/PageTurnGestureClassifier.kt::PageTurnGestureClassifier |
| C1-028 | core | globe | core/src/main/java/io/legado/app/core/globe | 40 | 11584 | 10174 | 263 | 0 | 33 | 6900 | core/src/main/java/io/legado/app/core/globe/CameraFocusContract.kt::CameraFocusContract |
| C1-029 | core | habit | core/src/main/java/io/legado/app/core/habit | 2 | 593 | 536 | 6 | 0 | 2 | 656 | core/src/main/java/io/legado/app/core/habit/DailyGoalRebalancePlanner.kt::GoalUnit |
| C1-TOTAL | core | 合计 | — | 698 | 114690 | 102594 | 2131 | 0 | 354 | 72050 | — |

## 口径说明

- 仅统计 `*.kt`；已排除任何 `build/` 目录。
- 文件数：`find <包路径> -name '*.kt' | wc -l`；代码行数：全部 kt 拼接后 `wc -l`；非空行数：`grep -cv '^[[:space:]]*$'`；顶层声明数：`grep -cE '^(internal |private |public |abstract |open |sealed |data |enum |value )*(class|object|interface|fun|val|var) '`；TODO/FIXME/未实现/NotImplemented 命中数为 0。
- 测试文件数/测试行数对应 `core/src/test` 下同名包；bootstrap 在快照中无测试目录，填 0。
- 数据源为远端分支快照，未读取本地工作区未提交改动。
