package io.legado.app.port

/**
 * [io.legado.app.core.port.BubbleDetailPort] 调用方改造点登记（FU-267）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类名；详情三栏只经端口
 * 取文案，任一槽位缺失显式落 "暂无"，不留白、不塞空串。
 *
 * 清单来源：2026-12-05 基线 `grep -n "BubbleExtras2\\|InkEmptyState\\|onAction"
 * core/src/main/java/io/legado/app/core/bubble
 * app/src/main/java/io/legado/app/ui/components
 * app/src/main/java/io/legado/app/ui/book/read/ink --include=*.kt`；条目路径相对仓库根。
 */
object BubbleDetailPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "core/src/main/java/io/legado/app/core/bubble/BubbleExtras2.kt:141",
            consumes = "io.legado.app.core.port.BubbleDetailPort",
            legacyConcrete = "BubbleExtras2(sameScenePartners, commonPrefixes, first, last)",
            note = "补全结论经端口转三栏文案；清单为空 / 定位 null 对应栏落 \"暂无\"。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:319",
            consumes = "io.legado.app.core.port.BubbleDetailPort",
            legacyConcrete = "ComponentVisualState.EMPTY -> InkEmptyState(\"暂无相关内容\")",
            note = "既有整页通用空态；三栏分槽渲染槽无先例，接线前 slotsWired=false（TODO(R3)）。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:337",
            consumes = "io.legado.app.core.port.BubbleDetailPort",
            legacyConcrete = "onAction(action) chip 动作回调",
            note = "气泡 chip 进详情后，三栏文案改由端口产出；不在 chip 渲染件内拼文案。",
        ),
    )
}
