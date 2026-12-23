package io.legado.app.core.audiobridge.progress

/**
 * 进度桥操作结论封闭族（纯 JVM）。
 *
 * 为什么存在：跳转每步都要给出明确结论——命中跳转、越界钳制跳转、空队列空态、
 * 坐标未找到；空态与拒绝各自成支，禁止崩溃或返回 null 让上层猜。
 */
sealed interface ProgressVerdict {

    /** 跳转结果：落点段、是否经越界钳制、原因留痕。 */
    data class Jumped(
        val segment: ProgressSegment,
        val clamped: Boolean,
        val reason: String,
    ) : ProgressVerdict

    /** 空队列空态：无段可跳；带原因，禁崩溃。 */
    data class EmptyQueue(val reason: String) : ProgressVerdict

    /** 不可受理：坐标在队列中不存在；原样拒绝不兜底猜段。 */
    data class Rejected(val reason: String) : ProgressVerdict
}
