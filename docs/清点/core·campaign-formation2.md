# core / campaign/formation2 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `FlankOutcome` data class，`core/campaign/formation2/Flank.kt:10`，文件 45 行 —— 翼侧切分结果：左  中  右三翼，按列下标三段切分。 @param left 左翼列（最左三分之一） @param middle 中军列（夹
- `Flank` object，`core/campaign/formation2/Flank.kt:27`，文件 45 行 —— 翼侧切分器：把一列列兵力按列下标切左  中  右。 口径与兜底： - 列数 ≥3 时各取三分之一给左右翼，余下归中军；列数不足 3 时全部归
- `FormOutcome` data class，`core/campaign/formation2/Form.kt:12`，文件 45 行 —— 军阵行列编排结果快照。 @param soldiers 实际入列兵力；empty 时为 0 @param cols 面宽（列数）；empty
- `Form` object，`core/campaign/formation2/Form.kt:28`，文件 45 行 —— 军阵编排器：给定兵力与面宽排成行×列，余数补末行。 口径与兜底： - 兵力 0 判 empty，行列全零，不参与后续翼侧切分。 - 面宽 ≤
- `FormStats` data class，`core/campaign/formation2/FormStats.kt:11`，文件 50 行 —— 编排画像只读快照。 @param arrangeCount 上报的编排次数 @param emptyCount 兵力为 0 的空阵次数 @p
- `FormStatsRecorder` class，`core/campaign/formation2/FormStats.kt:29`，文件 50 行 —— 编排计数累加器：逐次编排上报空阵  末行补齐  面宽，快照冻结一帧。 为什么计数与编排器分件：编排器保持纯函数口径，统计由上层链路按需挂载，
