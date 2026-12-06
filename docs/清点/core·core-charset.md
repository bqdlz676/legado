# core / core/charset 类清单（机检）

类 6 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `CharsetDetector` object，`core/charset/CharsetDetector.kt:25`，文件 436 行 —— 导入文件「编码探测与乱码判定」内核（纯 JVM，零平台依赖）。 为什么归 core：书导入时「头部字节是什么编码、直接解码会不会出乱码、该先
- `EvidenceCode` enum class，`core/charset/CharsetDetector.kt:347`，文件 436 行 —— 依据码：每条候选编码给出可回源的判定证据；新增证据必须能对应到扫描里的某条计数规则。
- `CharsetCandidate` data class，`core/charset/CharsetDetector.kt:366`，文件 436 行 —— 单个候选编码：编码名 + 置信度（0f..1f）+ 依据码，三件缺一不可。 *
- `DecodeAction` enum class，`core/charset/CharsetDetector.kt:373`，文件 436 行 —— 建议解码动作：直接用  按候选依次重试  拒收。 *
- `VerdictFields` data class，`core/charset/CharsetDetector.kt:385`，文件 436 行 —— 探测结论共享字段；sealed 三分支各持一份，避免十个字段在子类里重复声明。 *
- `CharsetVerdict` sealed interface，`core/charset/CharsetDetector.kt:401`，文件 436 行 —— 探测封闭结论：边界不写进类型就一定会漏成 null 或静默降级；接线层按分支穷尽处理。
