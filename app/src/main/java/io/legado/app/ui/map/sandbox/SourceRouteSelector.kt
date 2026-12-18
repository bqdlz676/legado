package io.legado.app.ui.map.sandbox

import io.legado.app.ui.map.MapShellEntry

/**
 * 恒在「回原文」控件的路由选择（MAP-ENTER-01 F4；纯 JVM，零 Android / Compose 依赖，可直接单测）。
 *
 * 选择次序：
 *  1. 选中地点卡非空 → 取卡内 placeId / sourceChapter / sourceQuote，与地点卡内回原文按钮同一载荷；
 *  2. 卡片为空但场景有地点 → 取场景首处地点作为场景默认锚点（未选中时回原文落到场景入口地点）；
 *  3. 场景也为空（战役地形 / 场景缺件兜底）→ placeId 回落 bookKey，章节 / 引文为 null。
 *
 * 为什么 placeId 兜底用 bookKey：[MapShellEntry.SourceReturnRoute.placeId] 为非空 String；
 * 无地点锚点时回跳阅读页只能带回书名分量，章节 / 引文留 null，由阅读侧按书入口落点。
 */
object SourceRouteSelector {

    fun resolve(
        card: LiteraturePlaceCard?,
        scene: LiteratureScene?,
        bookKey: String,
    ): MapShellEntry.SourceReturnRoute {
        card?.let { selected ->
            return MapShellEntry.SourceReturnRoute(
                placeId = selected.placeId,
                sourceChapter = selected.sourceChapter,
                sourceQuote = selected.sourceQuote,
            )
        }
        scene?.places?.firstOrNull()?.let { anchor ->
            return MapShellEntry.SourceReturnRoute(
                placeId = anchor.id,
                sourceChapter = anchor.sourceChapter,
                sourceQuote = anchor.sourceQuote,
            )
        }
        return MapShellEntry.SourceReturnRoute(
            placeId = bookKey,
            sourceChapter = null,
            sourceQuote = null,
        )
    }
}
