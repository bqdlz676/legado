package io.legado.app.core.host.jacketpeak

/**
 * 护封上沿对位输入。
 * jacketH 护封高；bookH 书高（整数口径，零与负值另判）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么两项放一起：上沿超出量与是否露出内封，由护封高对书高的差值决定，
 * 单看护封高判不出对位偏不偏。
 */
data class JacketpeakInput(
    val jacketH: Int,
    val bookH: Int,
    val nowMs: Long
)

/**
 * 上沿对位诊断结果四态，禁 null 兜底。
 * Ready 未露内封；Degraded 超出 6 需下移；
 * Empty 书高为零；Failed 任一输入为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class JacketpeakResult {

    /** 对位正常：超出量与建议下移量随结果回传。 */
    data class Ready(
        val overhang: Int,
        val suggestDown: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : JacketpeakResult()

    /** 露出内封：给出超出阈值之外的下移建议量。 */
    data class Degraded(
        val overhang: Int,
        val suggestDown: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketpeakResult()

    /** 空态：书高为零，无可对齐的基准。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketpeakResult()

    /** 非法态：输入为负，宿主不做折算。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketpeakResult()
}
