# 写码-association-关系图节点分组折叠展开状态机（WB149）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/GroupFoldState.kt`（251 物理行 / 有效 75）
  - 作用：成员 / 分组 / 簇模型、集中阈值、七类拒绝原因码、三态 sealed（已展开 / 已折叠 / 拒绝）与三类事件；纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型。
  - 符号行号：`FoldMember` :30、`FoldGroup` :43、`FoldGroupSummary` :56、`FoldCluster` :71、`GroupFoldLimits` :83、`GroupFoldRejectReason` :111、`GroupFoldState` :143、`Expanded` :154、`Folded` :172、`Rejected` :189、`snapshotMembers` :199、`foldedGroupKeys` :209、`GroupFoldEvent` :220、`Load` :228、`Fold` :238、`Expand` :248。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/GroupFoldMachine.kt`（334 物理行 / 有效 232）
  - 作用：纯函数归约器 `reduce` + `initial` / `load` / `fold` / `expand`；载入全量回填、折叠收簇按键稳定序、展开回填报数；空组折叠 / 全折叠致可见 0 / 空白键 / 重复键 / 超长键 / 分组超上限 / 目标未在册落拒绝态带前快照；幂等、结果确定、不依赖 hash 序。
  - 符号行号：`GroupFoldMachine` :15、`initial` :22、`reduce` :37、`load` :56、`fold` :127、`expand` :223。
- 单测：`app/src/test/java/io/legado/app/ui/association/GroupFoldMachineTest.kt`（348 物理行 / 有效 262，23 个 `@Test`）
  - 覆盖：单组折叠、双组折叠留一组、折叠成员总数对账、展开回填报数、单成员组、空组折叠拒绝、全折叠致可见 0 拒绝、分组键空白拒绝、分组键重复拒绝、分组数超上限拒绝、键超长拒绝、未在册键拒绝、批内重复键拒绝、折叠再展开还原、同输入幂等、重复折叠不增量、重复展开幂等、空折叠清单无操作、乱序输入归一、簇序稳定、两路独立归约确定序、大样本抽样计数对账、拒绝态留快照重试。

### 阈值锚点（W21）

- `MAX_GROUP_COUNT = 12`（分组数上限）：兜底——`docs/路线-D15-现代小说人物关系.md:143` 只定节点暖金圆环 / 铜色同现边 / 朱砂敌对边单点视觉口径，`:145` 只定三条交互；`docs/落文-规格切片/` 全目录检索「折叠 / 分组数 / 分组键 / 簇」无关系图分组条目；节点条数口径见 `docs/路线-D15-现代小说人物关系.md:153`（契约索引 :209 写 ≤30 节点，D14 现状 60，30/60 差异待总控裁定）。分组比节点粗一档（家族 / 门派 / 其他等簇），取 12 作分组簇软顶，覆盖一章主要人物阵营归集又不使折叠态失去收敛意义；B 段若规格补分组条数口径，只改本常量。
- `MAX_GROUP_KEY_LENGTH = 24`（分组键长度上限）：兜底——规格未给分组键字符长度条目；`docs/落文-规格切片/切片-03-设计token与四层框架.md:146` 只定分组标题 14sp 石青色，未限字数。取 24 个 Unicode 字符容纳家族 / 门派 / 势力名短标签，超长不截断、不归默认组，回分组源修口径。
- 本件为纯状态机内核，不涉动效时长与曲线，未引 motion 单与规格曲线表（P3 不适用）。

### 预算（W20b）

- R 值：脚本估 `GroupFoldState.kt` R=6（standard 建议档）、`GroupFoldMachine.kt` R=5（standard 建议档）、测试 R=1；主件有效 75+232=307，单测有效 262，三件均 IN-BAND，无超档，无需拆件说明。
- `check-line-budget.py` 末行：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/GroupFoldState.kt app/src/main/java/io/legado/app/ui/association/GroupFoldMachine.kt app/src/test/java/io/legado/app/ui/association/GroupFoldMachineTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：842 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三个新文件>`
  - 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 无输出行）；主件零 import，测试仅引 `org.junit.*`；同包类型直接引用，未跨包 import。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/GroupFoldMachineTest.kt` → `23`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；23 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。夹具分组与成员条数由同口径推演锁定（W23 参考预演），不构成编译或单测通过证据。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 同包既有件 `NodeColorAssigner.kt` / `NodeColorState.kt`（节点分组着色）
     - 本件口径：按分组键收簇 / 回填的折叠态机；既有件按分组键分配色档。两者都读分组键但不共享可变状态。
     - 逐项差异：既有件空白分组归默认档、超档循环复用并报复用次数；本件空白键直接拒绝、无默认档概念；既有件出色档键快照，本件出簇 / 可见成员快照。建议裁决人：B 段接线层，两件可同读一份分组归属，无需合并。
  2. 同包既有件 `NodeLabelPlacer.kt` / `NodeLabelLayoutState.kt`（标签避让排布）
     - 逐项差异：既有件做候选位试位、矩形相交判定与遮挡降级；本件不碰坐标与框位，正交分域，登记备查。
  3. 同包既有件 `GraphZoomResolver.kt` / `GraphZoomState.kt`（视口缩放定档）
     - 逐项差异：既有件按视口比例落离散档位与滞后带宽；本件为簇折叠 / 回填状态，不涉比例与档位，正交分域，登记备查。
  4. 同包既有件 `RelationTimelineMachine.kt` / `RelationTimelineState.kt`（边变更时间线分域）
     - 逐项差异：既有件按时刻单调追加、淘汰最旧、回滚撤销；本件按分组键收簇回填，无时刻维度，正交分域，登记备查。
  5. 跨包既有件 `app/src/main/java/io/legado/app/ui/rss/RssGroupFoldState.kt` / `RssGroupFolder.kt`（RSS 订阅分组折叠）
     - 本件口径：关系图节点簇折叠，簇内携成员身份清单，折叠 / 回填显式报成员数，至少留一组展开。
     - 逐项差异：RSS 件折叠记忆为组键集合、不携成员清单；允许空分组集合落全折叠态；重复折叠请求拒收（`REPEATED_COLLAPSE`）；无分组数上限、无键长上限、无「全折叠可见 0」闸门。本件与它不等价，另立本件；建议裁决人：调度层确认两套折叠口径是否需抽共享折叠记忆基类，当前不合并。
- 越界记录：未改同包既有文件（WB16/45/82/94/109/133 及 `AnnotationThread*` 等既有件只读）；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，待 B 段接线层把关系图分组数据接入 `Load`、把簇点击事件接入 `Fold` / `Expand`。
