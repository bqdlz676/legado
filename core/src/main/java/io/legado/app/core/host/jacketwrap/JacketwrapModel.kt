package io.legado.app.core.host.jacketwrap

/**
 * 护封套合 · 封宽高与书厚输入。
 * coverW 单面封板宽；coverH 封高；bookThick 书脊厚（整数口径，负值另判）；
 * nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算。
 * 为什么三项放一起：展开总宽与四边包边余量，由封宽、封高对折书厚共同决定，
 * 单看任何一项都判不出护封够不够包。
 */
data class JacketwrapInput(
    val coverW: Int,
    val coverH: Int,
    val bookThick: Int,
    val nowMs: Long
)

/**
 * 护封套合诊断结果四态，禁 null 兜底。
 * Ready 包边余量充足；Degraded 单边包边不足 10 需接长；
 * Empty 封宽为零或封高为零；Failed 任一输入为负。
 * 每态都带文案键与建议键，壳层只做文案翻译，不自行判断。
 */
sealed class JacketwrapResult {

    /** 包边充足：展开总宽与四边单边包边宽随结果回传。 */
    data class Ready(
        val unfoldTotal: Int,
        val topEdge: Int,
        val bottomEdge: Int,
        val leftEdge: Int,
        val rightEdge: Int,
        val edgeWrap: Int,
        val titleKey: String,
        val bodyKey: String,
        val nowMs: Long
    ) : JacketwrapResult()

    /** 包边不足：给出补足到标准单边包边的建议单边宽。 */
    data class Degraded(
        val unfoldTotal: Int,
        val edgeWrap: Int,
        val suggestedSide: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketwrapResult()

    /** 空态：封宽或封高为零，无可套合的基准面。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketwrapResult()

    /** 非法态：输入为负，宿主不做折算。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long
    ) : JacketwrapResult()
}
