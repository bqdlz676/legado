package io.legado.app.core.a11y.deepen.touch

/**
 * 触达校验留痕载体：实测 dp、建议 dp、判定原因逐项目留档；时刻由 `nowMs` 入参带入。
 *
 * 为什么建议值也留痕：过小项返修后要能对照「当初差多少、建议扩到多少」；
 * 本层只记录建议，不承担实际缩放。
 */
data class Trace(
    /** 目标标识；密度级兜底记录用空串。 */
    val targetId: String,
    /** 实测宽度（dp 等效）；非法尺寸记 NaN。 */
    val reportedDpWidth: Float,
    /** 实测高度（dp 等效）；非法尺寸记 NaN。 */
    val reportedDpHeight: Float,
    /** 建议宽度（dp 等效）；达标侧取实测值，不足侧取最小触达值。 */
    val suggestDpWidth: Float,
    /** 建议高度（dp 等效）。 */
    val suggestDpHeight: Float,
    /** 判定分支一句话说明。 */
    val reason: String,
    /** 本次校验时刻（毫秒，入参化）。 */
    val nowMs: Long,
)
