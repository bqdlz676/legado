package io.legado.app.port

/**
 * [EmptyHostPort] 调用方改造点登记（FU-205）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连空态视觉件换成认 [EmptyHostPort]
 * 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：
 * 改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rn "InkEmptyState(\|EmptyStateCard("
 * app/src/main --include=*.kt`，命中既有空态视觉件自身；条目路径相对仓库根，
 * 行号为既有件签名 / 槽位命中行。
 */
object EmptyHostPortCallSite {

    /** 既有空态视觉件待改造调用点清单（2 处）。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/ui/components/InkEmptyState.kt:34 fun InkEmptyState(message, modifier, offline, state, compact, actionLabel, onAction)",
        "app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:81 fun EmptyStateCard(kind, onAction, state, modifier)",
    )
}
