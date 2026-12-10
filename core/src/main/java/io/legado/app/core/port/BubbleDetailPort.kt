package io.legado.app.core.port

import io.legado.app.core.bubble.Appearance2
import io.legado.app.core.bubble.BubbleExtras2

/**
 * FU-267 气泡详情端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：气泡详情半屏要把 FU-103 补全结论（同场人物 / 常见词前缀 / 首末次出场）
 * 转成三栏展示文案；若各视图件自行拼文案，字段缺失时容易留白或塞空串，用户看不出「无数据」
 * 还是「未加载」。本端口把 [BubbleExtras2] → 三栏展示视图抽象出去：任一槽位缺数据必须显式
 * 落 [BUBBLE_DETAIL_NONE]，不留白、不塞空串；生产实现桥既有半屏组件，测试落内存假件。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做文案出口，禁重写补全内核，R3）：
 *  - `core/src/main/java/io/legado/app/core/bubble/BubbleExtras2.kt:141`
 *    `data class BubbleExtras2(sameScenePartners, commonPrefixes, first, last)` ——
 *    FU-103 补全结论；`:128` `data class Appearance2(chapterIndex, lineIndex)` 出场定位。
 *  - `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:319-320`
 *    `ComponentVisualState.EMPTY -> InkEmptyState(message = "暂无相关内容")` —— 既有空态兜底。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:337`
 *    `onClick = { onAction(action) }` —— 气泡 chip 动作回调入口。
 *
 * 分工边界（R5 查重留痕）：`BubbleRoutePort`（FU-104）管命中后的落点三选一，不拼详情文案；
 * `BubbleRenderPort` 管气泡 chip 渲染；本端口只补「详情三栏文案 + 缺失兜底」，不做路由、不绘
 * chip。同域既有补全内核 `computeBubbleExtras2` 不改其签名，本件只消费其结论。
 *
 * 口径：
 *  - 三槽位：[BubbleDetailView.partnersText] 同场人物、[BubbleDetailView.prefixesText]
 *    常见词前缀、[BubbleDetailView.appearanceText] 首末次出场；任一槽位清单为空 / 定位为
 *    null，文案落 [BUBBLE_DETAIL_NONE]。
 *  - 出场定位文案只做「第 N 章第 M 行」的只读格式化，不换算章序口径；章序口径归 FU-103。
 *
 * 边界：坏入参不抛异常穿透；空白条目在归并时剔除，不进展示清单。
 * 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface BubbleDetailPort {

    /**
     * 把 FU-103 补全结论转成三栏详情视图。
     *
     * @param extras 气泡补全结论；各槽位缺失时对应文案落 [BUBBLE_DETAIL_NONE]。
     * @return 三栏展示视图；字段恒非空串，缺失显式标 [BUBBLE_DETAIL_NONE]。
     */
    fun present(extras: BubbleExtras2): BubbleDetailView
}

/** 缺失兜底文案：任何槽位无数据时显式显示，禁止留白。 */
const val BUBBLE_DETAIL_NONE: String = "暂无"

/**
 * 气泡详情三栏视图（不可变纯数据，不携平台句柄）。
 *
 * @param partnersText 同场人物栏文案；空清单为 [BUBBLE_DETAIL_NONE]。
 * @param prefixesText 常见词前缀栏文案；空清单为 [BUBBLE_DETAIL_NONE]。
 * @param appearanceText 首末次出场栏文案；两端定位均为 null 时为 [BUBBLE_DETAIL_NONE]。
 */
data class BubbleDetailView(
    val partnersText: String,
    val prefixesText: String,
    val appearanceText: String,
)

/**
 * 详情文案格式化纯规则（core 纯 JVM，无 IO / 无时区换算）。供端口假件与适配器共用口径。
 */
object BubbleDetailFormat {

    /** 清单 → 顿号拼接；去空白条目；空清单返回 [BUBBLE_DETAIL_NONE]。 */
    fun joinOrNone(items: List<String>): String {
        val cleaned = items.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return BUBBLE_DETAIL_NONE
        return cleaned.joinToString("、")
    }

    /**
     * 出场定位 → 文案；首末均 null 返回 [BUBBLE_DETAIL_NONE]。
     * 单次出场（首末同处）只出一条定位；两端齐全不同处出「首出 … · 末出 …」。
     */
    fun appearanceText(first: Appearance2?, last: Appearance2?): String {
        if (first == null && last == null) return BUBBLE_DETAIL_NONE
        val firstText = first?.let { locateText(it) }
        val lastText = last?.let { locateText(it) }
        if (firstText != null && lastText != null) {
            if (first == last) return firstText
            return "首出 $firstText · 末出 $lastText"
        }
        return firstText ?: lastText ?: BUBBLE_DETAIL_NONE
    }

    /** 单处定位文案：第 {chapterIndex} 章第 {lineIndex} 行；章序口径不换算，原样带出。 */
    private fun locateText(appearance: Appearance2): String =
        "第${appearance.chapterIndex}章第${appearance.lineIndex}行"

    /** 完整三栏格式化入口。 */
    fun format(extras: BubbleExtras2): BubbleDetailView = BubbleDetailView(
        partnersText = joinOrNone(extras.sameScenePartners),
        prefixesText = joinOrNone(extras.commonPrefixes),
        appearanceText = appearanceText(extras.first, extras.last),
    )
}
