package io.legado.app.core.audiobridge.resume

/**
 * 断点记忆结论封闭族（纯 JVM）。
 *
 * 为什么存在：记忆与恢复每步都要给出明确结论——保存成功、原样恢复、失效回退后恢复、
 * 无断点空态、不可受理；回退支必须带原因留痕，禁止崩溃或返回 null 让上层猜。
 */
sealed interface ResumeVerdict {

    /** 保存成功：断点已按书独立落位。 */
    data class Saved(val mark: ResumeMark) : ResumeVerdict

    /** 原样恢复：断点坐标在当前章节结构内全部有效。 */
    data class Restored(val mark: ResumeMark) : ResumeVerdict

    /** 失效回退：坐标经钳制回到最近有效段；reason 逐条记回退原因。 */
    data class Fallback(val mark: ResumeMark, val reason: String) : ResumeVerdict

    /** 无断点空态：该书尚未记忆位置；带原因，禁崩溃。 */
    data class Empty(val reason: String) : ResumeVerdict

    /** 不可受理：书号为空或时间戳非法；原样拒绝不兜底。 */
    data class Rejected(val reason: String) : ResumeVerdict
}
