package io.legado.app.contrast.data

/** 上下文锚点：书名 + 当前历史年份（公元前为负；0 表示未知）。 */
data class ContextAnchor(val bookId: String, val year: Int = 0)

/** 点字/点词的解析结果。 */
sealed class Resolution {
    data class Era(val entry: EraEntry) : Resolution()
    data class Entity(val term: String, val primary: StateEntity, val others: List<StateEntity>) : Resolution()
}

/**
 * 消歧 + 纪年解析（灵魂闭环：点「晋」→ 春秋晋国；点「鲁隐公元年」→ 前722 己未）。
 * 规则来自 GL-031：high 默认命中；medium 标「待校」；low 只做参考义项、不进默认命中。
 */
object Disambiguator {

    /** 多字词条（纪年 / 篇名），命中优先于单字。 */
    val COMPOUND_TERMS: List<String> = listOf("鲁隐公元年", "僖公三十年", "郑伯克段于鄢", "烛之武退秦师")

    /** 单字国名 / 朝代名。 */
    val SINGLE_TERMS: List<String> = listOf("晋", "鲁", "郑", "秦", "楚", "周", "齐", "卫", "宋", "陈")

    fun resolve(
        name: String,
        anchor: ContextAnchor,
        eras: List<EraEntry>,
        states: List<StateEntity>,
    ): Resolution? {
        eras.firstOrNull { it.label == name }?.let { return Resolution.Era(it) }
        val all = states.filter { it.name == name }
        if (all.isEmpty()) return null

        // 一阶：年代窗口内且 high 置信 → 直接命中（如 前722 落在 晋国 -1046..-376 内）。
        val inWindow = if (anchor.year != 0) all.filter { anchor.year in it.start..it.end } else emptyList()
        // 二阶：窗口内无 high 时退窗口内 medium；再退全表 high → medium → 首个（low 永不默认命中）。
        val primary = inWindow.firstOrNull { it.confidence == "high" }
            ?: inWindow.firstOrNull { it.confidence == "medium" }
            ?: all.firstOrNull { it.confidence == "high" }
            ?: all.firstOrNull { it.confidence == "medium" }
            ?: all.first()
        return Resolution.Entity(name, primary, all.filter { it !== primary })
    }

    /** 置信度中文标：high→确证，medium→待校，low→待考。 */
    fun confidenceLabel(confidence: String): String = when (confidence) {
        "high" -> "确证"
        "medium" -> "待校"
        else -> "待考"
    }
}