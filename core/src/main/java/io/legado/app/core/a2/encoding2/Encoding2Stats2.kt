package io.legado.app.core.a2.encoding2

/**
 * 编码判定统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是单趟字节样本的即时判定，画像是跨多份样本累计的
 * 回显（判了几份、UTF-8 / GBK / BOM 各几成、推定 / 截断 / 非法各几）；累计
 * 过程放 [Encoding2Stats2Recorder]，出账落成快照拷贝，外部拿不到可变状态。
 *
 * @param probeCount 计入样本份数
 * @param utf8Count 判为 UTF-8 的份数（含 BOM 与截断候选）
 * @param gbkCount 判为 GBK 的份数（含截断候选）
 * @param bomCount 命中显式 BOM 的份数
 * @param assumedCount 完整合法推定份数
 * @param clampedCount 尾部半截字符钳制份数
 * @param invalidCount 无法判定份数
 */
data class Encoding2Stats2(
    val probeCount: Int,
    val utf8Count: Int,
    val gbkCount: Int,
    val bomCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Encoding2Stats2 = Encoding2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：逐份吃 [Encoding2Result]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每批导入可独立起止，多份记录互不串账。
 */
class Encoding2Stats2Recorder {

    private var probeCount = 0
    private var utf8Count = 0
    private var gbkCount = 0
    private var bomCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份判定回执；按编码名与三态分别计数。 */
    fun record(result: Encoding2Result) {
        probeCount++
        when (result.encoding) {
            "UTF-8" -> utf8Count++
            "GBK" -> gbkCount++
        }
        if (result.bomLength > 0) bomCount++
        when (result.state) {
            Encoding2State.ASSUMED -> assumedCount++
            Encoding2State.CLAMPED -> clampedCount++
            Encoding2State.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Encoding2Stats2 =
        Encoding2Stats2(
            probeCount = probeCount,
            utf8Count = utf8Count,
            gbkCount = gbkCount,
            bomCount = bomCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
}
