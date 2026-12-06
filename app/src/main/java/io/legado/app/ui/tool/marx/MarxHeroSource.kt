package io.legado.app.ui.tool.marx

import android.content.Context
import io.legado.app.core.timeline.topic.TimelineKind
import io.legado.app.ui.card.HeroKind
import io.legado.app.ui.card.SourceLicense
import io.legado.app.ui.main.discover.HeroSource
import io.legado.app.ui.main.discover.HeroSourcePort

/**
 * 发现页马克思卡片的真实资产端口实现。
 *
 * 读取 `assets/topics/marx/` schema v2 快照（core 归一窗口 + 概念表 + 行迹段），
 * 装配单条 [HeroSource]；加载失败返空表，发现页回落既有空槽口径，不抛异常穿透。
 * 许可口径只回源资产登记的公开来源分层：原著公版、DBpedia(CC BY-SA 3.0)、公开出版物汇编；
 * 中文译本版权状态待核，不在此端口宣称已获授权。
 */
class AssetMarxHeroSource(private val context: Context) : HeroSourcePort {

    override fun load(): List<HeroSource> {
        val data = runCatching { MarxTopicData.load(context) }.getOrNull() ?: return emptyList()
        val entries = data.entryPoint.window().all()
        val events = entries.filter { it.kind == TimelineKind.EVENT }.take(4).map { it.title }
        val works = entries.filter { it.kind == TimelineKind.WORK }.take(4).map { it.title }
        val concepts = data.concepts.take(4).map { it.label }
        val tracks = data.entryPoint.routeLine().segmentsOf("marx")
            .take(4)
            .map { listOfNotNull(it.fromPlace, it.toPlace).joinToString("→") }
        val license = SourceLicense(
            sourceName = "DBpedia(CC BY-SA 3.0) · 公开出版物汇编；MIA/Wikidata 未接入",
            licenseType = "原著版权届满；中文译本版权待核",
            licenseUrl = null,
            cacheableOffline = false,
        )
        return listOf(
            HeroSource(
                kind = HeroKind.Marx,
                title = "马克思",
                subtitle = "生平 · 著作 · 概念 · 行迹",
                yearStart = "1818",
                yearEnd = "1883",
                events = events,
                works = works,
                concepts = concepts,
                tracks = tracks,
                license = license,
            ),
        )
    }
}
