package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontfallback.Coverage
import io.legado.app.core.host.fontfallback.FontChain
import io.legado.app.core.host.fontfallback.FontEvent
import io.legado.app.core.host.fontfallback.FontFallbackHost
import io.legado.app.core.host.fontfallback.FontMark
import io.legado.app.core.host.fontfallback.FontStage
import io.legado.app.core.host.fontfallback.FontFallbackStats
import io.legado.app.core.host.fontfallback.ResolveResult
import io.legado.app.core.host.fontfallback.ResolveState

/**
 * 字体缺字回退 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把回退链注册 / 码位裁决 / 注销翻译成 core [FontFallbackHost] 事件；主字体 → 回退链下探、
 * 缺字 tofu 判定、链上限截断、循环引用去环、区间合并二分查找收口在 core。
 *
 * 口径：覆盖区间由 [Coverage.merge] 合并升序；裁决未知家族不崩，记 miss / rejected。
 */
class FontFallbackBridge(
    private val host: FontFallbackHost = FontFallbackHost(),
) {

    /** 注册一条回退链及其码位覆盖表；回退家族重复 / 成环由 core 去重。 */
    fun register(primary: String, fallbacks: List<String>, ranges: List<IntRange>): ResolveState =
        host.dispatch(
            FontEvent.Register(
                chain = FontChain(primary = primary, fallbacks = fallbacks),
                coverage = Coverage.merge(ranges),
            ),
        )

    /** 按家族名起始链，裁决某码位落在哪个字体；未命中返回 tofu 回执。 */
    fun resolve(family: String, codePoint: Int): ResolveResult? = host.let {
        it.dispatch(FontEvent.Resolve(family = family, codePoint = codePoint))
        it.lastResult
    }

    /** 注销一个家族及其覆盖表；未知家族记 rejected。 */
    fun unregister(family: String): ResolveState = host.dispatch(FontEvent.Unregister(family))

    /** 清空整个字体库。 */
    fun reset(): ResolveState = host.dispatch(FontEvent.Reset)

    /** 当前字体库快照只读视图。 */
    fun state(): ResolveState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): FontStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FontMark = host.lastMark

    /** 最近一次裁决回执；尚无裁决时为 null。 */
    fun lastResult(): ResolveResult? = host.lastResult

    /** 累计统计只读快照。 */
    fun stats(): FontFallbackStats = host.stats
}
