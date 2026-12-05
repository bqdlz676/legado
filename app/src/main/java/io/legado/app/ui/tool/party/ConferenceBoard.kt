package io.legado.app.ui.tool.party

/**
 * D19 · 关键会议全景（清单 D19 ④：横排比较卡片 = 地点 / 年份 / 人数 / 决议 / 意义 + 出处）。
 *
 * 待裁登记：行内称「七大会议」而括号列名八项，计数与名单数量不符（路线 §2.3），本层不代为
 * 合并或删减；卡片名单以数据层为准。缺人数 / 决议等字段回落「待核」，不假填占位数（路线 §7.4）。
 */
object ConferenceBoard {

    const val PENDING = "待核"

    data class Bundle(
        val conferences: List<Conference>,
        val rejected: Int,
    )

    fun parse(rawConferences: List<Any?>): Bundle {
        val conferences = mutableListOf<Conference>()
        var rejected = 0
        rawConferences.forEach { raw ->
            val conf = Conference.fromMap(raw as? Map<String, Any?> ?: return@forEach)
            if (conf == null) rejected++ else conferences.add(conf)
        }
        return Bundle(conferences, rejected)
    }

    /** 可选字段展示兜底：空白回落「待核」，供卡片槽位统一取用。 */
    fun orPending(value: String?): String =
        value?.takeIf { it.isNotBlank() } ?: PENDING
}
