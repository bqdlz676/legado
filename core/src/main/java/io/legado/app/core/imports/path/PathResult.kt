package io.legado.app.core.imports.path

/**
 * 路径归一结果 sealed 分支：成功给 [Normalized]，输入不可用给 [Invalid]。
 * 为什么 sealed：归一出口只有两类，上层 when 穷尽即可，不会漏判失败分支；失败不抛异常，走 [Invalid]。
 */
sealed class PathResult {

    /** 归一成功：clean 为归一后路径，ext 为小写无点扩展名，notes 为改写留痕，nowMs 由调用方入参携带。 */
    data class Normalized(
        val clean: String,
        val ext: String,
        val notes: List<PathNote>,
        val nowMs: Long,
    ) : PathResult()

    /** 归一拒绝：raw 为原始输入（可空），reason 说明为何不可归一；本件不读系统时钟、不抛异常。 */
    data class Invalid(
        val raw: String?,
        val reason: String,
        val nowMs: Long,
    ) : PathResult()
}
