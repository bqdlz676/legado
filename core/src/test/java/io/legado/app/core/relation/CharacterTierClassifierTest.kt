package io.legado.app.core.relation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D15 分层判定单测：T1 分层阈值（严格大于边界）、T2 路人剔除与清单档、T3 计数口径、
 * T4 空书兜底；断言只断 [CharacterTier] 与展示串，不依赖平台类型。
 */
class CharacterTierClassifierTest {

    @Test
    fun `命中3次及以内判路人不进关系图`() {
        assertEquals(CharacterTier.PASSERBY, CharacterTierClassifier.classify(3, 3, 10))
        assertEquals(CharacterTier.PASSERBY, CharacterTierClassifier.classify(1, 1, 10))
        assertEquals(CharacterTier.PASSERBY, CharacterTierClassifier.classify(0, 0, 10))
    }

    @Test
    fun `覆盖大于30%判主角`() {
        // 4/10 = 0.40 > 0.30
        assertEquals(
            CharacterTier.PROTAGONIST,
            CharacterTierClassifier.classify(rawCount = 12, coveredChapters = 4, totalChapters = 10),
        )
    }

    @Test
    fun `覆盖恰好30%不升主角仍落配角档`() {
        // 3/10 = 0.30，严格大于不成立；>0.10 落重要配角。
        assertEquals(
            CharacterTier.SUPPORTING,
            CharacterTierClassifier.classify(rawCount = 8, coveredChapters = 3, totalChapters = 10),
        )
    }

    @Test
    fun `覆盖大于10%判重要配角`() {
        // 2/10 = 0.20，非主角，落重要配角。
        assertEquals(
            CharacterTier.SUPPORTING,
            CharacterTierClassifier.classify(rawCount = 6, coveredChapters = 2, totalChapters = 10),
        )
    }

    @Test
    fun `覆盖恰好10%不升配角落清单档`() {
        // 1/10 = 0.10，严格大于不成立；命中 >3 但覆盖未过线，落清单档。
        assertEquals(
            CharacterTier.ROSTER_ONLY,
            CharacterTierClassifier.classify(rawCount = 5, coveredChapters = 1, totalChapters = 10),
        )
    }

    @Test
    fun `命中大于3但覆盖低于10%落清单档`() {
        assertEquals(
            CharacterTier.ROSTER_ONLY,
            CharacterTierClassifier.classify(rawCount = 4, coveredChapters = 0, totalChapters = 10),
        )
    }

    @Test
    fun `空书章节总数为零不产生假层级`() {
        assertEquals(
            CharacterTier.ROSTER_ONLY,
            CharacterTierClassifier.classify(rawCount = 20, coveredChapters = 5, totalChapters = 0),
        )
    }

    @Test
    fun `负计数钳零按路人处理`() {
        assertEquals(
            CharacterTier.PASSERBY,
            CharacterTierClassifier.classify(rawCount = -4, coveredChapters = -2, totalChapters = 10),
        )
    }

    @Test
    fun `分层展示串与档位一一对应`() {
        assertEquals("主角", CharacterTierClassifier.displayLabel(CharacterTier.PROTAGONIST))
        assertEquals("重要配角", CharacterTierClassifier.displayLabel(CharacterTier.SUPPORTING))
        assertEquals("路人", CharacterTierClassifier.displayLabel(CharacterTier.PASSERBY))
        assertEquals("清单", CharacterTierClassifier.displayLabel(CharacterTier.ROSTER_ONLY))
    }
}
