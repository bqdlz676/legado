# core / core/font 类清单（机检）

类 23 个，跨文件 3 个，其中简单类名在他处另有同名 3 个。

- `FontFallbackResolver` object，`core/font/FontFallbackResolver.kt:31`，文件 379 行 —— 字体「缺字回退链与不可覆盖兜底裁决」纯 JVM 内核（A 段纯新增，零平台依赖，不加载真实字体文件）。 为什么存在：正文遇生僻字  异体字 
- `CoverageInterval` data class，`core/font/FontFallbackResolver.kt:266`，文件 379 行 —— 覆盖码位区间（闭区间，含两端点）；`start > end` 视为倒置无效，归一阶段剔除，不参与覆盖判定。 @param start 区间起
- `FontCandidate` data class，`core/font/FontFallbackResolver.kt:274`，文件 379 行 —— 链上一个候选字体（不可变纯数据）。 @param fontId 字体标识；空白属键字段缺失，入口校验拦截。 @param intervals
- `CodepointOutcome` data class，`core/font/FontFallbackResolver.kt:288`，文件 379 行 —— 单个码位落字结果（不可变纯数据）。 @param codepoint Unicode 码位；代理对整体判定，单条对应一个完整码位。 @par
- `FontRun` data class，`core/font/FontFallbackResolver.kt:306`，文件 379 行 —— 合并后的连续同字体区间（码位序号闭区间，序号以拆出的码位序列计）。 @param startIndex 起始码位序号（含）。@param e
- `FallbackLevel` sealed class，`core/font/FontFallbackResolver.kt:318`，文件 379 行 ⚠同名2处 —— 命中层级：主字体  回退名次  系统兜底  不可覆盖。层级只表达承接者在链上或兜底处置中的位置， 不表达字重或变体是否精确（字重  变体距离
- `ResolutionPayload` data class，`core/font/FontFallbackResolver.kt:350`，文件 379 行 —— 成功态共用载荷：逐码位结果、合并区间、不可覆盖计数与清单。 @param outcomes 逐码位落字结果，次序与文本码位序列一致。 @pa
- `FallbackResolution` sealed class，`core/font/FontFallbackResolver.kt:362`，文件 379 行 —— 字体回退裁决封闭结果（sealed 五态互斥，禁 `null`）。 真实字体加载、覆盖表采集、字形度量与排版不在本件，归装配层与度量件。
- `FontSubsetBudget` object，`core/font/FontSubsetBudget.kt:27`，文件 291 行 —— 字体子集预算（core 纯 JVM 内核，零平台依赖）。 为什么存在：总纲 A8 性能红线要求「字体子集≤200KB」；本件只做字符级集合取
- `CharTier` enum class，`core/font/FontSubsetBudget.kt:191`，文件 291 行 —— 字符字级：对应 GB2312 两级常用字与表外生僻字，决定非强制字之间的装入优先级。 *
- `CharEntry` data class，`core/font/FontSubsetBudget.kt:211`，文件 291 行 ⚠同名3处 —— 单字条目（不可变）：频次与字节预估由调用方按字重给出（常用近似 2 字重 × 字宽）， 本件只消费，不反推字宽。 @param char 单
- `EntryOffender` data class，`core/font/FontSubsetBudget.kt:219`，文件 291 行 —— 入参非法条目定位：带回原下标与非法数值，便于上层定位数据源问题，不做静默兜底。 *
- `DuplicateTrace` data class，`core/font/FontSubsetBudget.kt:226`，文件 291 行 ⚠同名2处 —— 重复字痕迹：同字多次出现时记录首现位置与全部重复下标，去重过程可回源审计。 *
- `ForcedOverflowItem` data class，`core/font/FontSubsetBudget.kt:233`，文件 291 行 —— 强制字超预算明细：单字字节与累计字节一并列出，[exceedsBudget] 标出首个超支点。 *
- `FontBudgetResult` sealed interface，`core/font/FontSubsetBudget.kt:244`，文件 291 行 —— 子集预算规划结论（sealed 分型）：成功态带选入  淘汰  覆盖缺口，其余分支各自 携带原因与定位明细；不存在 null、不存在静默降级
- `FontPairing` object，`core/font/TypefacePairing.kt:29`，文件 447 行 —— 阅读页三档字体配对与字重取用纯 JVM 内核（A 段纯新增，零平台依赖，不加载真实字体文件）。 为什么存在：阅读屏同一屏共存标题  正文  
- `FontFamilyCandidate` data class，`core/font/TypefacePairing.kt:334`，文件 447 行 —— 可用字体族候选（不可变纯数据，由上层从真实字体元数据采集后注入；本件不解析字体文件）。 @param name 族名；空白属键字段缺失，上层
- `FontPreference` data class，`core/font/TypefacePairing.kt:347`，文件 447 行 —— 用户字体偏好（可选覆盖）；任一字段为空表示该档沿用规格默认口径。 @param familyName 偏好族名；清单内查不到即回默认族并记降
- `PairingInput` data class，`core/font/TypefacePairing.kt:361`，文件 447 行 —— 配对输入（不可变纯数据）。 @param available 可用族清单；空清单落数据不足态。 @param preference 用户偏好
- `TierRole` enum class，`core/font/TypefacePairing.kt:370`，文件 447 行 —— 三档角色：标题  正文  注释；同屏共存，字号严格递减。 *
- `TierPairing` data class，`core/font/TypefacePairing.kt:396`，文件 447 行 —— 单档配对结论（不可变纯数据）。 @param role 档位角色。 @param familyName 实际取用族名；不出文件路径、不出平台
- `DegradationEntry` data class，`core/font/TypefacePairing.kt:415`，文件 447 行 —— 降级链条目：记录「原本要什么 → 实际取什么 → 为什么」，供上层诊断与读者侧提示。 @param role 发生降级的档位。 @param
- `FontPairingResult` sealed class，`core/font/TypefacePairing.kt:427`，文件 447 行 —— 配对封闭结果（sealed 两态互斥，禁 `null`）。 视觉样式落地、真实字体加载、字符缺字回退不在本件，归装配层与回退链件。
