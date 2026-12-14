package io.legado.app.ui.rss.read

/**
 * RSS 阅读页正文字号档位（WebView `textZoom` 百分比）。
 *
 * 为什么收口在纯函数：档位表与步进钳制不引用 Android / Compose 类型，普通 JVM 单测可逐字断言；
 * 宿主只把当前档映射到 `WebSettings.textZoom`，不在阅读页另造字号业务或持久化配置。
 * 五档 100 / 110 / 120 / 130 / 140：100 为 WebView 池基线（WebViewPool 既有口径），
 * 每档 +10%，上限 140% 避免长正文行宽折行崩坏。
 */
internal val rssFontZoomSteps: List<Int> = listOf(100, 110, 120, 130, 140)

/** 归一化索引：任意现存档位精确命中；传入越界 / 缺失值回落到最近合法档。 */
internal fun rssFontZoomIndexOf(zoom: Int): Int {
    return rssFontZoomSteps.indices.minByOrNull {
        kotlin.math.abs(rssFontZoomSteps[it] - zoom)
    } ?: 0
}

/** 索引钳到合法区间后取档位百分比；索引越界不抛异常。 */
internal fun rssFontZoomAt(index: Int): Int =
    rssFontZoomSteps[index.coerceIn(rssFontZoomSteps.indices)]

/** 放大一档：已在上限则保持原索引（按钮置灰由壳层判断，此处只做钳制）。 */
internal fun rssFontZoomStepUp(index: Int): Int =
    (index + 1).coerceAtMost(rssFontZoomSteps.lastIndex)

/** 缩小一档：已在下限则保持原索引。 */
internal fun rssFontZoomStepDown(index: Int): Int =
    (index - 1).coerceAtLeast(0)
