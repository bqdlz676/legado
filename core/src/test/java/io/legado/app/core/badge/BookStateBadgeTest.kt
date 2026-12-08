package io.legado.app.core.badge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookStateBadge] 裁决与排布单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：新书本空选、全状态共存与优先级序、读完 / 弃读互斥抑制、
 * 未读更新 / 批注角位与配色、停读阈值内外、容量 0 与超候选数、进度越界、时刻倒流、
 * 角位冲突避让、10 万次批量确定性、文案键覆盖与兜底、不在书架、容量非法、
 * 进度满值推断读完、角位不足落选原因、在读角标。每条用例标注「改坏哪条规则会红」。
 */
class BookStateBadgeTest {

    private companion object {
        /** 固定当前时刻（epoch 毫秒）；本件不读系统时钟，测试侧写死。 */
        const val NOW: Long = 1_700_000_000_000L
        const val DAY: Long = 24L * 60L * 60L * 1000L
    }

    /** 构造一条默认合法快照；各用例按需覆盖字段。 */
    private fun snapshot(
        progress: Double = 0.0,
        hasUnreadUpdate: Boolean = false,
        finished: Boolean = false,
        abandoned: Boolean = false,
        inShelf: Boolean = true,
        hasAnnotation: Boolean = false,
        fileMissing: Boolean = false,
        lastOpenedAt: Long? = null,
    ) = BookStateSnapshot(
        progress = progress,
        hasUnreadUpdate = hasUnreadUpdate,
        finished = finished,
        abandoned = abandoned,
        inShelf = inShelf,
        hasAnnotation = hasAnnotation,
        fileMissing = fileMissing,
        lastOpenedAt = lastOpenedAt,
    )

    /** 取 Ready 分支；非该态直接红，避免空断言。 */
    private fun ready(result: BadgeResult): BadgeResult.Ready {
        assertTrue(result is BadgeResult.Ready)
        return result as BadgeResult.Ready
    }

    /** 入选类型码列表，便于逐序断言。 */
    private fun selectedTypes(result: BadgeResult.Ready): List<BadgeType> =
        result.selected.map { it.type }

    /** 按类型取入选角标；取不到直接红。 */
    private fun badgeOf(result: BadgeResult.Ready, type: BadgeType): BookBadge {
        val hit = result.selected.firstOrNull { it.type == type }
        assertTrue("入选列表缺 $type", hit != null)
        return hit!!
    }

    // ---- 主路径 ----

    /** 新书（无任何状态）：Ready 且入选 / 落选均为空；改坏空态兜底会红。 */
    @Test
    fun newBook_emptySelection() {
        val result = ready(BookStateBadge.adjudicate(snapshot(), NOW))
        assertTrue(result.selected.isEmpty())
        assertTrue(result.dropped.isEmpty())
        assertTrue(result.fallbackTextKeys.isEmpty())
    }

    /** 在读：进度开区间 (0,1) 出 READING，偏好右下，石青，文案键 badge.reading。 */
    @Test
    fun reading_whenProgressMidRange() {
        val result = ready(BookStateBadge.adjudicate(snapshot(progress = 0.5), NOW))
        val badge = badgeOf(result, BadgeType.READING)
        assertEquals(BadgeCorner.BOTTOM_RIGHT, badge.corner)
        assertEquals(BadgeTone.STONE_BLUE, badge.tone)
        assertEquals("badge.reading", badge.textKey)
        assertEquals("在读", badge.resolvedText)
    }

    /** 全状态同时成立：异常 / 弃读 / 更新 / 批注入选，读完 / 停读 / 在读被互斥抑制留痕；
     *  入选按优先级降序：缺失 100 → 弃读 90 → 更新 70 → 批注 60。 */
    @Test
    fun allStates_coexistAndOrdered() {
        val state = snapshot(
            progress = 0.5,
            hasUnreadUpdate = true,
            finished = true,
            abandoned = true,
            hasAnnotation = true,
            fileMissing = true,
            lastOpenedAt = NOW - 60 * DAY,
        )
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        assertEquals(
            listOf(
                BadgeType.FILE_MISSING,
                BadgeType.ABANDONED,
                BadgeType.UNREAD_UPDATE,
                BadgeType.ANNOTATION,
            ),
            selectedTypes(result),
        )
        val suppressed = result.dropped.filter { it.reason == BadgeDropReason.MUTUAL_EXCLUSION }
        assertEquals(
            setOf(BadgeType.FINISHED, BadgeType.STALE, BadgeType.READING),
            suppressed.map { it.type }.toSet(),
        )
    }

    /** 已读完：FINISHED 入选；STALE 被互斥抑制留痕；READING 因进度满值不成立、不留痕。 */
    @Test
    fun finished_suppressesStale() {
        val state = snapshot(
            progress = 1.0,
            finished = true,
            hasAnnotation = true,
            lastOpenedAt = NOW - 60 * DAY,
        )
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        assertEquals(listOf(BadgeType.FINISHED, BadgeType.ANNOTATION), selectedTypes(result))
        val staleDrop = result.dropped.firstOrNull { it.type == BadgeType.STALE }
        assertTrue(staleDrop != null)
        assertEquals(BadgeDropReason.MUTUAL_EXCLUSION, staleDrop!!.reason)
        assertFalse(result.dropped.any { it.type == BadgeType.READING })
    }

    /** 弃读：ABANDONED 入选；FINISHED / STALE / READING 三项互斥抑制留痕。 */
    @Test
    fun abandoned_suppressesReadingStaleAndFinished() {
        val state = snapshot(
            progress = 0.5,
            finished = true,
            abandoned = true,
            lastOpenedAt = NOW - 60 * DAY,
        )
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        assertEquals(listOf(BadgeType.ABANDONED), selectedTypes(result))
        assertEquals(
            setOf(BadgeType.FINISHED, BadgeType.STALE, BadgeType.READING),
            result.dropped.map { it.type }.toSet(),
        )
    }

    /** 有未读更新：UNREAD_UPDATE 偏好右上，落文金，文案键 badge.unread_update。 */
    @Test
    fun unreadUpdate_cornerTopRightGold() {
        val result = ready(BookStateBadge.adjudicate(snapshot(hasUnreadUpdate = true), NOW))
        val badge = badgeOf(result, BadgeType.UNREAD_UPDATE)
        assertEquals(BadgeCorner.TOP_RIGHT, badge.corner)
        assertEquals(BadgeTone.GOLD, badge.tone)
        assertEquals("badge.unread_update", badge.textKey)
    }

    /** 有批注：ANNOTATION 偏好左下，石青，文案键 badge.annotation。 */
    @Test
    fun annotation_cornerBottomLeftStoneBlue() {
        val result = ready(BookStateBadge.adjudicate(snapshot(hasAnnotation = true), NOW))
        val badge = badgeOf(result, BadgeType.ANNOTATION)
        assertEquals(BadgeCorner.BOTTOM_LEFT, badge.corner)
        assertEquals(BadgeTone.STONE_BLUE, badge.tone)
        assertEquals("badge.annotation", badge.textKey)
    }

    /** 停读超过阈值：STALE 入选，细节带天数；31 天口径改坏阈值会红。 */
    @Test
    fun staleBeyondThreshold_shownWithDays() {
        val state = snapshot(progress = 0.2, lastOpenedAt = NOW - 31 * DAY)
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        val badge = badgeOf(result, BadgeType.STALE)
        assertEquals("31 天", badge.detail)
        assertEquals(BadgeCorner.BOTTOM_LEFT, badge.corner)
    }

    /** 停读未达阈值：不出 STALE；29 天仍在读态。 */
    @Test
    fun staleWithinThreshold_notShown() {
        val state = snapshot(progress = 0.2, lastOpenedAt = NOW - 29 * DAY)
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        assertFalse(result.selected.any { it.type == BadgeType.STALE })
        assertTrue(result.selected.any { it.type == BadgeType.READING })
    }

    /** 进度满值但 finished 标记缺失：按读完推断出 FINISHED（包含关系口径）。 */
    @Test
    fun progressOne_inferredFinished() {
        val result = ready(BookStateBadge.adjudicate(snapshot(progress = 1.0, finished = false), NOW))
        assertEquals(listOf(BadgeType.FINISHED), selectedTypes(result))
    }

    // ---- 容量与角位 ----

    /** 容量为 0：合格候选全部落选，原因 CAPACITY_EXCEEDED，入选为空。 */
    @Test
    fun capacityZero_allDroppedExceeded() {
        val state = snapshot(hasUnreadUpdate = true, hasAnnotation = true, fileMissing = true)
        val capacity = BadgeCapacity(maxCount = 0, corners = BadgeCorner.values().toList())
        val result = ready(BookStateBadge.adjudicate(state, NOW, capacity))
        assertTrue(result.selected.isEmpty())
        assertEquals(3, result.dropped.size)
        assertTrue(result.dropped.all { it.reason == BadgeDropReason.CAPACITY_EXCEEDED })
    }

    /** 容量大于候选数：全部入选，无落选留痕。 */
    @Test
    fun capacityLargerThanCandidates_allSelected() {
        val state = snapshot(hasUnreadUpdate = true, hasAnnotation = true)
        val capacity = BadgeCapacity(maxCount = 9, corners = BadgeCorner.values().toList())
        val result = ready(BookStateBadge.adjudicate(state, NOW, capacity))
        assertEquals(2, result.selected.size)
        assertTrue(result.dropped.isEmpty())
    }

    /** 角位冲突：弃读与更新都偏好右上；高优先级先占右上，更新避让到下一空位并标 displaced。 */
    @Test
    fun cornerConflict_secondBadgeDisplaced() {
        val state = snapshot(abandoned = true, hasUnreadUpdate = true)
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        val abandoned = badgeOf(result, BadgeType.ABANDONED)
        val update = badgeOf(result, BadgeType.UNREAD_UPDATE)
        assertEquals(BadgeCorner.TOP_RIGHT, abandoned.corner)
        assertFalse(abandoned.displaced)
        assertEquals(BadgeCorner.TOP_RIGHT, update.preferredCorner)
        assertEquals(BadgeCorner.TOP_LEFT, update.corner)
        assertTrue(update.displaced)
    }

    /** 角位不足：只开放左上一枚，多余候选落选原因 CORNER_UNAVAILABLE。 */
    @Test
    fun cornerShortage_excessDroppedCornerUnavailable() {
        val state = snapshot(hasUnreadUpdate = true, hasAnnotation = true, fileMissing = true)
        val capacity = BadgeCapacity(maxCount = 4, corners = listOf(BadgeCorner.TOP_LEFT))
        val result = ready(BookStateBadge.adjudicate(state, NOW, capacity))
        assertEquals(1, result.selected.size)
        assertTrue(result.dropped.all { it.reason == BadgeDropReason.CORNER_UNAVAILABLE })
    }

    // ---- 边界态 ----

    /** 进度越界：1.2 与 -0.3 均落 InvalidProgress；改坏夹界会红。 */
    @Test
    fun progressOutOfRange_invalid() {
        assertTrue(BookStateBadge.adjudicate(snapshot(progress = 1.2), NOW) is BadgeResult.InvalidProgress)
        assertTrue(BookStateBadge.adjudicate(snapshot(progress = -0.3), NOW) is BadgeResult.InvalidProgress)
    }

    /** 时刻倒流：最后打开晚于现在 / 时间戳为负，均落 ClockBackward。 */
    @Test
    fun timeBackward_clockBackward() {
        assertTrue(
            BookStateBadge.adjudicate(snapshot(lastOpenedAt = NOW + 1_000L), NOW)
                    is BadgeResult.ClockBackward,
        )
        assertTrue(
            BookStateBadge.adjudicate(snapshot(lastOpenedAt = -1L), NOW)
                    is BadgeResult.ClockBackward,
        )
    }

    /** 不在书架：即使带满状态也落 NotInShelf，不出任何角标。 */
    @Test
    fun notInShelf_resultNotInShelf() {
        val state = snapshot(inShelf = false, fileMissing = true, hasUnreadUpdate = true)
        assertTrue(BookStateBadge.adjudicate(state, NOW) is BadgeResult.NotInShelf)
    }

    /** 容量非法：maxCount < 0 落 InvalidCapacity，不猜默认值。 */
    @Test
    fun invalidCapacity_negative() {
        val capacity = BadgeCapacity(maxCount = -1, corners = BadgeCorner.values().toList())
        assertTrue(
            BookStateBadge.adjudicate(snapshot(), NOW, capacity) is BadgeResult.InvalidCapacity,
        )
    }

    // ---- 文案与确定性 ----

    /** 文案键缺覆盖：走内置兜底文案，键登记进 fallbackTextKeys；命中覆盖则不登记。 */
    @Test
    fun textOverride_missingKeyFallback() {
        val state = snapshot(hasAnnotation = true)
        val noOverride = ready(BookStateBadge.adjudicate(state, NOW))
        val fallback = badgeOf(noOverride, BadgeType.ANNOTATION)
        assertEquals("有批注", fallback.resolvedText)
        assertEquals(listOf("badge.annotation"), noOverride.fallbackTextKeys)

        val overridden = ready(
            BookStateBadge.adjudicate(
                state,
                NOW,
                textOverrides = mapOf("badge.annotation" to "眉批"),
            ),
        )
        val hit = badgeOf(overridden, BadgeType.ANNOTATION)
        assertEquals("眉批", hit.resolvedText)
        assertTrue(overridden.fallbackTextKeys.isEmpty())
    }

    /** 10 万次批量计算：同输入逐项相等，不读时钟、不持可变态；改坏纯函数承诺会红。 */
    @Test
    fun batch100k_deterministic() {
        val state = snapshot(
            progress = 0.0,
            hasUnreadUpdate = true,
            hasAnnotation = true,
            fileMissing = true,
            lastOpenedAt = null,
        )
        val first = BookStateBadge.adjudicate(state, NOW)
        repeat(100_000) { BookStateBadge.adjudicate(state, NOW) }
        val last = BookStateBadge.adjudicate(state, NOW)
        assertEquals(first, last)
        val result = ready(first)
        assertEquals(3, result.selected.size)
    }

    /** 入选列表优先级非增：全状态混合下逐相邻比对，排序改坏会红。 */
    @Test
    fun selected_orderPriorityNonIncreasing() {
        val state = snapshot(
            progress = 0.5,
            hasUnreadUpdate = true,
            hasAnnotation = true,
            fileMissing = true,
            lastOpenedAt = NOW - 45 * DAY,
        )
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        val priorities = result.selected.map { it.priority }
        for (i in 1 until priorities.size) {
            assertTrue(priorities[i - 1] >= priorities[i])
        }
    }

    @Test
    fun nanProgress_invalid() {
        assertTrue(BookStateBadge.adjudicate(snapshot(progress = Double.NaN), NOW) is BadgeResult.InvalidProgress)
    }

    @Test
    fun staleExactlyThirtyDays_shown() {
        val state = snapshot(progress = 0.2, lastOpenedAt = NOW - 30 * DAY)
        val result = ready(BookStateBadge.adjudicate(state, NOW))
        val badge = badgeOf(result, BadgeType.STALE)
        assertEquals("30 天", badge.detail)
    }

    @Test
    fun blankOverrideFallsBackToBuiltin() {
        val state = snapshot(hasAnnotation = true)
        val overridden = ready(
            BookStateBadge.adjudicate(
                state,
                NOW,
                textOverrides = mapOf("badge.annotation" to "   "),
            ),
        )
        val badge = badgeOf(overridden, BadgeType.ANNOTATION)
        assertEquals("有批注", badge.resolvedText)
        assertEquals(listOf("badge.annotation"), overridden.fallbackTextKeys)
    }
}
