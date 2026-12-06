# 测试代码与构建脚本代码量统计（test-T）

**数据源：origin/wip/q549-q553-20261129 @ 5958efb4b**（git archive 干净导出快照目录 `legado-origin-5958efb4b`，等于 GitHub 远端那份代码，不含本地未提交改动）。

## 统计口径

- 代码行数：`cat 文件 | wc -l`；非空行数：`grep -cv '^[[:space:]]*$'`；TODO 标记数：`grep -rE 'TODO|FIXME|未实现|NotImplemented'` 命中行数。
- 代码文件扩展名：测试与主代码均统计 `.kt`、`.java`；`app/src/androidTest/assets/` 下 12 个 epub/pdf/json/svg/md/sql/.gitattributes 为测试资产文件，未计入代码量。
- 占比口径：测试分组行 = 该组代码行数 / 全部测试代码总行数；源码/测试比例行 = 测试行数 / 主代码行数；构建脚本行占比记 `—`。
- `T-TOTAL` 合计行只汇总测试代码与构建脚本，不含「源码/测试比例」派生行，避免与既有测试行、主代码行重复计数。
- 未在快照中发现的项记 0；本文件只做代码与脚本量统计，不评价 CI 历史、不引用文档结论。

## 一屏摘要

- 测试总文件数：**1650**（core 866 + app 724 + androidTest 60）
- 测试总行数：**268149**（非空 237769，TODO 2）
- 主代码总行数：**530316**（core 249109 + app 281207）
- 测试/主代码比例：整体 **50.56%**；core **62.08%**（154645/249109）；app **40.36%**（113504/281207）。
- 构建脚本与数据脚本合计：文件 336，行数 122724（Gradle 3 个、workflows 5 个、Python 308 个、Shell 19 个）。

## 明细表

| 编号 | 分区 | 模块 | 路径 | 文件数 | 代码行数 | 非空行数 | TODO标记数 | 占比 | 证据锚 |
|---|---|---|---|---|---|---|---|---|---|
| T-001 | core单元测试 | a11y | core/src/test/java/io/legado/app/core/a11y | 1 | 346 | 319 | 0 | 0.13% | ReadingFocusOrderTest.kt |
| T-002 | core单元测试 | a2 | core/src/test/java/io/legado/app/core/a2 | 138 | 21840 | 19554 | 0 | 8.14% | core/src/test/java/io/legado/app/core/a2 |
| T-003 | core单元测试 | annotate | core/src/test/java/io/legado/app/core/annotate | 7 | 1600 | 1457 | 0 | 0.60% | core/src/test/java/io/legado/app/core/annotate |
| T-004 | core单元测试 | anomaly | core/src/test/java/io/legado/app/core/anomaly | 5 | 1634 | 1452 | 0 | 0.61% | core/src/test/java/io/legado/app/core/anomaly |
| T-005 | core单元测试 | astro | core/src/test/java/io/legado/app/core/astro | 1 | 208 | 179 | 0 | 0.08% | DeityIndexTest.kt |
| T-006 | core单元测试 | audio | core/src/test/java/io/legado/app/core/audio | 2 | 601 | 541 | 0 | 0.22% | core/src/test/java/io/legado/app/core/audio |
| T-007 | core单元测试 | backup | core/src/test/java/io/legado/app/core/backup | 2 | 600 | 539 | 0 | 0.22% | core/src/test/java/io/legado/app/core/backup |
| T-008 | core单元测试 | badge | core/src/test/java/io/legado/app/core/badge | 1 | 336 | 303 | 0 | 0.13% | BookStateBadgeTest.kt |
| T-009 | core单元测试 | batch | core/src/test/java/io/legado/app/core/batch | 1 | 304 | 281 | 0 | 0.11% | BatchImpactEstimatorTest.kt |
| T-010 | core单元测试 | book | core/src/test/java/io/legado/app/core/book | 1 | 160 | 145 | 0 | 0.06% | BookCatalogKernelTest.kt |
| T-011 | core单元测试 | bubble | core/src/test/java/io/legado/app/core/bubble | 7 | 2578 | 2279 | 0 | 0.96% | core/src/test/java/io/legado/app/core/bubble |
| T-012 | core单元测试 | cache | core/src/test/java/io/legado/app/core/cache | 2 | 537 | 482 | 0 | 0.20% | core/src/test/java/io/legado/app/core/cache |
| T-013 | core单元测试 | campaign | core/src/test/java/io/legado/app/core/campaign | 28 | 7006 | 6435 | 0 | 2.61% | core/src/test/java/io/legado/app/core/campaign |
| T-014 | core单元测试 | caption | core/src/test/java/io/legado/app/core/caption | 1 | 324 | 299 | 0 | 0.12% | FigureCaptionResolverTest.kt |
| T-015 | core单元测试 | card | core/src/test/java/io/legado/app/core/card | 1 | 253 | 231 | 0 | 0.09% | CardSizeNegotiatorTest.kt |
| T-016 | core单元测试 | charset | core/src/test/java/io/legado/app/core/charset | 1 | 241 | 218 | 0 | 0.09% | CharsetDetectorTest.kt |
| T-017 | core单元测试 | chronicle | core/src/test/java/io/legado/app/core/chronicle | 20 | 4063 | 3619 | 0 | 1.52% | core/src/test/java/io/legado/app/core/chronicle |
| T-018 | core单元测试 | component | core/src/test/java/io/legado/app/core/component | 3 | 621 | 565 | 0 | 0.23% | core/src/test/java/io/legado/app/core/component |
| T-019 | core单元测试 | compute | core/src/test/java/io/legado/app/core/compute | 66 | 15738 | 14221 | 1 | 5.87% | core/src/test/java/io/legado/app/core/compute |
| T-020 | core单元测试 | cover | core/src/test/java/io/legado/app/core/cover | 1 | 279 | 248 | 0 | 0.10% | CoverPlaceholderPlannerTest.kt |
| T-021 | core单元测试 | data | core/src/test/java/io/legado/app/core/data | 19 | 2257 | 1995 | 0 | 0.84% | core/src/test/java/io/legado/app/core/data |
| T-022 | core单元测试 | dedupe | core/src/test/java/io/legado/app/core/dedupe | 2 | 560 | 494 | 0 | 0.21% | core/src/test/java/io/legado/app/core/dedupe |
| T-023 | core单元测试 | dict | core/src/test/java/io/legado/app/core/dict | 4 | 1042 | 918 | 0 | 0.39% | core/src/test/java/io/legado/app/core/dict |
| T-024 | core单元测试 | export | core/src/test/java/io/legado/app/core/export | 1 | 250 | 228 | 0 | 0.09% | ExportPlannerTest.kt |
| T-025 | core单元测试 | font | core/src/test/java/io/legado/app/core/font | 3 | 855 | 763 | 0 | 0.32% | core/src/test/java/io/legado/app/core/font |
| T-026 | core单元测试 | gesture | core/src/test/java/io/legado/app/core/gesture | 1 | 261 | 240 | 0 | 0.10% | PageTurnGestureClassifierTest.kt |
| T-027 | core单元测试 | globe | core/src/test/java/io/legado/app/core/globe | 33 | 6900 | 5923 | 0 | 2.57% | core/src/test/java/io/legado/app/core/globe |
| T-028 | core单元测试 | habit | core/src/test/java/io/legado/app/core/habit | 2 | 656 | 582 | 0 | 0.24% | core/src/test/java/io/legado/app/core/habit |
| T-029 | core单元测试 | health | core/src/test/java/io/legado/app/core/health | 1 | 284 | 257 | 0 | 0.11% | LibraryHealthScanTest.kt |
| T-030 | core单元测试 | host | core/src/test/java/io/legado/app/core/host | 8 | 1628 | 1381 | 0 | 0.61% | core/src/test/java/io/legado/app/core/host |
| T-031 | core单元测试 | i18n | core/src/test/java/io/legado/app/core/i18n | 1 | 292 | 270 | 0 | 0.11% | LocaleMessageResolverTest.kt |
| T-032 | core单元测试 | importer | core/src/test/java/io/legado/app/core/importer | 2 | 687 | 620 | 0 | 0.26% | core/src/test/java/io/legado/app/core/importer |
| T-033 | core单元测试 | index | core/src/test/java/io/legado/app/core/index | 4 | 1328 | 1189 | 0 | 0.50% | core/src/test/java/io/legado/app/core/index |
| T-034 | core单元测试 | ink | core/src/test/java/io/legado/app/core/ink | 1 | 309 | 284 | 0 | 0.12% | StrokeSmootherTest.kt |
| T-035 | core单元测试 | lang | core/src/test/java/io/legado/app/core/lang | 3 | 800 | 680 | 0 | 0.30% | core/src/test/java/io/legado/app/core/lang |
| T-036 | core单元测试 | layers | core/src/test/java/io/legado/app/core/layers | 5 | 1454 | 1299 | 0 | 0.54% | core/src/test/java/io/legado/app/core/layers |
| T-037 | core单元测试 | lexicon | core/src/test/java/io/legado/app/core/lexicon | 3 | 528 | 474 | 0 | 0.20% | core/src/test/java/io/legado/app/core/lexicon |
| T-038 | core单元测试 | link | core/src/test/java/io/legado/app/core/link | 1 | 248 | 223 | 0 | 0.09% | InlineRefResolverTest.kt |
| T-039 | core单元测试 | lock | core/src/test/java/io/legado/app/core/lock | 2 | 528 | 470 | 0 | 0.20% | core/src/test/java/io/legado/app/core/lock |
| T-040 | core单元测试 | meta | core/src/test/java/io/legado/app/core/meta | 1 | 306 | 276 | 0 | 0.11% | BookMetadataMergerTest.kt |
| T-041 | core单元测试 | motion | core/src/test/java/io/legado/app/core/motion | 1 | 204 | 183 | 0 | 0.08% | MotionTierPolicyTest.kt |
| T-042 | core单元测试 | note | core/src/test/java/io/legado/app/core/note | 1 | 248 | 223 | 0 | 0.09% | HighlightIntervalResolverTest.kt |
| T-043 | core单元测试 | notify | core/src/test/java/io/legado/app/core/notify | 1 | 357 | 328 | 0 | 0.13% | UpdateNotifyThrottleTest.kt |
| T-044 | core单元测试 | observer | core/src/test/java/io/legado/app/core/observer | 1 | 310 | 270 | 0 | 0.12% | ObserverProjectionTest.kt |
| T-045 | core单元测试 | pack | core/src/test/java/io/legado/app/core/pack | 9 | 1181 | 1013 | 0 | 0.44% | core/src/test/java/io/legado/app/core/pack |
| T-046 | core单元测试 | perf | core/src/test/java/io/legado/app/core/perf | 2 | 577 | 520 | 0 | 0.22% | core/src/test/java/io/legado/app/core/perf |
| T-047 | core单元测试 | person | core/src/test/java/io/legado/app/core/person | 3 | 449 | 392 | 0 | 0.17% | core/src/test/java/io/legado/app/core/person |
| T-048 | core单元测试 | port | core/src/test/java/io/legado/app/core/port | 9 | 1689 | 1445 | 0 | 0.63% | core/src/test/java/io/legado/app/core/port |
| T-049 | core单元测试 | preset | core/src/test/java/io/legado/app/core/preset | 1 | 398 | 375 | 0 | 0.15% | TypesetPresetResolverTest.kt |
| T-050 | core单元测试 | provider | core/src/test/java/io/legado/app/core/provider | 2 | 262 | 227 | 0 | 0.10% | core/src/test/java/io/legado/app/core/provider |
| T-051 | core单元测试 | quote | core/src/test/java/io/legado/app/core/quote | 1 | 282 | 252 | 0 | 0.11% | QuoteCardLayoutTest.kt |
| T-052 | core单元测试 | rate | core/src/test/java/io/legado/app/core/rate | 1 | 293 | 266 | 0 | 0.11% | SpeechRatePolicyTest.kt |
| T-053 | core单元测试 | reading | core/src/test/java/io/legado/app/core/reading | 3 | 337 | 294 | 0 | 0.13% | core/src/test/java/io/legado/app/core/reading |
| T-054 | core单元测试 | recommend | core/src/test/java/io/legado/app/core/recommend | 1 | 345 | 317 | 0 | 0.13% | NextReadSuggesterTest.kt |
| T-055 | core单元测试 | relation | core/src/test/java/io/legado/app/core/relation | 1 | 283 | 230 | 0 | 0.11% | ForceLayoutStepperTest.kt |
| T-056 | core单元测试 | relativity | core/src/test/java/io/legado/app/core/relativity | 1 | 287 | 248 | 0 | 0.11% | RelativityKernelTest.kt |
| T-057 | core单元测试 | render | core/src/test/java/io/legado/app/core/render | 32 | 7788 | 6996 | 0 | 2.90% | core/src/test/java/io/legado/app/core/render |
| T-058 | core单元测试 | rule | core/src/test/java/io/legado/app/core/rule | 1 | 426 | 405 | 0 | 0.16% | CleanRuleMatcherTest.kt |
| T-059 | core单元测试 | sandbox | core/src/test/java/io/legado/app/core/sandbox | 1 | 340 | 278 | 0 | 0.13% | TerrainHeightSamplerTest.kt |
| T-060 | core单元测试 | schedule | core/src/test/java/io/legado/app/core/schedule | 7 | 1153 | 1026 | 0 | 0.43% | core/src/test/java/io/legado/app/core/schedule |
| T-061 | core单元测试 | search | core/src/test/java/io/legado/app/core/search | 6 | 1789 | 1601 | 0 | 0.67% | core/src/test/java/io/legado/app/core/search |
| T-062 | core单元测试 | select | core/src/test/java/io/legado/app/core/select | 1 | 285 | 252 | 0 | 0.11% | WordBoundaryPickerTest.kt |
| T-063 | core单元测试 | session | core/src/test/java/io/legado/app/core/session | 1 | 266 | 238 | 0 | 0.10% | ReadingSessionSnapshotTest.kt |
| T-064 | core单元测试 | settings | core/src/test/java/io/legado/app/core/settings | 3 | 1086 | 926 | 0 | 0.40% | core/src/test/java/io/legado/app/core/settings |
| T-065 | core单元测试 | share | core/src/test/java/io/legado/app/core/share | 1 | 287 | 250 | 0 | 0.11% | ShareCodecTest.kt |
| T-066 | core单元测试 | sheet | core/src/test/java/io/legado/app/core/sheet | 1 | 273 | 228 | 0 | 0.10% | SheetHeightSnapperTest.kt |
| T-067 | core单元测试 | shelf | core/src/test/java/io/legado/app/core/shelf | 4 | 829 | 742 | 0 | 0.31% | core/src/test/java/io/legado/app/core/shelf |
| T-068 | core单元测试 | sky | core/src/test/java/io/legado/app/core/sky | 14 | 3986 | 3573 | 0 | 1.49% | core/src/test/java/io/legado/app/core/sky |
| T-069 | core单元测试 | sort | core/src/test/java/io/legado/app/core/sort | 1 | 313 | 286 | 0 | 0.12% | ShelfSortPlannerTest.kt |
| T-070 | core单元测试 | stats | core/src/test/java/io/legado/app/core/stats | 6 | 1866 | 1649 | 0 | 0.70% | core/src/test/java/io/legado/app/core/stats |
| T-071 | core单元测试 | sync | core/src/test/java/io/legado/app/core/sync | 1 | 315 | 283 | 0 | 0.12% | ProgressMergePolicyTest.kt |
| T-072 | core单元测试 | tag | core/src/test/java/io/legado/app/core/tag | 1 | 201 | 180 | 0 | 0.07% | TagTaxonomyBuilderTest.kt |
| T-073 | core单元测试 | tagcloud | core/src/test/java/io/legado/app/core/tagcloud | 1 | 280 | 256 | 0 | 0.10% | TagCloudLayoutTest.kt |
| T-074 | core单元测试 | terrain | core/src/test/java/io/legado/app/core/terrain | 5 | 511 | 455 | 0 | 0.19% | core/src/test/java/io/legado/app/core/terrain |
| T-075 | core单元测试 | text | core/src/test/java/io/legado/app/core/text | 330 | 39581 | 34016 | 0 | 14.76% | core/src/test/java/io/legado/app/core/text |
| T-076 | core单元测试 | theme | core/src/test/java/io/legado/app/core/theme | 4 | 1041 | 919 | 0 | 0.39% | core/src/test/java/io/legado/app/core/theme |
| T-077 | core单元测试 | thumb | core/src/test/java/io/legado/app/core/thumb | 1 | 235 | 214 | 0 | 0.09% | CoverThumbPlannerTest.kt |
| T-078 | core单元测试 | timeline | core/src/test/java/io/legado/app/core/timeline | 6 | 858 | 776 | 0 | 0.32% | core/src/test/java/io/legado/app/core/timeline |
| T-079 | core单元测试 | topic | core/src/test/java/io/legado/app/core/topic | 6 | 624 | 546 | 0 | 0.23% | core/src/test/java/io/legado/app/core/topic |
| T-080 | core单元测试 | topics | core/src/test/java/io/legado/app/core/topics | 1 | 264 | 247 | 0 | 0.10% | TopicCatalogKernelTest.kt |
| T-081 | core单元测试 | voice | core/src/test/java/io/legado/app/core/voice | 3 | 884 | 784 | 0 | 0.33% | core/src/test/java/io/legado/app/core/voice |
| T-082 | core单元测试 | wire | core/src/test/java/io/legado/app/core/wire | 2 | 644 | 574 | 0 | 0.24% | core/src/test/java/io/legado/app/core/wire |
| T-083 | core单元测试 | zip | core/src/test/java/io/legado/app/core/zip | 1 | 308 | 285 | 0 | 0.11% | ArchiveImportSelectorTest.kt |
| T-084 | core单元测试 | zoom | core/src/test/java/io/legado/app/core/zoom | 1 | 268 | 245 | 0 | 0.10% | PinchZoomResolverTest.kt |
| T-085 | app单元测试 | api | app/src/test/java/io/legado/app/api | 5 | 901 | 832 | 0 | 0.34% | app/src/test/java/io/legado/app/api |
| T-086 | app单元测试 | audio | app/src/test/java/io/legado/app/audio | 1 | 161 | 134 | 0 | 0.06% | InkSoundPoolTest.kt |
| T-087 | app单元测试 | base | app/src/test/java/io/legado/app/base | 5 | 215 | 184 | 0 | 0.08% | app/src/test/java/io/legado/app/base |
| T-088 | app单元测试 | ci | app/src/test/java/io/legado/app/ci | 7 | 445 | 379 | 0 | 0.17% | app/src/test/java/io/legado/app/ci |
| T-089 | app单元测试 | config | app/src/test/java/io/legado/app/config | 7 | 712 | 649 | 0 | 0.27% | app/src/test/java/io/legado/app/config |
| T-090 | app单元测试 | constant | app/src/test/java/io/legado/app/constant | 2 | 64 | 55 | 0 | 0.02% | app/src/test/java/io/legado/app/constant |
| T-091 | app单元测试 | data | app/src/test/java/io/legado/app/data | 26 | 1874 | 1597 | 0 | 0.70% | app/src/test/java/io/legado/app/data |
| T-092 | app单元测试 | help | app/src/test/java/io/legado/app/help | 137 | 21472 | 18507 | 0 | 8.01% | app/src/test/java/io/legado/app/help |
| T-093 | app单元测试 | lib | app/src/test/java/io/legado/app/lib | 5 | 233 | 205 | 0 | 0.09% | app/src/test/java/io/legado/app/lib |
| T-094 | app单元测试 | model | app/src/test/java/io/legado/app/model | 46 | 7527 | 6676 | 0 | 2.81% | app/src/test/java/io/legado/app/model |
| T-095 | app单元测试 | security | app/src/test/java/io/legado/app/security | 1 | 84 | 77 | 0 | 0.03% | ManifestExportedContractTest.kt |
| T-096 | app单元测试 | service | app/src/test/java/io/legado/app/service | 27 | 2453 | 2131 | 0 | 0.91% | app/src/test/java/io/legado/app/service |
| T-097 | app单元测试 | testing | app/src/test/java/io/legado/app/testing | 1 | 22 | 20 | 0 | 0.01% | AndroidDebugLogRule.kt |
| T-098 | app单元测试 | ui | app/src/test/java/io/legado/app/ui | 424 | 50986 | 44615 | 1 | 19.01% | app/src/test/java/io/legado/app/ui |
| T-099 | app单元测试 | utils | app/src/test/java/io/legado/app/utils | 12 | 1003 | 860 | 0 | 0.37% | app/src/test/java/io/legado/app/utils |
| T-100 | app单元测试 | web | app/src/test/java/io/legado/app/web | 6 | 823 | 734 | 0 | 0.31% | app/src/test/java/io/legado/app/web |
| T-101 | app单元测试 | app测试其他 | app/src/test/java/io/legado/app | 12 | 2012 | 1793 | 0 | 0.75% | app/src/test/java/io/legado/app |
| T-102 | app仪器测试(androidTest) | data | app/src/androidTest/java/io/legado/app/data | 5 | 1471 | 1415 | 0 | 0.55% | app/src/androidTest/java/io/legado/app/data |
| T-103 | app仪器测试(androidTest) | help | app/src/androidTest/java/io/legado/app/help | 8 | 1886 | 1800 | 0 | 0.70% | app/src/androidTest/java/io/legado/app/help |
| T-104 | app仪器测试(androidTest) | model | app/src/androidTest/java/io/legado/app/model | 4 | 629 | 598 | 0 | 0.23% | app/src/androidTest/java/io/legado/app/model |
| T-105 | app仪器测试(androidTest) | service | app/src/androidTest/java/io/legado/app/service | 1 | 163 | 147 | 0 | 0.06% | HttpTtsCacheInstrumentedTest.kt |
| T-106 | app仪器测试(androidTest) | ui | app/src/androidTest/java/io/legado/app/ui | 37 | 17566 | 16876 | 0 | 6.55% | app/src/androidTest/java/io/legado/app/ui |
| T-107 | app仪器测试(androidTest) | androidTest其他 | app/src/androidTest/java/io/legado/app | 5 | 802 | 739 | 0 | 0.30% | app/src/androidTest/java/io/legado/app |
| T-108 | 构建脚本 | 根目录 Gradle | 仓库根目录 *.gradle / *.gradle.kts / settings.gradle* | 2 | 116 | 108 | 0 | — | build.gradle; settings.gradle |
| T-109 | 构建脚本 | core 模块 Gradle | core/build.gradle* | 1 | 35 | 32 | 0 | — | core/build.gradle |
| T-110 | 构建脚本 | app 模块 Gradle | app/build.gradle* | 1 | 440 | 392 | 0 | — | app/build.gradle |
| T-111 | CI 工作流 | GitHub workflows | .github/workflows/*.yml | 5 | 2339 | 2133 | 0 | — | data-refresh.yml; package.yml; screenshot.yml; verify-shadow-single.yml; verify.yml |
| T-112 | 数据脚本 | data_scripts Python | data_scripts/*.py | 308 | 116906 | 102683 | 21 | — | data_scripts/*.py 共 308 个 |
| T-113 | Shell 脚本 | 根目录 + data_scripts *.sh | *.sh（根目录）; data_scripts/*.sh | 19 | 2888 | 2649 | 4 | — | data_scripts/*.sh 共 19 个；根目录 0 个 |
| T-114 | 源码/测试比例 | core 主代码 | core/src/main | 1797 | 249109 | 222782 | 0 | — | core/src/main/**/*.kt,*.java |
| T-115 | 源码/测试比例 | core 测试代码 | core/src/test | 866 | 154645 | 136746 | 1 | 62.08% | core/src/test/**/*.kt |
| T-116 | 源码/测试比例 | app 主代码 | app/src/main | 1548 | 281207 | 254779 | 32 | — | app/src/main/**/*.kt,*.java |
| T-117 | 源码/测试比例 | app 测试代码 | app/src/test + app/src/androidTest | 784 | 113504 | 101023 | 1 | 40.36% | app/src/test, app/src/androidTest/**/*.kt |
| T-TOTAL | 合计 | 测试代码+构建脚本（不含源码/测试比例派生行） | — | 1986 | 390873 | 345766 | 27 | — | 全部分区实测汇总 |

## 备注

- 快照根目录无 `*.sh`；19 个 Shell 脚本全部位于 `data_scripts/`。
- 快照无 `*.gradle.kts`；Gradle 文件为根目录 `build.gradle`、`settings.gradle`，以及 `core/build.gradle`、`app/build.gradle`。
- `data_scripts/*.py` 共 308 个；`.github/workflows/*.yml` 共 5 个。
- 测试资产清单（未计入代码量）：`app/src/androidTest/assets/` 下 .gitattributes、database-112-metadata.sql、issue1074-containers-fragments.epub、issue1074-fixtures.md、issue1074-nav3-containers.epub、issue1074-reporter.epub、issue1180-content-rules.json、issue1213-cover.json、issue1213-scroll.json、issue1255-transparent-cat.svg、pdf-outline-compressed.pdf、pdf-outline-direct-named.pdf。
