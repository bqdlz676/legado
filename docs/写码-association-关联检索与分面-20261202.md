# 写码-association-关联检索与分面状态机（WB22）

## 交付

- 主件 1：`app/src/main/java/io/legado/app/ui/association/FacetSearchState.kt`（317 物理行 / 有效 94）
  - 作用：分面模型（维度 / 取值 / 条目快照）、六态 sealed（空闲 / 检索中 / 有结果携带条数与生效分面 / 无结果 / 分面非法带原因码 / 失败）、八类事件、接受-拒绝归约出口与集中阈值；纯 Kotlin，不接 Compose、不碰平台类型。
  - 符号行号：`FacetDimension` :23、`Facet` :47、`FacetInvalidReason` :58、`FacetRejectReason` :67、`FacetEntry` :86；`FacetSearchState` :96（`Idle` :114 / `Searching` :127 / `Results` :142 / `NoResult` :157 / `FacetInvalid` :172 / `Failed` :188）；查询辅助 `facetCount` :196、`hasActiveFacets` :199、`facetOf` :202、`containsFacet` :206、`facetsOf` :213、`groupedFacets` :220；`MAX_ACTIVE_FACETS` :234、`Initial` :237；`FacetSearchEvent` :244（`SubmitQuery` :251 / `AddFacet` :258 / `RemoveFacet` :266 / `ClearFacets` :269 / `ReportResults` :278 / `ReportNoResult` :289 / `ReportFailed` :296 / `Reset` :299）；`FacetSearchResult` :309（`Accepted` :312 / `Rejected` :315）。
- 主件 2：`app/src/main/java/io/legado/app/ui/association/FacetSearchReducer.kt`（212 物理行 / 有效 151）
  - 作用：纯函数归约器 `reduce` + 顺序归约 `reduceAll`；分面叠加与单项移除、同维多选取并集、跨维度取交集（分组视图）、清空回空闲、无结果与分面非法区分、关键字空白视为无条件、序号不符丢弃旧结果、超分面数拒绝；不联网、不读时钟、不持有可变状态。
  - 符号行号：`FacetSearchReducer` :17、`reduce` :26、`reduceAll` :42。
- 单测：`app/src/test/java/io/legado/app/ui/association/FacetSearchReducerTest.kt`（455 物理行 / 有效 401，25 个 `@Test`）
  - 覆盖：初始态、单分面、同维多选并集、跨维分组、移除一项、移除缺失幂等、清空回空闲且关键字保留、移除最后一项回空闲、发起检索抬序号、匹配结果落有结果、序号不符丢弃旧结果、0 条空结果集、负数条数落无结果、无结果区别于非法态、陈旧无结果丢弃、空白分面落非法态留痕、超上限拒绝、重复叠加幂等、空白关键字无条件、失败空白原因拒绝、非空失败落失败态、无结果后改分面派生待检索、有结果态清空回空闲、复位清空、空事件序列回初始。

### 阈值锚点（W21）

- `MAX_ACTIVE_FACETS = 8`：兜底取值——规格切片与功能规格目录 grep「分面 / 筛选条数 / Facet 上限」均无命中，规格未给上限口径；对齐既有书架筛选兜底口径 `app/src/main/java/io/legado/app/ui/main/ShelfFilterState.kt:254`（`MAX_ACTIVE_CONDITIONS = 4` = 在册维度数）。本件同维多选取并集，单维允许多选，按在册四维每维至多 2 条放宽到 2 × 4 = 8，超出归约器显式拒绝。
- 本件为纯状态机，无 sp / dp / ms / 比例 / 字数阈值；不涉动效时长与曲线，P3 不适用。

### 预算（W20b）

- R=6 标准件：公开入口 6（`reduce` / `reduceAll` / `facetsOf` / `groupedFacets` / `facetOf` / `containsFacet`）；sealed 分支 16（状态 6 + 事件 8 + 出口 2）；关键私有不变量 3（检索序号守卫 / 分面空白校验 / 分面数上限闸口）。
- 主件有效行 245（State 94 + Reducer 151），单测有效行 401。主件有效行低于标准件下限 300：模型件以 sealed 声明与 KDoc 为主、机械分支少；未为凑行新增未被调用的 API（W20b 不为数字改结构，溢出免申辩口径反向同样适用）。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/association/FacetSearchState.kt app/src/main/java/io/legado/app/ui/association/FacetSearchReducer.kt app/src/test/java/io/legado/app/ui/association/FacetSearchReducerTest.kt`
  - 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`
  - 末行原文：`✓ core 纯净：662 个 .kt 无平台/androidx 与 ui 反向依赖`
- 禁例 import 检索（`android.*` / `androidx.*` / `io.legado.app.ui.*`）三个新文件 0 命中（grep 退出码 1，无输出行）。
- `grep -c '@Test' app/src/test/java/io/legado/app/ui/association/FacetSearchReducerTest.kt` → `25`。

## 未验证项与交接

- 未验证项：未跑本地编译与单测（禁令），真值待云端 CI；25 个测试仅经语法级 lint，断言强度与运行结果由 B 段验收代理复验。
- W19 三查记录：落码前 `grep -rn "FacetSearch" app/src/main/java` 0 命中；近义名（分面 / Facet / 关联检索 / 筛选）main 源码 0 命中；`ls app/src/main/java/io/legado/app/ui/association` 实测既有 42 个 .kt（落码后 44，含本单两件主件）。
- W22 冲突矩阵（同义实现并存，未静默合并）：
  1. 既有件 `app/src/main/java/io/legado/app/ui/main/ShelfFilterReducer.kt` + `ShelfFilterState.kt`（WB14；报告 `docs/写码-main-书架筛选与排序-20261202.md`）
     - 本件口径：关联条目检索的分面状态机，维度为类别 / 朝代 / 来源 / 亲疏。
     - 逐项差异：既有件是书架筛选 + 排序状态机，条件类型含分组 / 阅读状态 / 关键字 / 时间区间；无检索序号与在途竞态丢弃概念；无检索中 / 有结果条数态；分面并集 / 交集分组未在状态层登记；含排序键与方向切换，本件不涉排序。重叠面：条件叠加 / 单项移除 / 清空 / 无结果 / 失败 / 非法 / 上限拒绝的骨架同构。
     - 建议裁决人：B 段验收 / 调度层；若后续合并需先统一事件与状态口径，本件未复制其实现。
  2. 既有件 `app/src/main/java/io/legado/app/ui/association/SourceImportFilter.kt`（同包）：书源导入关键字子串匹配纯函数，无状态机、无分面维度、无事件归约；与本件不等价、无语义重叠。
  3. WB11 两件 `RelationLayoutState.kt` / `RelationLayoutStepper.kt`（同包，只读禁改）：人物关系图力导布局力学状态机，与检索分面无语义重叠；本单未改这两件。
- 越界记录：未改同包既有文件；未碰 `data_scripts/gen-acceptance-cards.py` 与 A 线遗留改动；未做 git 写操作；新符号暂无外部接线引用，检索结果装配与条目过滤归 B 段接线层回填。
