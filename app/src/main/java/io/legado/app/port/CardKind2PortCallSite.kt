package io.legado.app.port

/**
 * [CardKind2Port] 调用方改造点登记（FU-256）。
 *
 * 〔口径〕本件登记十二件业务卡将来把直连视觉卡换成认 [CardKind2Port] 接口的
 * 调用点；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：
 * 改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rn "fun BattleCard(\|fun BookCard(\|fun CategoryCard(\|fun ClassicCard(\|fun EmptyStateCard(\|fun EntityRowCard(\|fun PersonPopCard(\|fun SearchResultCard(\|fun SettingRowCard(\|fun ShareCard(\|fun TopicCard(\|fun TopicHeroCard(" app/src/main --include=*.kt`，
 * 命中 `ui/card/` 十二件视觉卡自身；条目路径相对仓库根，行号为签名命中行。
 */
object CardKind2PortCallSite {

    /** 既有十二件业务卡待改造调用点清单（12 处）。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/ui/card/BattleCard.kt:109 fun BattleCard(",
        "app/src/main/java/io/legado/app/ui/card/BookCard.kt:67 fun BookCard(",
        "app/src/main/java/io/legado/app/ui/card/CategoryCard.kt:52 fun CategoryCard(",
        "app/src/main/java/io/legado/app/ui/card/ClassicCard.kt:64 fun ClassicCard(",
        "app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:81 fun EmptyStateCard(",
        "app/src/main/java/io/legado/app/ui/card/EntityRowCard.kt:45 fun EntityRowCard(",
        "app/src/main/java/io/legado/app/ui/card/PersonPopCard.kt:37 fun PersonPopCard(",
        "app/src/main/java/io/legado/app/ui/card/SearchResultCard.kt:69 fun SearchResultCard(",
        "app/src/main/java/io/legado/app/ui/card/SettingRowCard.kt:62 fun SettingRowCard(",
        "app/src/main/java/io/legado/app/ui/card/ShareCard.kt:93 fun ShareCard(",
        "app/src/main/java/io/legado/app/ui/card/TopicCard.kt:67 fun TopicCard(",
        "app/src/main/java/io/legado/app/ui/card/TopicMarxCard.kt:127 fun TopicHeroCard(",
    )
}
