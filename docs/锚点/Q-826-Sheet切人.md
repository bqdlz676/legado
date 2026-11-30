# 锚点卡 · Q-826 Sheet 切人（人物半屏 Sheet 同场人物 / 同名候选就地切换，不关窗、不跳正文）

> 前置：Q-821（人物 Sheet 五段装配与渲染）已落盘。规格切片-11 §5.2 ②「本段同场人物（纯文本列表，每人一行，点一下切过去）」、⑤「同名的其他 N 人 ›」要求行点击能切到那个人；基线 `links` 直接等于展示名、`onLinkSelected` 为遗留空操作，点击是死路。本单把链接载荷编码主键、状态层加保持开窗切换入口、覆盖层本地分派打通整条链路。
> 文件域：`app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`、`ReaderSheetState.kt`、`ReaderSheetOverlay.kt` + 测试件 `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt` + 本单 docs。红线：不改配色 / 渐变 / 圆角 / 间距 / 动效曲线，不新增视觉参数；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `docs/落文-规格切片/切片-11-半屏Sheet.md:20`：「② 本段同场人物（纯文本列表，每人一行，点一下切过去）」。
- `docs/落文-规格切片/切片-11-半屏Sheet.md:26`：「⑤ 同名的其他 N 人 ›」。
- `docs/落文-规格切片/切片-11-半屏Sheet.md:32`：「5.4 关闭后阅读位置、滚动位置、下划线状态一字不差。这是验收铁律。」
- `PersonSheetSections.kt:55`：`links` 与 `lines` 逐行对齐的跳转 query；既有契约「空串表示该行不可点」。
- `ReaderSheetState.kt:104-105`：`isComposed` 委托离场闸，OPEN / EXITING 保留子树，REMOVED 摘除；切换期间必须恒为 true。
- `ReaderSheetOverlay.kt:52`：覆盖层内容源 `state.exitRequest`（离场闸保留请求槽），切换换人时该槽负载必须同步替换。

## 二、机械判据（≥6，全部可被 grep / lint 命中）

1. **前缀常量单点定义、两层共用**：`grep -n 'PERSON_LINK_PREFIX' app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt` 命中 :117（`internal const val PERSON_LINK_PREFIX = "person:"`）；`grep -n 'PERSON_LINK_PREFIX' ReaderSheetOverlay.kt` 命中 :96 / :100；`grep -n '"person:"' app/src/main/java/io/legado/app/ui/book/read/ink/` 字面量只在 :117 一处，无第二份硬编码前缀。
2. **CAST 段 links 与共现主键对齐**：`grep -n 'val links = co.map' PersonSheetSections.kt` 命中 :194（`personLinkOrEmpty(pid)`）；`grep -n 'links = links' PersonSheetSections.kt` 命中 :199（CAST）与 :308（DOUBLETS）；旧 `links = lines` 在两构造点零残留（`grep -n 'links = lines' PersonSheetSections.kt` 无命中）。
3. **DOUBLETS 段 links 与候选主键对齐**：`grep -n 'val links = others.map' PersonSheetSections.kt` 命中 :303（`personLinkOrEmpty(other.personId)`）；本人剔除逻辑 `it.personId != selfId` 沿用既有 :283 口径，零改动。
4. **空主键 → 空串不可点**：`grep -n 'takeIf { it.isNotBlank() }?.let' PersonSheetSections.kt` 命中 :121；空主键分支走 `.orEmpty()`，不产出 `person:` 空载荷。
5. **状态层切换入口保持 OPEN**：`grep -n 'fun switchPerson' ReaderSheetState.kt` 命中 :163；`grep -n '!isOpen || isExiting' ReaderSheetState.kt` 命中 :165（非 OPEN 直接 return，不抛异常）；`grep -n 'exitGate.open(next)' ReaderSheetState.kt` 命中 :167；`grep -n 'finishExitAnimation\|beginExit' ReaderSheetState.kt` 在 `switchPerson` 函数体（:163-169）内零命中——不触发两段式关闭链路。
6. **四个 body 调用点统一走 handleLink**：`grep -n 'handleLink)' ReaderSheetOverlay.kt` 命中 :73（PERSON）、:74（YEAR）、:75（CHAR）、:76（PLACE），四分支全部传同一分派口；`grep -n 'state.switchPerson(next)' ReaderSheetOverlay.kt` 命中 :118；非人物前缀在 :96 原样回落 `onLinkSelected(link)`，其余三类 Sheet 行为不变。
7. **测试件断言对齐与文案逐字未改**：`grep -n 'person:p-001111\|person:p-333333\|"", ""' app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetLinkTest.kt` 命中 CAST / DOUBLETS 主键对齐断言；`assertEquals(expectedLines, cast.lines)` 命中 lines 逐字未改断言；同目录 `PersonSheetSectionsTest.kt` 未被本单修改（`git diff --numstat` 不含该文件）。
8. **行数与机检**：`wc -l` 三生产件 416 / 218 / 266 行（均 ≤600），测试件 113 行（≤200）；`python3 data_scripts/kotlin-syntax-lint.py <四文件>` PASS；`python3 data_scripts/check-orphan-entries.py --list` 无孤儿新符号。

## 三、口径与取舍

- **链接只编码主键，不带展示名**：行内展示文案仍由装配层 `displayNameOf(pid)` 产出；覆盖层回调既有契约只透传 link，不透出行文本。取名在覆盖层按主键回查档案，查不到按「人物#」+ 尾 6 位兜底，与装配层同口径。
- **切换不重采快照**：`switchPerson` 不碰守卫基线 `snapshotBefore`；阅读页位置 / 滚动 / 选中 / 下划线在整条链路只读不改，关闭后仍按首开基线做 §5.4 一字不差比对。
- **复用离场闸在场登记入口**：`exitGate.open(next)` 在 OPEN 态幂等回落 OPEN，只替换保留负载、不触发阶段迁移；未给离场闸加第二份阶段判断。
- **excerpt / detail 不沿用**：新请求只沿用 `bookId` / `chapterId` / `source`；`excerpt` / `detail` 置默认空串，切换后 ① 本段行为段省略（见回执「新发现问题」）。

## 四、兜底边界表

| 边界情形 | 实现兜法 | 备注 |
| --- | --- | --- |
| 共现 / 候选 personId 为空串 | links 给空串，该行不可点 | 沿用既有空串契约 |
| 主键查不到档案 | `displayNameOf` 回退「人物#尾6位」；覆盖层再兜一层同口径 | 不凭姓名猜身份 |
| 离场动画中 / 已关闭态点链接 | `switchPerson` 非 OPEN 态直接 return | 不抛异常、不摘子树 |
| 非人物前缀 query | 原样外抛既有 `onLinkSelected` | 纪年 / 字词 / 地名链路零改动 |
| 档案在会话期间被改动 | 标题名按主键回查，可能与行内旧名短暂不一致 | 已登记待裁，见回执 |

## 五、取舍与不做

- 不改 `PersonSheetResolver` 接口、不改 `ReaderDetailRequest` 字段定义、不改档案 / 出场 / 共现数据层。
- 不补切人后的本段行为摘录重采；不引入新的动画、新视觉参数、新公开抽象层。
- 未本地编译、未跑单测、未真机渲染；编译与运行真值以云端 CI 为准。
