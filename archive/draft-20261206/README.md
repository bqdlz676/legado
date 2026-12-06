# 半成品草稿区 · 2026-12-06

规则：写码单被中止时留下的未完成件一律移到这里，**不删除、不进编译源集、不算交付**。补完或由验收裁决后再移回。

## 收在这里的两单（19 个 .kt）

### 导入页 `ui2/importpage`（13 件：生产 10 + 测试 3）
缺：`ImportOptionsPanel.kt`（选项面板）、`ImportMotion.kt`（动效）；报告未产出。
已有：`ImportUiState.kt`、`ImportItemUi.kt`、`ImportOptionsUi.kt`、`ImportProgressModel.kt`、`ImportSourceCards.kt`、`ImportList.kt`、`ImportProgressBar.kt`、`ImportSkeleton.kt`、`ImportEmpty.kt`、`ImportError.kt` + 三份测试。

### 搜索页 `ui2/searchpage`（6 件：生产 6，无测试无报告）
缺：`searchpage/view` 的 `HitList`、`HistoryChips`、`SuggestionList`、`SearchBar` 中余下部分、`searchpage/skeleton` 四件、三份测试、报告。
已有：`SearchUiState.kt`、`SearchHitUi.kt`、`SearchHistoryModel.kt`、`SearchSuggestionModel.kt` 等 6 件。

## 复原与补完

复原：`mv archive/draft-20261206/<原路径> <原路径>`，路径已按原样保留。
补完时按 `docs/机制-第17轮写码-20261206.md` 的批单标准一次补齐 12 件 + 3 测试 + 报告，不允许再交半成品。

## 已完成、已入库的四单（不在此处）

`core/source`（书源规则层）、`ui2/sourcepage`（书源页）、`ui2/backuppage`（备份页）、`ui2/reader`（阅读手势）四包共 48 件，提交 `7d0875cd6`。
