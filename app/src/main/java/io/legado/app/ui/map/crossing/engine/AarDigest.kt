package io.legado.app.ui.map.crossing.engine

/**
 * AAR 战报摘要（GOTY 机制 M2 / AAR Digest；纯 JVM、纯函数）。
 *
 * 职责：把 [AarScorer] 已经评好的成绩单压成一份可转发、可留档的短文字战报。本层只做排版与措辞，
 * 不复算分数——四维分项分与总分逐字取自入参，不做加权反推，不四舍五入改值；分数口径以评分器为准。
 *
 * 数据边界：
 * - 只消费 [AarReport] 真实存在的字段；快照链里有什么、缺什么，由评分器负责，摘要层不补造。
 * - 入参为 null（壳层未来传入空壳 / 旧数据缺字段）时回落一句固定兜底文案，不抛异常。
 * - 纯函数：无时钟、无随机、无日志、不持有运行态；同一报告两次摘要逐字相等。
 * - 不改入参：只读字段，不回写、不拷贝改写。
 */
object AarDigest {

    /**
     * 上档阈值：对齐评分器星级四星下限（[AarScorer] starsOf：≥75 四星），战报不另立一套刻度，
     * 避免战报口径与成绩单打架。
     */
    private const val TIER_HIGH: Int = 75

    /** 下档阈值：对齐两星下限（starsOf：≥40 两星），40 以下归下档。 */
    private const val TIER_LOW: Int = 40

    /** 兜底文案：无报告可摘时使用，不出现任何具体分数，也不替胜负下判断。 */
    private const val FALLBACK: String = "复盘无成绩记录，暂不出战报。"

    /**
     * 生成战报行。
     *
     * 行数固定：标题行 + 刻度行 +（降级提示行）+ 评语行；null 入参只返回兜底一行。
     *
     * @param report 评分器产出的成绩单；null 回落兜底。
     * @return 若干行短文字，顺序固定、同输入逐字相等。
     */
    fun digest(report: AarReport?): List<String> {
        if (report == null) {
            return listOf(FALLBACK)
        }
        val lines = mutableListOf<String>()
        lines += "战报 · 总分 ${report.total}（${report.stars} 星）"
        lines += "目标达成 ${report.goal}　兵力保全 ${report.preservation}　节奏效率 ${report.tempo}　情报使用 ${report.intel}"
        // 降级报告（快照链过短 / 终局未完局）单独提一句，提示这份成绩只作参考，评语不再加码。
        if (report.degraded) {
            lines += "快照链过短或终局未完局，本份成绩仅供参考。"
        }
        lines += verdict(report.total, report.degraded)
        return lines
    }

    /**
     * 结尾评语，按总分档位给一句克制收束。
     *
     * 阈值留痕：75 / 40 直接复用评分器星级档位边界，本层不引入新刻度；中档「有得有失」，上档
     * 只说打得稳，下档只说欠火候，不替玩家许诺结果。降级报告即使总分偏高也压一句仅供参考，
     * 不在评语里拔高。
     */
    private fun verdict(total: Int, degraded: Boolean): String = when {
        degraded -> "快照链不足或局面未收束，本份成绩仅供参考。"
        total >= TIER_HIGH -> "这一仗打得稳，各条线都交代得过去。"
        total >= TIER_LOW -> "有得有失，复盘里挑得出要补的环节。"
        else -> "场面吃力，几个环节都欠火候。"
    }
}
