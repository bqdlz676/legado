package io.legado.app.port

/**
 * [TimelinePort] 调用方改造点登记（FU-206）。
 *
 * 〔口径〕本件登记 D18 / D19 两路时间面将来把直连轴件换成认 [TimelinePort]
 * 接口的调用点；两路共用同一 Host 快照，禁各写一套轴。R3 约束：本单不改既有文件
 * 调用行，改造由后续接线单逐点落实。验收口径（R4）：改造后调用方目录 grep 不到
 * 实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rn "InkTimeline(\|InkTimelineView("
 * app/src/main --include=*.kt`，命中既有 Compose 轴件与 View 轴件自身；
 * 条目路径相对仓库根，行号为既有件签名命中行。
 */
object TimelinePortCallSite {

    /** 既有时间轴件待改造调用点清单（2 处，D18 / D19 共用本端口）。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/ui/components/Timeline.kt:112 fun InkTimeline(",
        "app/src/main/java/io/legado/app/ui/widget/InkTimelineView.kt:22 class InkTimelineView @JvmOverloads constructor(",
    )
}
