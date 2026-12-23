package io.legado.app.core.backup.verify.check

/**
 * 单条校验结论枚举。
 *
 * 为什么拆四态而不是布尔：期望侧缺摘要、实际侧缺字节、摘要不符、摘要一致，四种情况
 * 处置不同——前两种是「无法裁决」，不能混进「内容损坏」的失败里，也不能当通过放行。
 */
enum class Verdict {
    /** 期望摘要与实际摘要逐字节一致。 */
    MATCH,

    /** 两侧摘要都在场但不一致：内容被篡改或截断。 */
    MISMATCH,

    /** 实际侧未取到字节，拿不到实际摘要。 */
    MISSING,

    /** 期望侧未登记摘要（未校验标记），无法构成有效比对。 */
    UNCHECKED,
}

/**
 * 单条校验结果（不可变）。
 *
 * @param path 条目回源路径，与清单对齐。
 * @param expected 期望摘要；null 表示期望侧未登记。
 * @param actual 实际摘要；null 表示实际侧未取到字节。
 * @param verdict 裁决结论。
 */
data class VerifyItem(
    val path: String,
    val expected: ByteArray?,
    val actual: ByteArray?,
    val verdict: Verdict,
) {

    /** 仅 [Verdict.MATCH] 计通过；其余三态一律不通过。 */
    fun isOk(): Boolean = verdict == Verdict.MATCH
}
