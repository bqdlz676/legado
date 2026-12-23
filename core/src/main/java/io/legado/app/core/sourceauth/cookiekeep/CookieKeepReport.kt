package io.legado.app.core.sourceauth.cookiekeep

/**
 * 留存判定四态；纯标签枚举，不散字符串。
 *
 * 为什么分四态：长期有效与有效是两类「不用动」的凭据，但长期不占续期队列；
 * 临期与已过期是两类受阻态，临期抢续、已过期要重登，处置路径必须分开。
 */
enum class KeepVerdict {

    /** 无过期时间且规则承认长期：视为长期有效，不进续期队列。 */
    LONG_LIVED,

    /** 剩余寿命大于续期窗口：有效，暂不处理。 */
    VALID,

    /** 剩余寿命落入 [0, 续期窗口]：临期，提前续期。 */
    EXPIRING,

    /** 剩余寿命小于 0：已过期，需重新登录拿凭据。 */
    EXPIRED,
}

/**
 * 单条凭据留存回执：原记录、判定结论与剩余寿命并列。
 *
 * @param record 原始输入记录，原样回挂便于回查
 * @param verdict 判定结论，见 [KeepVerdict]
 * @param remainingMs 剩余寿命（毫秒）；长期有效记 [Long.MAX_VALUE]，不做负余量伪装
 * @param note 判定说明短句（中文，可回源展示）
 */
data class CookieEntry(
    val record: CookieRecord,
    val verdict: KeepVerdict,
    val remainingMs: Long,
    val note: String,
)

/**
 * 批量留存评估封闭结果：成功 / 空表 / 参数非法，三态互斥禁 `null`。
 */
sealed interface CookieKeepPlan {

    /**
     * 成功：全部记录已判定。
     *
     * @param entries 回执序列，按入参顺序排列
     * @param longLivedCount 判长期有效的条数
     * @param validCount 判有效的条数
     * @param expiringCount 判临期的条数
     * @param expiredCount 判已过期的条数
     * @param evaluatedAtMs 评估时刻；由接线层以 nowMs 传入，本件不读系统钟
     */
    data class Success(
        val entries: List<CookieEntry>,
        val longLivedCount: Int,
        val validCount: Int,
        val expiringCount: Int,
        val expiredCount: Int,
        val evaluatedAtMs: Long,
    ) : CookieKeepPlan

    /**
     * 空表：入参记录为空，出空回执而非崩溃。
     *
     * @param reason 空表原因短句（中文，可回源展示）
     */
    data class Empty(val reason: String) : CookieKeepPlan

    /**
     * 参数非法：空白回查键、过期时刻越界或签发时刻晚于评估时刻，未进入判定。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     * @param badNames 坏记录名称清单，去重升序留痕；参数级非法时可为空表
     */
    data class InvalidParameter(
        val reason: String,
        val badNames: List<String>,
    ) : CookieKeepPlan
}
