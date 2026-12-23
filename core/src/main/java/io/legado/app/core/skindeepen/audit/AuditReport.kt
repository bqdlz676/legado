package io.legado.app.core.skindeepen.audit

/**
 * 明度建议方向：压暗 / 提亮 / 不变；守卫只给方向与偏移，不回写新色值。
 */
enum class LightnessDirection {

    /** 亮底：前景应向黑压暗，偏移取负。 */
    DARKEN,

    /** 暗底：前景应向白提亮，偏移取正。 */
    LIGHTEN,

    /** 无需调整（达标条目不出建议）。 */
    NONE,
}

/**
 * 不达标的明度建议一条：只动明度、不动色相与饱和度；原色由上层保留。
 *
 * @param role 被建议角色，回源对照 [AuditEntry.role]
 * @param direction 建议方向，见 [LightnessDirection]
 * @param lightnessDelta 明度偏移 [-1,1]：方向定号，量级按缺口占比估算
 * @param note 人话说明，供上层提示文案回源
 */
data class ContrastSuggestion(
    val role: AuditRole,
    val direction: LightnessDirection,
    val lightnessDelta: Double,
    val note: String,
)

/**
 * 审计结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 */
sealed interface AuditOutcome {

    /**
     * 全达标态：所有条目对比度均过本角色下限。[entries] 次序与入参一致。
     */
    data class Passed(
        val entries: List<ContrastVerdict>,
    ) : AuditOutcome

    /**
     * 有未达标态：至少一条低于下限；[entries] 含全部条目（达标 + 不达），
     * [worst] 为缺口最大的一条，交上层优先返修。
     */
    data class Reviewed(
        val entries: List<ContrastVerdict>,
        val worst: ContrastVerdict,
    ) : AuditOutcome

    /**
     * 数据不足态：条目为空等无法成链校验的情形；带原因交上层提示，不按空报告兜底。
     */
    data class Insufficient(
        val reason: String,
    ) : AuditOutcome
}

/**
 * 审计留痕：通过 / 不达标计数可回源。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 ramp / texture / audit 三包内各自声明，
 * 靠 FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    val entryCount: Int,
    val passCount: Int,
    val failCount: Int,
)
