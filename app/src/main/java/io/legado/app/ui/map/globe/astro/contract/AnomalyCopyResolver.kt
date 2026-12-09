package io.legado.app.ui.map.globe.astro.contract

import io.legado.app.core.i18n.LocaleMessageResolver

/**
 * 异象文案键 → 展示句宿主解析层（纯 JVM；不读资源文件、不持全局状态）。
 *
 * 〔分工〕内核（W251 / W253）只出文案键（`anomaly.<type>.<段>`），不内置中文展示句；
 * 键表与候选文案归宿主文案层。选择 / 回退 / 占位符替换统一走 core 纯 JVM 选择器
 * [LocaleMessageResolver]（精确标签 → 主语言 → 缺省语言 → 首条候选四级回退），
 * 本件只维护异象题名与三段节奏短语两张小表，不另造第二套回退规则。
 *
 * 〔语言口径〕当前候选仅 `zh`（首条候选 / 兜底序）与 `en`（选择器缺省语言）；
 * 其余语言（ja / pt / vi / es / 繁中等）完整展示句资源表待宿主资源层收口，
 * 本轮不造未核验译文。未登记键 / 空文案由选择器与本件收口为键本身。
 *
 * 〔边界〕空键返空串；未登记键 / 空文案回退键本身，不补占位串、不造空白展示句；
 * 语言标签非法由选择器落 [LocaleMessageResolver.ResolveResult.InvalidLocale]，
 * 本件同样回退键本身。
 */
object AnomalyCopyResolver {

    /** 单条双语候选：[zh] 为首条候选，[en] 为缺省语言候选；其余语言待资源层收口。 */
    private data class CopyPair(val zh: String, val en: String)

    /** 类型前缀 → 双语题名；前缀与 W253 `AnomalyType.textKeyPrefix` 逐字对齐。 */
    private val TITLES: Map<String, CopyPair> = mapOf(
        "anomaly.yinghuo_shouxin" to CopyPair("荧惑守心", "Mars stationary at Heart"),
        "anomaly.huibei_rudou" to CopyPair("彗孛入斗", "Comet at the Dipper"),
        "anomaly.rishi" to CopyPair("日食", "Solar eclipse"),
        "anomaly.yueshi" to CopyPair("月食", "Lunar eclipse"),
        "anomaly.wuxing_lianzhu" to CopyPair("五星连珠", "Five-planet conjunction"),
        "anomaly.kexing" to CopyPair("客星出", "Guest star appears"),
        "anomaly.taibai_zhoujian" to CopyPair("太白昼见", "Venus seen in daylight"),
        "anomaly.tiangou" to CopyPair("天狗", "Sky dog"),
        "anomaly.xingyun" to CopyPair("星陨", "Starfall"),
        "anomaly.jingxing" to CopyPair("景星", "Auspicious star"),
    )

    /** 段后缀 → 双语节奏短语；段键与 W253 关键帧 `textKey` 尾段逐字对齐。 */
    private val SEGMENT_PHRASES: Map<String, CopyPair> = mapOf(
        "opening" to CopyPair("观象将起", "portent rising"),
        "arrive" to CopyPair("主体入位", "body in place"),
        "climax" to CopyPair("正当时", "at its height"),
        "begin_close" to CopyPair("异象渐收", "waning"),
        "closing" to CopyPair("异象已收束", "passed"),
    )

    /** 键表：全键 →（语言标签 → 候选文案）；构建期一次性展开，查询期只读。 */
    private val TABLE: Map<String, Map<String, String>> = buildMap {
        TITLES.forEach { (prefix, title) ->
            SEGMENT_PHRASES.forEach { (segment, phrase) ->
                put(
                    "$prefix.$segment",
                    mapOf(
                        "zh" to "${title.zh} · ${phrase.zh}",
                        "en" to "${title.en} · ${phrase.en}",
                    ),
                )
            }
        }
    }

    /**
     * 解析文案键 → 展示句。
     *
     * @param textKey 关键帧文案键；null / 空白返空串。
     * @param localeTag 请求语言标签，缺省 `zh`；非法标签由选择器收口，本件回退键本身。
     * @return 展示句；未登记键原样回退键，不返空白。
     */
    fun resolve(textKey: String?, localeTag: String = "zh"): String {
        val key = textKey?.trim().orEmpty()
        if (key.isEmpty()) return ""
        return when (val result = LocaleMessageResolver.resolve(key, localeTag, TABLE)) {
            is LocaleMessageResolver.ResolveResult.Resolved -> result.message
            else -> key
        }
    }
}
