package io.legado.app.ui.config.diag

/**
 * 诊断面板只读视图模型（纯 JVM 纯数据，不持 UI / 平台类型）。
 *
 * 每个 core Host 经桥收口为一条 [DiagBlock]：状态名 / 失败原因 / 可读摘要 / 累计统计。
 * 判定规则全部留在 core，桥层只做入参翻译与快照回读，不在本模型抄第二份规则。
 */
data class DiagBlock(
    /** Host 稳定键（包内短名，注册点断言与面板分组共用）。 */
    val hostKey: String,
    /** Host 展示标题。 */
    val title: String,
    /** core 显式状态：Ready / Degraded / Empty / Failed（音量域无 Empty 态，对齐 core）。 */
    val stage: String,
    /** Failed / Degraded 原因；正常通过为空串。 */
    val reason: String,
    /** core 快照的可读摘要（几何 / 档位 / 候选等），空态留给面板兜底文案。 */
    val summary: String,
    /** 累计统计只读快照，键名稳定，值归一为 Long。 */
    val stats: Map<String, Long>,
)
