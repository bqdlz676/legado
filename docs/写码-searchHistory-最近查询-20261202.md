# 写码-searchHistory-最近查询去重（WB325 · W19 撞车止损）· 20261202

> ANCHOR-ACK
> 1) WB325 写码-searchHistory-搜索历史写入上限与去重判定。
> 2) 仓库 `/home/user/Doubao/chats/38458037797886210/落文`，目标目录 `app/src/main/java/io/legado/app/ui/search/`。
> 3) 首步 `cd 仓库 && python3 data_scripts/check-phase.py`，末行：`PHASE: A（A 段）｜必读 4 件齐=Y｜本段禁用件=docs/机制-子代理必读.md`。

**结论一句：撞车止损，零代码落库。** 同包既有 `SearchHistoryState.kt` / `SearchHistoryPlanner.kt`（WB279）已等价实现本单全部四条核心语义与六类边界，按 W19 判等价，不另立 `RecentQuery*` 三件，不改任何既有件。

## 交付

- 本单**未新增、未修改、未删除任何 `.kt` 文件**；无 `RecentQueryState.kt` / `RecentQueryPlanner.kt` / `RecentQueryPlannerTest.kt` 落码（等价止损，W25）。
- W19 三查记录：
  1. 符号名 grep：`RecentQuery` / `RecentQueryPlanner` / `RecentQueryState` 在 `app/src`、`core/src` 零命中；
  2. 近义名 grep：「最近查询」仅命中 `ui/dict/LookupHistoryState.kt`（词典导航历史，环形游标域）与 `ui/video/SubtitleSynchronizer.kt`（字幕偏移注释），均非搜索历史写入域；
  3. 目录列举：目标包既有四件主件 + 两件测试（`SearchDebounceJudger.kt`、`SearchDebounceState.kt`、`SearchHistoryPlanner.kt`、`SearchHistoryState.kt`、`SearchDebounceJudgerTest.kt`、`SearchHistoryPlannerTest.kt`），顶层名已逐一避让。

### ① 既有实现覆盖度逐条对照（派单要求 → 是否覆盖 → 差在哪）

| 派单要求 | 既有件落点（文件:行号） | 覆盖判定 | 差在哪 / 备注 |
| --- | --- | --- | --- |
| 重复查询提到最前 | `SearchHistoryPlanner.kt:86-92`：归一相等即移除旧位，`listOf(folded) + rest` 置顶，不重复占位 | 等价覆盖 | 测试 `duplicate moved to top without second slot`（既有测试件:123） |
| 超上限淘汰最旧 | `SearchHistoryPlanner.kt:94-98`：`next.size > limit` 时 `take(limit)` 留存活、`drop(limit)` 为 `evictedKeys`，尾位（最旧）先淘汰并逐条留痕 | 等价覆盖 | 测试 `evict oldest tail entry at capacity`、`evicted keys reported in eviction order` |
| 空白查询不写入 | `SearchHistoryPlanner.kt:58-65`：归一后为空（含全角空格）落 `BLANK_KEYWORD`，拒绝态回读拒绝前快照 | 等价覆盖 | 测试空串 / 半角纯空格 / 全角纯空格三件 |
| 上限为 0 拒绝 | `SearchHistoryPlanner.kt:48-55`：`limit <= 0` 落 `ILLEGAL_LIMIT`，先于词面校验 | 等价覆盖 | 测试 `zero limit rejected as illegal limit` |
| 边界一：上限为 0 | 同上 `:48-55` | 等价覆盖 | 非法上限先于词面形状判定 |
| 边界二：上限为负 | 同分支 `limit <= 0`，落 `ILLEGAL_LIMIT` | 等价覆盖 | 测试 `negative limit rejected as illegal limit` |
| 边界三：查询为纯空白 | `:58-65` 落 `BLANK_KEYWORD` | 等价覆盖 | 全角空格经 `foldChar` 折半角后并入同一拒绝态 |
| 边界四：重复查询已在首位 | `:87-88`：`duplicateIndex = 0` 时 `rest` 剔除首位，`next = folded + rest`，顺序确定、不产生重复槽位 | 等价覆盖（确定序） | 既有测试覆盖重复在第二位；首位情形走同一分支，输出顺序确定 |
| 边界五：已有列表含空串 | 既有件不清洗历史入参中的空串：空串留在原位，超限时随尾位淘汰，全程确定序、不返回 `null` | 确定序覆盖，留一处差异 | 既有件未为历史脏数据（空串）单设拒绝分支；按派单「sealed 拒绝或确定序」口径，确定序即满足。若 B 段要求历史空串显式拒绝，需另立补丁单改既有件，本单不修既有件 |
| 边界六：单条查询超长 | `:66-74`：原始串超 `MAX_KEYWORD_LENGTH` 落 `KEYWORD_OVERFLOW`，不静默截断 | 等价覆盖 | 测试 `overflow keyword rejected` |
| 纯函数 `(已存列表, 新查询, 上限) → 新列表 + 留痕`，不做 IO | `SearchHistoryPlanner.kt:41-100` `plan(history, keyword, limit)`；新列表在 `state.entries`，淘汰项在 `Truncated.evictedKeys`；无时钟 / 存储 / 网络 / 视图引用 | 等价覆盖 | 入参类型非空，拒绝态回读 `previous` 快照，无 `null` 兜底、无静默降级 |

既有件超出本单要求的额外口径（非缺口，仅登记）：短词拒绝（`MIN_KEYWORD_LENGTH = 2`，`:75-83`）、全半角与大小写归一并桶、前缀相同不归并、混写折叠确定性、同输入重放逐字段一致。

### ② 建议

- **止损，不另立 `RecentQuery*` 三件**：本单四条核心语义与六类边界在既有 `SearchHistoryPlanner` / `SearchHistoryState` 中已被等价实现；再落一套同义规划器会造成 W22 禁止的双口径并存，B 段接线必踩。
- 命名避让结论：本单无需启用 `RecentQuery*` 前缀；目标包既有顶层名（`SearchDebounceJudger`、`SearchDebouncePolicy`、`SearchDebounceState`、`SearchHistoryPlanner`、`SearchHistoryLimits`、`SearchHistoryRejectReason`、`SearchHistoryReasonCode`、`SearchHistoryState` 及两件测试类）零冲突。
- 跨域同义件对照（`ui/main/search/SearchHistory.kt`、`ui/main/ShelfSearchHistoryMachine.kt`、`core/search/SearchHistoryPlanner.kt`）已在 WB279 报告 `docs/写码-search-搜索历史容量-20261202.md` §自检冲突矩阵列明；是否合并两套 `List<String>` 历史口径，留 B 段接线前由调度层裁决，本单不越界改既有件。
- 唯一可后续补的小缺口：历史入参中的空串不清洗（见对照表边界五）；如产品口径要求显式拒绝脏历史条目，另立补丁单改既有件，不在本单范围。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py` 末行原文：`KOTLIN-LINT: PASS（5 个文件）`（本单零新增 `.kt`；被检 5 件为他槽在途改动，本单未触碰）。
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`。
- `python3 data_scripts/check-line-budget.py <目标包既有两件主件 + 既有测试件>` 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`（本单无新建件，预算闸无新增对象，仅对既有三件留档）。
- 顶层查重 `--files` 末行原文：`TOP-LEVEL-DUP: PASS`。
- 顶层查重 `--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`。
- 禁入项复核：本单无新增主件 / 测试件；未引入 `android.*` / `androidx.*` / 跨包 `io.legado.app.ui.*` 导入；无 `@Ignore`、无 `assertTrue(true)`（既有测试件未改动，未降断言强度）。

## 未验证项与交接

- 未本地编译、未跑单测（禁本地编译红线）；既有 21 个 `@Test` 的红绿只由云端 CI 给，待 B 段验证编译与测试真值。
- 本单无下游接线动作：既有公开接口面（`plan` + 四态 + 四原因码 + 三常量）待 B 段对账；View 展现、持久化落盘、热门词推荐不在本域。
- 边界留痕口径沿用既有件：上限 ≤0 先于词面校验；空白 / 超长 / 过短各走对应拒绝态；重复归一相等即前移置顶；超长不截断；拒绝态回读快照、不叠拒态。
- 待裁决项：若后续产品要求「最近查询」与「搜索历史」分套独立存储，再由调度层派单明确两套口径边界；当前不并行落第二套规划器。
