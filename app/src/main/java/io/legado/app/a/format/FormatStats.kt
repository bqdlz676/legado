package io.legado.app.a.format

/**
 * 格式化画像只读快照。
 *
 * @param formatted 格式化调用总次数（含 invalid / future 兜底）
 * @param invalid 判 invalid（负值 / 不可解析）次数
 * @param future 未来时间标记次数
 */
data class FormatStats(
    val formatted: Long,
    val invalid: Long,
    val future: Long,
) {
    companion object {
        /** 空基线：三项归零。 */
        val Empty: FormatStats = FormatStats(0, 0, 0)
    }
}

/**
 * 格式化计数累加器：三路分别上报，快照冻结一帧。
 *
 * 为什么分三个 record 入口：普通、invalid、future 来自不同判定分支，
 * 到达时机不同；合在一个入口会强迫上层先凑齐结果再上报。
 */
class FormatStatsRecorder {

    private var formatted = 0L
    private var invalid = 0L
    private var future = 0L

    /** 上报一次普通格式化。 */
    fun recordFormat() {
        formatted++
    }

    /** 上报一次 invalid 兜底（同时计一次格式化）。 */
    fun recordInvalid() {
        formatted++
        invalid++
    }

    /** 上报一次 future 标记（同时计一次格式化）。 */
    fun recordFuture() {
        formatted++
        future++
    }

    /** 取只读快照。 */
    fun snapshot(): FormatStats = FormatStats(formatted, invalid, future)
}
