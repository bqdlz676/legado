# B 段开工手册（生成器整文件重写，手改无效）

> 本文件由 `data_scripts/gen-acceptance-cards.py` 与全部验收卡同一趟重写产出；
> 生成时间戳：2026-12-04（HEAD a202579）。手改会被下次重写覆盖，B 段口径以卡面与债台账为准。

## 1. 过闸三条怎么判（照 `docs/机制-C段全量验收闸.md`）

| 闸 | 去哪看 | 看什么数 | 什么算过 |
| --- | --- | --- | --- |
| 编译干净（C1） | 云端 CI 的 verify workflow 运行记录；本地禁跑 gradlew/gradle/javac/kotlinc | debug / release 两类（含 test 源集）编译错误条数 | 错误 0，且连续两次运行都绿 |
| 能跑（C2） | 云端 CI 单测批次记录 | 全仓单测失败条数（core + app 两侧） | 失败 0；禁 `@Ignore`、删用例、放宽断言、恒真断言凑绿 |
| 债在册（C3） | 本目录验收卡 + `docs/台账-写码期质量债.md` | `--check` 末行、台账 schema 末行、每条债能否在卡面/附录查到 | `ACCEPTANCE-CARDS: PASS（缺卡 0 / 纯净违例 0）`、`LEDGER: PASS`，债号可回查 |

## 2. 债总表（按「一改能消多少条」降序，前 10）

| 排名 | 债号 | 可消条数 | 主源 file:line | 建议动作 | 口径标记 |
| --- | --- | ---: | --- | --- | --- |
| 1 | S-06 | 97 条 / 74 簇 | 代表：app/src/main/java/io/legado/app/help/artifact/ArtifactAliasMerge.kt:6；共 74 件，完整清单见下「文件域」 | 先补断言消息重载以回传两端取值；底层口径待 S-01…S-05 定案后归并裁决；本债不单独立改向结论。 | 需产品一句话（口径债） |
| 2 | S-02 | 74 条 / 58 簇 | 代表：app/src/main/java/io/legado/app/help/artifact/ArtifactAliasMerge.kt:6；共 58 件，完整清单见下「文件域」 | 规格补阈值开闭、计数口径与序号 / 位移量公式；定案后改主源常量表 / 计算式，或回改夹具取值与断言；两读未裁前禁单边改向。 | 需产品一句话（口径债） |
| 3 | S-01 | 50 条 / 42 簇 | 代表：app/src/main/java/io/legado/app/help/artifact/ExcerptDigest.kt:7；共 42 件，完整清单见下「文件域」 | 规格补破平次序与折叠纳入边界条目；定案后集中改主源排序 / 归并规则，或回改夹具期望序列；两读未裁前禁单边改向。 | 需产品一句话（口径债） |
| 4 | D-05 | 30 条 | `app/src/main/java/io/legado/app/help/artifact/ArtifactEntryAssembler.kt:216；app/src/main/java/io/legado/app/help/artifact/ArtifactTaxonomyTree.kt:387；app/src/main/java/io/legado/app/ui/association/GroupFoldMachine.kt:117；app/src/main/java/io/legado/app/ui/download/DownloadQueuePlanner.kt:23,:289；app/src/main/java/io/legado/app/ui/card/CardFitVerdict.kt:121,:277；app/src/main/java/io/legado/app/ui/image/ImageZoomAnchorResolver.kt:14；app/src/main/java/io/legado/app/ui/txt/TxtEncodingDetector.kt:11；app/src/main/java/io/legado/app/ui/video/PlaybackResumeMachine.kt:22` | 规格逐件对照写码件钉死 sealed 终态映射；定案后按件改主源终态分支或测试断言族；两读未裁前禁单边改向 | 实现债 |
| 5 | D-37 | 30 条 | `core/src/main/java/io/legado/app/core/compute/MarginNoteLayout.kt:1` | B 段逐件复核：先分入对应既有规格族（排序/阈值/出口态/几何），单件守卫与回绕单列。 | 实现债 |
| 6 | D-25 | 28 条 | `core/src/main/java/io/legado/app/core/sky/catalog/AsterismCatalogSky.kt:100` | 复核目录解析容错与跳过计数，补成员索引回退路径，真实资产行数对账。 | 实现债 |
| 7 | S-03 | 27 条 / 22 簇 | 代表：app/src/main/java/io/legado/app/ui/main/BottomNavMachine.kt:9；共 21 件，完整清单见下「文件域」 | 规格钉并列态闸优先次序、原因码映射与比较归一表；定案后改主源闸序 / 映射表，或回改测试原因码与期望串断言。 | 需产品一句话（口径债） |
| 8 | D-21 | 24 条 | `core/src/main/java/io/legado/app/core/text/layout/bookear/LeafMark.kt:59` | B 段逐包对齐存量同族规格，复核新包验收夹具与主源行为，两读未裁前禁单边改向。 | 实现债 |
| 9 | D-22 | 23 条 | `core/src/main/java/io/legado/app/core/text/layout/blend/BlendStats.kt:28` | 规格补计数口径（累加 or 去重、末次回写规则），定案后改主源统计式或回改夹具断言。 | 实现债 |
| 10 | D-27 | 14 条 | `core/src/main/java/io/legado/app/core/dedupe/DuplicateBookMergeArbiter.kt:184` | 规格补并列决胜链与大小写/路径折叠规则，定案后改仲裁器或夹具期望序列。 | 实现债 |

## 3. 红债覆盖缺口

- 集成头红 **446 = 债号全覆盖，缺口 0**：`RED-DEBT-COVERAGE: PASS（红 446 / 已挂债 446 / 缺口 0）`（446 行逐条对号：共用 / 同源扩面 / 新债簇 / 重复包代价四桶）。
- 覆盖校验器 `check-red-debt-coverage.py` 未入本分支；上述 446 对号结论来自集成头批次留档，本分支重跑须待校验器并入。

## 4. 四闸读数

| 闸 | 命令 | 末行 | 退出码 |
| --- | --- | --- | --- |
| CARDS | `python3 data_scripts/gen-acceptance-cards.py --check` | `ACCEPTANCE-CARDS: PASS（396 卡 / 缺卡 0 / 纯净违例 0 / 工具单 5）` | 0（本趟生成结果） |
| LEDGER | `python3 data_scripts/check-ledger-schema.py` | LEDGER: PASS（合规 387 / 历史 56） | 0 |
| PHASE | `python3 data_scripts/check-phase.py` | PHASE: C（C 段（全量验收闸））｜必读 5 件齐=Y｜本段禁用件=docs/机制-子代理必读-写码期.md | 0 |
| QUEUE-LEDGER | `python3 data_scripts/check-queue-ledger.py` | QUEUE-LEDGER: PASS（同构表 794 行结构/状态/四要素/双源一致；SKIP 异构 22） | 0 |

## 5. 出包信息

- 本分支工作树无 APK 产物：**尚未出包**（A/C 段口径，编译与出包归云端 CI；本地不产包）。
- 最近一次出包留档见 `docs/交付-APK-98ee6d0-静态自检.md`（commit `98ee6d0`，2026-11-23；签名与既定 keystore 逐位一致、可覆盖安装）；versionCode / 本次签名校验 / `APK-CHECK` 结果以云端 CI 出包记录为准，本分支未落盘。

## 6. 重复包对比选判入口

- 清单：`docs/验收卡/dup-packages.tsv`（41 个候选新包，机读 TSV，8 列）。
- 判据口径（逐包核）：是否同责于存量包 → 对应存量路径 → 跨包类名重名 → API 差异 → 外部主源调用方 → 用例覆盖数 → 可编译否。
- 裁决方向：同责并入存量、弱参照保留观察、纯新增单独立包；存疑包先挂起，不凭包名相近判合并。

## 7. 开工顺序（先做哪三件）

1. **S-06**（97 条 / 74 簇）：这批用例走 assertTrue/assertFalse 无消息重载，失败只回传异常头，expected/actual 两端取值没有回传；先补断言消息、还是按规格切片在主源复算？底层归属口径随 S-01…S-05。 建议动作：先补断言消息重载以回传两端取值；底层口径待 S-01…S-05 定案后归并裁决；本债不单独立改向结论。
2. **S-02**（74 条 / 58 簇）：阈值边界取开还是闭（≤/≥ 计入，还是 </> 才计入）？相同项去重计 1 还是逐条累加？重排后序号是否必须连续、位移量是否等于「新序号 − 原序号」并带正负号？规格 / KDoc 未在成员级钉死。 建议动作：规格补阈值开闭、计数口径与序号 / 位移量公式；定案后改主源常量表 / 计算式，或回改夹具取值与断言；两读未裁前禁单边改向。
3. **S-01**（50 条 / 42 簇）：并列或同值条目先后到底取先到还是后到？同键兜底按字典序还是保留原下标？区间相接（下一起点 ≤ 上一止点）是否并入同组、重叠时保留哪一方？现有规格与 KDoc 只写了「稳定排序 / 按优先级」，成员级破平规则没有钉死。 建议动作：规格补破平次序与折叠纳入边界条目；定案后集中改主源排序 / 归并规则，或回改夹具期望序列；两读未裁前禁单边改向。

