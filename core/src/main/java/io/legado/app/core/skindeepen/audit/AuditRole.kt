package io.legado.app.core.skindeepen.audit

/**
 * 对比度守卫的三级文字角色：正文 / 次文 / 强调，各挂自己的最低对比度下限。
 *
 * 〔阈值口径〕正文按 WCAG AA 正文 4.5:1；次文由主文弱化派生，按大字号档 3.0:1；
 * 强调仍是可读文字，与正文同档 4.5:1。比较含等号：恰等于下限算达标。
 */
enum class AuditRole(
    /** 本角色最低对比度比；阈值集中枚举内，改口径只改这里。 */
    val minContrast: Double,
) {

    /** 正文：主阅读文字，下限最严。 */
    BODY(4.5),

    /** 次文：辅助说明 / 注释，刻意弱于正文，下限放宽。 */
    SECONDARY(3.0),

    /** 强调：标题 / 强调块内文字，可读性按正文档卡。 */
    ACCENT(4.5),
}

/**
 * 一条待校验前景条目：角色 + 前景 ARGB 整数；背景由审计入口统一传入。
 *
 * @param role 文字角色，决定走哪一档下限
 * @param foreground 前景 0xAARRGGBB；本守卫只回报不修改，原色原样回传
 */
data class AuditEntry(
    val role: AuditRole,
    val foreground: Long,
)

/**
 * 单条校验结论：对比比 / 是否达标 / 不达原因 / 明度建议；原前景色不被改动。
 *
 * @param role 回源角色
 * @param foreground 原始前景 ARGB，守卫未做任何改写
 * @param background 参与比对的背景 ARGB
 * @param contrast 实测对比度比 [1,21]
 * @param threshold 本角色下限
 * @param passed `true` 达标；`false` 不达，带 [reason] 与 [suggestion]
 * @param reason 不达原因；达标时为空串
 * @param suggestion 明度建议；达标时为 `null`
 */
data class ContrastVerdict(
    val role: AuditRole,
    val foreground: Long,
    val background: Long,
    val contrast: Double,
    val threshold: Double,
    val passed: Boolean,
    val reason: String,
    val suggestion: ContrastSuggestion?,
)
