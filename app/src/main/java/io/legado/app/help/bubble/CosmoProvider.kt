package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor

/**
 * 切片-27 缺口 27-8 · 国学宇宙观词条 Provider（节气 / 月令 / 干支 / 星宿 / 五行）。
 *
 * 职责边界：只做「白名单整词命中 → 组装 [BubbleContent]」；识别口径 / 最长匹配 / 单字闸门归
 * [CosmoTermRecognizer]，本类不另写词表。命中气泡挂一个 [Action.OpenArtifact]：
 * `artifactId = cosmo:<类别>:<整词>`，`type` = [CosmoCategory.cosmoType]；道相跳转复用既有
 * 分发层道相分支，不新增冻结五子类 Action 子类。纯 JVM，异常由 Resolver `safe` 兜底收口。
 */
object CosmoProvider : BubbleProvider {

    override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? =
        CosmoTermRecognizer.matchAt(paragraph, pos)?.let { content(it) }

    override fun matchWord(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? =
        hitAt(paragraph, pos, anchor)

    override fun query(token: String, anchor: ContextAnchor): BubbleContent? =
        CosmoTermRecognizer.recognize(token)?.let { content(it) }

    private fun content(hit: CosmoHit): BubbleContent {
        val category = hit.category
        // 干支沿用既有 GANZHI 气泡类；其余四类归普通多字词 WORD（与 ArtifactCategory.fallbackKind 口径一致）。
        val kind = if (category == CosmoCategory.GANZHI) BubbleKind.GANZHI else BubbleKind.WORD
        val action = Action.OpenArtifact(
            artifactId = "cosmo:${category.label}:${hit.token}",
            type = category.cosmoType,
        )
        return BubbleContent(
            kind = kind,
            token = hit.token,
            phonetic = null,
            headline = "${hit.token} · ${category.label}",
            body = bodyText(category),
            detail = detailText(hit),
            actions = listOf(action),
            candidates = emptyList(),
            source = sourceText(category),
        )
    }

    private fun bodyText(category: CosmoCategory): String = when (category) {
        CosmoCategory.JIEQI -> "二十四节气之一；太阳视黄经每 15° 一气，四立二分二至为纲。"
        CosmoCategory.YUELING -> "《礼记·月令》十二月次名，配当月星象、帝神、音律与物候全谱。"
        CosmoCategory.GANZHI -> "六十甲子之一，天干地支相配；六十年一循环，单靠干支不定年。"
        CosmoCategory.XIUXIU -> "二十八宿之一，分属苍龙 / 玄武 / 白虎 / 朱雀七宿，对应地上分野。"
        CosmoCategory.WUXING -> "五行多字词（总称 / 洪范德行 / 月令盛德短语）；五行单字不在此列。"
    }

    private fun detailText(hit: CosmoHit): String = when (hit.category) {
        CosmoCategory.JIEQI -> "${hit.token}：点「观」进道相节气盘，定位当气与当月消息卦。"
        CosmoCategory.YUELING -> "${hit.token}：点「观」进道相月令全谱，看当月星象 / 帝神 / 音律 / 物候。"
        CosmoCategory.GANZHI -> "${hit.token}：干支为弱锚定，需结合年号 / 王公纪年才能定到具体年份。"
        CosmoCategory.XIUXIU -> "${hit.token}：点「观」进天相星空定位该宿，地球对应州域脉冲联动。"
        CosmoCategory.WUXING -> "${hit.token}：点「观」进道相五方锚点，看当令五行与季节段。"
    }

    private fun sourceText(category: CosmoCategory): String = when (category) {
        CosmoCategory.JIEQI -> "《淮南子·天文训》；Jieqi 定气锚表（切片-27 T2）"
        CosmoCategory.YUELING -> "《礼记·月令》十二月段；Yueling 全谱表（切片-27 T4）"
        CosmoCategory.GANZHI -> "干支纪法（Chronology 天文纪年公式）"
        CosmoCategory.XIUXIU -> "《史记·天官书》；asterisms.csv 星官表"
        CosmoCategory.WUXING -> "《尚书·洪范》；Wuxing 德行表（切片-27 T6）"
    }
}
