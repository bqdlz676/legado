package io.legado.app.core.host.teahorseform

// 统计画像件：按状态位与轻重档累计形制核算轮次；data class 不手写 copy/equals/hashCode。
// 适用条件：累计只在单进程实例内进行，跨轮对账以 snapshot() 不可变快照为准。

/** 形制画像：状态分桶与驮载分桶并列，便于上层同时看合法率与载重结构。 */
data class TeahorseFormStats(
    val rounds: Int,
    val plainCount: Int,
    val emptyCount: Int,
    val assumedCount: Int,
    val invalidCount: Int,
    val lightCount: Int,
    val balancedCount: Int,
    val heavyCount: Int,
    val overCount: Int,
) {
    companion object {
        // 空基线：未发生任何核算时的回执，避免上层拿到 null 或半初始化对象。
        val Empty: TeahorseFormStats = TeahorseFormStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    // 合法轮次：PLAIN 与 ASSUMED 都属于入参可收口的有效批次，不计入废单。
    fun validRounds(): Int = plainCount + assumedCount

    // 废单轮次：只有 INVALID 视为错录需复核；EMPTY 是空态兜底，不记废单。
    fun invalidRounds(): Int = invalidCount

    // 驮载分桶合计：应与 rounds 一致，供快照自洽校验，防止漏记档位。
    fun bandTotal(): Int = lightCount + balancedCount + heavyCount + overCount

    // 偏沉批次：重驮与超载合计，供上层识别需要关注运力的批次占比。
    fun heavyRounds(): Int = heavyCount + overCount

    // 超载批次：单独成桶，调度增派只看这一档，不与重驮混计。
    fun overRounds(): Int = overCount

    // 摘要串：固定分段计数，供注记落纸；不依赖平台格式化器。
    fun summarize(): String =
        "轮次 $rounds｜合法 ${validRounds()}｜空态 $emptyCount｜废单 ${invalidRounds()}｜偏沉 ${heavyRounds()}"
}

/** 累加器：私有可变计数，对外只出不可变快照；读侧重复调用 snapshot 不改变累计值。 */
class TeahorseFormStatsRecorder {
    private var rounds = 0
    private var plain = 0
    private var empty = 0
    private var assumed = 0
    private var invalid = 0
    private var light = 0
    private var balanced = 0
    private var heavy = 0
    private var over = 0

    // 单条回执入账：状态位与档位各归一桶；非法回执档位记平驮，不污染载重结构。
    fun record(result: FormResult) {
        rounds += 1
        when (result.mark) {
            FormMark.PLAIN -> plain += 1
            FormMark.EMPTY -> empty += 1
            FormMark.ASSUMED -> assumed += 1
            FormMark.INVALID -> invalid += 1
        }
        when (result.band) {
            LoadBand.LIGHT -> light += 1
            LoadBand.BALANCED -> balanced += 1
            LoadBand.HEAVY -> heavy += 1
            LoadBand.OVER -> over += 1
        }
    }

    // 快照：逐字段拷贝当前计数；后续 record 不回溯改动已发出的快照。
    fun snapshot(): TeahorseFormStats = TeahorseFormStats(
        rounds = rounds,
        plainCount = plain,
        emptyCount = empty,
        assumedCount = assumed,
        invalidCount = invalid,
        lightCount = light,
        balancedCount = balanced,
        heavyCount = heavy,
        overCount = over,
    )
}
