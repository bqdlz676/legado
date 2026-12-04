package io.legado.app.core.a2.strokes2

/**
 * 常用字笔画数查询。
 *
 * 为什么表外字返 -1 而不是默认 0：0 画在笔画序里会被当成「最少笔画」排到最前，
 * 与真缺数据混在一起无法区分；-1 是明确的失败位，上层必须见 unmapped 后再决定回落
 * 口径，不能让表外字静默挤进排序结果。
 */

/**
 * 单字笔画回执。
 *
 * @param strokes 笔画数；表外字固定 -1，不参与排序
 * @param unmapped 本表查无该字笔画数
 * @param invalid 表内笔画数 ≤ 0，属表数据脏值，按作废处理
 */
data class StrokeOutcome(
    val strokes: Int,
    val unmapped: Boolean,
    val invalid: Boolean,
)

/**
 * 笔画数查询器：内附精简常用字笔画表。
 *
 * 为什么表只收常用字：全量字形笔画属数据资产，应由上层数据包挂接；core 层零外部
 * 依赖，只保留口径演示所需的一小撮字，表外回落路径必须打标可回查。
 */
object StrokeCounter {

    /** 常用字笔画数精简表（大陆规范字形口径）。 */
    private val STROKES: Map<Char, Int> = mapOf(
        '一' to 1, '二' to 2, '十' to 2, '人' to 2, '八' to 2, '入' to 2,
        '三' to 3, '大' to 3, '小' to 3, '山' to 3, '土' to 3, '口' to 3, '马' to 3,
        '木' to 4, '水' to 4, '火' to 4, '日' to 4, '月' to 4, '中' to 4, '天' to 4,
        '心' to 4, '文' to 4, '方' to 4, '手' to 4, '王' to 4,
        '石' to 5, '田' to 5, '白' to 5, '目' to 5, '四' to 5, '生' to 5,
        '禾' to 5, '北' to 5, '汉' to 5, '半' to 5, '永' to 5, '出' to 5, '外' to 5,
        '林' to 8, '国' to 8, '金' to 8, '鱼' to 8,
        '高' to 10, '海' to 10,
    )

    /**
     * 查单字笔画数。表外字返 -1 标 unmapped；表内值 ≤ 0 标 invalid。
     */
    fun count(char: Char): StrokeOutcome {
        val strokes = STROKES[char] ?: return StrokeOutcome(-1, unmapped = true, invalid = false)
        if (strokes <= 0) return StrokeOutcome(strokes, unmapped = false, invalid = true)
        return StrokeOutcome(strokes, unmapped = false, invalid = false)
    }

    /** 整串逐字查询；顺序与原串一致。 */
    fun countText(text: String): List<StrokeOutcome> = text.map { count(it) }
}
