package io.legado.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 长按选词菜单分区配置验收：默认 bar/more 次序固定；JSON 往返保序；未知 / 重复键归一；
 * 新增高亮项进 more 不搬动已保存动作；全文朗读起读项迁移不改变既有排布。
 */
class TextSelectMenuConfigTest {

    @Test
    fun defaultMatchesCurrentMenuOrder() {
        val config = TextSelectMenuConfig.default()

        assertEquals(
            listOf("replace", "copy", "bookmark", "highlight", "aloud", "aloudFromHere"),
            config.bar
        )
        assertEquals(
            listOf("dict", "search", "browser", "share", "processText"),
            config.more
        )
    }

    @Test
    fun jsonRoundTripPreservesOrder() {
        val config = TextSelectMenuConfig(
            listOf("copy", "processText"),
            listOf("share", "dict")
        )

        assertEquals(config, TextSelectMenuConfig.fromJson(config.toJson()))
    }

    @Test
    fun malformedJsonReturnsDefault() {
        assertEquals(TextSelectMenuConfig.default(), TextSelectMenuConfig.fromJson("{not json"))
    }

    @Test
    fun normalizedDropsUnknownAndDuplicateKeys() {
        val config = TextSelectMenuConfig(
            listOf("copy", "unknown", "copy"),
            listOf("share", "copy")
        ).normalized()

        assertEquals(listOf("copy"), config.bar)
        assertFalse("unknown" in config.bar || "unknown" in config.more)
        assertEquals(1, (config.bar + config.more).count { it == "copy" })
        assertEquals(TextSelectMenuConfig.ALL_KEYS.toSet(), (config.bar + config.more).toSet())
    }

    @Test
    fun normalizedAddsNewHighlightToMoreWithoutMovingSavedActions() {
        val config = TextSelectMenuConfig(
            bar = listOf("copy", "dict"),
            more = listOf("share", "search", "browser", "replace", "bookmark", "aloud", "processText")
        ).normalized()

        assertEquals(listOf("copy", "dict"), config.bar)
        assertEquals(listOf("highlight", "aloudFromHere"), config.more.takeLast(2))
    }

    @Test
    fun savedMenuAddsReadFromHereWithoutMovingExistingActions() {
        val original = TextSelectMenuConfig(listOf("aloud", "copy"),
            listOf("highlight", "bookmark", "replace", "dict", "search", "browser", "share", "processText"))
        val migrated = TextSelectMenuConfig.fromJson(original.toJson()).normalized()
        assertEquals(original.bar, migrated.bar)
        assertEquals(original.more + "aloudFromHere", migrated.more)
        assertEquals(migrated, TextSelectMenuConfig.fromJson(migrated.toJson()).normalized())
    }

    @Test
    fun expandedPreferenceMigrationKeepsEveryActionInBar() {
        val config = TextSelectMenuConfig.migrateFrom(true)

        assertEquals(TextSelectMenuConfig.ALL_KEYS, config.bar)
        assertEquals(emptyList<String>(), config.more)
    }

    @Test
    fun partitionMovesProcessTextActionsAsAGroup() {
        val builtIn = mapOf(
            "copy" to "copy item",
            "share" to "share item"
        )
        val processText = listOf("translate app", "dictionary app")
        val allItems = listOf("copy item", "share item") + processText + "future item"
        val config = TextSelectMenuConfig(
            bar = listOf("copy", "processText"),
            more = listOf("share")
        )

        val partition = config.partitionItems(builtIn, processText, allItems)

        assertEquals(listOf("copy item", "translate app", "dictionary app"), partition.bar)
        assertEquals(listOf("share item", "future item"), partition.more)
    }
}
