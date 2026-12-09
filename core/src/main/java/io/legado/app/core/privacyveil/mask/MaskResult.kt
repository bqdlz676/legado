package io.legado.app.core.privacyveil.mask

/**
 * 遮蔽串构造与替换结果（sealed）。正常态给出遮蔽后的展示串；各边界态均带非空 [reason]，
 * 上层可直接落提示，不允许出现无因可溯的空白态。
 *
 * 为什么遮蔽口径放 core：给定原文、区间与遮蔽串后的替换是纯文本变换，不碰视图、不读时钟、
 * 不持有状态；时间一律由入参 [atMs] 传入，本层不解释时钟来源，便于离线重放与固定时间断言。
 */
sealed class MaskResult {

    /** 遮蔽成功：[output] 未命中区间原样保留，命中码点以遮蔽串逐码点替换。 */
    data class Masked(
        val output: String,
        val maskedCodePoints: Int,
        val spans: List<MaskSpan>,
        val clampedSpans: Int,
        val atMs: Long,
    ) : MaskResult()

    /** 源串为空或全空白：没有可遮蔽内容，[reason] 说明缺失项。 */
    data class SourceBlank(val reason: String) : MaskResult()

    /** 遮蔽串非法：遮蔽串为纯空白 / 不可见字符，会让遮蔽结果与原文无法区分，[reason] 带字符描述。 */
    data class TokenInvalid(val reason: String) : MaskResult()

    /** 遮蔽区间非法：归一后没有任何可遮蔽码点（全零长、纯逆序、整体越界），[reason] 带具体取值。 */
    data class SpanInvalid(val reason: String) : MaskResult()
}
