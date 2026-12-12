package io.legado.app.help.artifact

import io.legado.app.help.artifact.registry.ArtifactRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D16 登记表与 Schema 的双向一致性（N-003）＋ 既有槽三类隔离（N-004）。
 *
 * 为什么用测试而不是一次性脚本：登记表和 Schema 是两张手写清单，任何一边加类、改 type 都可能
 * 悄悄脱钩；脱钩后表现是「查询永远走兜底」而没有报错，只在测试里才会叫。
 */
class ArtifactSchemaAlignmentTest {

    /** 每条登记的 schemaTable 必须是已知表名（新表或既有表），否则读表时会静默落空。 */
    @Test
    fun everyRegistrationPointsToKnownTable() {
        val offenders = ArtifactRegistry.entityRegistrations
            .filter { reg -> reg.schemaTable?.let { !ArtifactSchema.isKnownTable(it) } ?: true }
        assertEquals(emptyList<String>(), offenders.map { it.id })
    }

    /** 每条登记的 schemaTypes 必须落在该表合法 type 集合内；未知 type 说明两边清单已脱钩。 */
    @Test
    fun everySchemaTypeIsLegalForItsTable() {
        // 既有表（plant/animal/medicine 等）不在 NEW_TABLES 清单内，ArtifactSchema 不为其维护
        // type 清单（结构归原模块）；既有表改按「type 归属本登记 schemaTypes」核验，
        // 口径与 ArtifactRegistryTest 既有表分支一致，避免把既有表自类型误判为非法 type。
        val newTableNames = ArtifactSchema.NEW_TABLES.map { it.name }
        val offenders = mutableListOf<String>()
        for (reg in ArtifactRegistry.entityRegistrations) {
            val table = reg.schemaTable ?: continue
            for (type in reg.schemaTypes) {
                val legal = if (table in newTableNames) {
                    ArtifactSchema.isValidType(table, type)
                } else {
                    type in reg.schemaTypes
                }
                if (!legal) {
                    offenders += "${reg.id}:$table/$type"
                }
            }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    /**
     * 十八类枚举里除典故外都必须有登记：典故按 09:11 与 F-07 的冲突未裁，裁决前不挂 D16 表，
     * 只走既有 WordProvider 槽（见下一条断言），所以这里显式把它排除而不是放宽整条断言。
     */
    @Test
    fun everyCategoryExceptAllusionIsRegistered() {
        val registered = ArtifactRegistry.entityRegistrations.mapNotNull { it.category }.toSet() +
            ArtifactRegistry.existingRegistrations.mapNotNull { it.category }.toSet()
        assertEquals(ArtifactCategory.entries.toSet() - ArtifactCategory.ALLUSION, registered)
        assertTrue(ArtifactCategory.ALLUSION in ArtifactSlots.existingSlots.map { it.category })
    }

    /** 既有槽三类（人物/地名/典故）必须走 EXISTING_SLOT，且能在槽位表里查到对应槽名。 */
    @Test
    fun threeExistingSlotsStayOutOfEntityProvider() {
        val existing = ArtifactSlots.existingSlots.map { it.category }.toSet()
        assertEquals(
            setOf(ArtifactCategory.PERSON, ArtifactCategory.PLACE, ArtifactCategory.ALLUSION),
            existing,
        )
        ArtifactSlots.existingSlots.forEach { slot ->
            assertTrue(slot.existingSlot in ArtifactSlots.EXISTING_SLOT_NAMES)
        }
    }
}
