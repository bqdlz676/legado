# core / person/disambiguate 类清单（机检）

类 8 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `AmbiguityPolicy` enum class，`core/person/disambiguate/AmbiguityPolicy.kt:9`，文件 84 行 —— 歧义处置三档策略：问用户  带提示取头名  放弃自动归并。 为什么分三档：线索充分时直接归并，省掉一次人工打断；头名占优但不绝对时取头名并把
- `PolicyDecision` data class，`core/person/disambiguate/AmbiguityPolicy.kt:24`，文件 84 行 ⚠同名2处 —— 策略裁决结论：档位 + 选档理由 + [AmbiguityPolicy.GIVE_UP] 时缺什么线索。 [missingHints] 稳定
- `AmbiguityPolicyResolver` object，`core/person/disambiguate/AmbiguityPolicy.kt:31`，文件 84 行 —— 由分数分布自动选档；纯函数，不回改打分结果。 *
- `Disambiguator` object，`core/person/disambiguate/Disambiguator.kt:10`，文件 161 行 —— 同名／别名消歧打分器（纯 JVM 内核：不读大表、不联网、不读时钟、不取随机）。 口径：每个候选按六条判据逐项打分，明细可回读；排序后交 [
- `PersonCandidate` data class，`core/person/disambiguate/PersonCandidate.kt:18`，文件 36 行 —— 待消歧人物候选（纯 DTO，全字段可空；null = 该线索未提供，不按空字符串硬比）。 为什么全可空：候选来自多源交叉（person.tx
- `QueryContext` data class，`core/person/disambiguate/QueryContext.kt:13`，文件 29 行 —— 正文出现人名时的上下文线索（纯 DTO；缺线索为 null，打分层对应判据留 0 分痕）。 @param surface 正文出现的字面（名
- `ScoreItem` data class，`core/person/disambiguate/ScoreBreakdown.kt:9`，文件 35 行 —— 单条打分依据：判据键 + 分值（负为减分）+ 一句理由。 为什么不许只给总分：同名误判会顺着关系图污染连线与出场统计，排查时必须能回读 「这
- `ScoreBreakdown` data class，`core/person/disambiguate/ScoreBreakdown.kt:18`，文件 35 行 —— 逐项分明细与总分。[total] 恒等于各项 [ScoreItem.delta] 的代数和（单测锁死该不变量）。
