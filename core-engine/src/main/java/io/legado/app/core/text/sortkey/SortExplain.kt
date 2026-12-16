package io.legado.app.core.text.sortkey

/**
 * 单条目排序解释：模式、键、是否降级、一句话说明。
 *
 * @param mode 使用的排序模式
 * @param key 算出的排序键原文（可回源核对）；空条目为空串
 * @param degraded 是否降级：任一关键字缺键落末尾段，或条目为空 / `null`
 * @param message 一句话说明（中文短句，可直接展示给上层核对）
 */
data class SortExplainResult(
    val mode: SortMode,
    val key: String,
    val degraded: Boolean,
    val message: String,
)

/**
 * 排序解释器：给一条目说明「用了哪种模式、键是什么、降级了没有」。
 *
 * 〔口径〕键与降级标记都由 [SortKeys] 同一套构造口径得出，解释层不另算键，避免展示值与
 * 实际排序值漂移；本件只读不抛。
 */
class SortExplain(private val keys: SortKeys) {

    /** 解释入口：`null` 条目单独标注空值落尾，不参与键构造。 */
    fun explain(text: String?, mode: SortMode): SortExplainResult {
        if (text == null) {
            return SortExplainResult(
                mode = mode,
                key = "",
                degraded = true,
                message = "空条目：不参与键比较，排最后",
            )
        }
        val key = keys.key(text, mode)
        val degraded = keys.isDegraded(text, mode)
        val note = if (degraded) "；存在缺键，已降级落末尾段" else "；键完整，未降级"
        return SortExplainResult(
            mode = mode,
            key = key,
            degraded = degraded,
            message = "模式=${modeLabel(mode)}；键=$key$note",
        )
    }

    /** 模式中文名：与枚举一一对应，便于直接展示。 */
    private fun modeLabel(mode: SortMode): String = when (mode) {
        SortMode.PINYIN -> "音序"
        SortMode.STROKE -> "笔画"
        SortMode.RADICAL -> "部首"
        SortMode.UNICODE -> "Unicode"
    }
}
