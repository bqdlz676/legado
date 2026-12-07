package io.legado.app.ui.tool.cpc

import android.content.Context
import io.legado.app.core.timeline.topic.TimelineKind
import io.legado.app.ui.card.HeroKind
import io.legado.app.ui.card.SourceLicense
import io.legado.app.ui.main.discover.HeroSource
import io.legado.app.ui.main.discover.HeroSourcePort

/**
 * 发现页党史卡片的真实资产端口实现。
 *
 * 读取 `assets/topics/cpc/` 快照（core 归一窗口 + 根据地 + 赤水阶段），
 * 装配单条 [HeroSource]；加载失败返空表，发现页回落既有空槽口径，不抛异常穿透。
 * 许可口径只回源资产登记的公开出版物与公开地理事实；原始文献版权状态待核，
 * 不在此端口宣称已获授权。
 */
class AssetCpcHeroSource(private val context: Context) : HeroSourcePort {

    override fun load(): List<HeroSource> {
        val data = runCatching { CpcTopicData.load(context) }.getOrNull() ?: return emptyList()
        val events = data.entryPoint.window().all()
            .filter { it.kind == TimelineKind.EVENT }
            .take(4)
            .map { it.title }
        val bases = data.areas.take(4).map { it.name }
        val tracks = data.phases.take(4).map { it.name }
        val license = SourceLicense(
            sourceName = "公开出版物汇编（《中国共产党历史》第一卷，中共党史出版社）；坐标为公开地理事实",
            licenseType = "史实事实不受著作权保护；原始文献版权待核",
            licenseUrl = null,
            cacheableOffline = false,
        )
        return listOf(
            HeroSource(
                kind = HeroKind.Cpc,
                title = "党史",
                subtitle = "大事年表 · 根据地 · 长征 · 赤水",
                yearStart = "1921",
                yearEnd = "2021",
                events = events,
                works = null,
                concepts = bases,
                tracks = tracks,
                license = license,
            ),
        )
    }
}
