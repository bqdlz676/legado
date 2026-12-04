package io.legado.app.core.reading.position

/**
 * 位置推进 / 回退纯算法：跨段、跨章自动进位；到书首 / 书末给封闭标志而不是抛异常。
 *
 * 〔口径〕偏移半开 `[0, 段长]`：段末边界 = 段长；从段末边界再前进一字即进位到下段首字
 * （偏移 0）。输入位置先经 [PositionBounds.clamp] 防御性钳制，脏下标不会把循环带飞。
 * 字数非正时原地返回，不把 0 / 负字数解释成反向推进（反向走 [rewind]）。
 */
object PositionMath {

    /**
     * 推进 / 回退封闭结果：正常落点 / 撞书首 / 撞书末三态互斥，禁 `null` 兜底。
     */
    sealed interface StepOutcome {

        /** 未撞边界，落在 [position]。 */
        data class Moved(val position: ReadPosition) : StepOutcome

        /** 回退途中撞书首；[position] 为书首合法位置，剩余字数不再扣。 */
        data class AtStart(val position: ReadPosition) : StepOutcome

        /** 前进途中撞书末；[position] 为书末合法位置，剩余字数不再扣。 */
        data class AtEnd(val position: ReadPosition) : StepOutcome
    }

    /**
     * 前进 [chars] 字：段内吃满即进位下段，本章吃满即进位下一章；撞书末落 [StepOutcome.AtEnd]。
     *
     * @param chars 前进字数；非正视为原地不动。
     */
    fun advance(pos: ReadPosition, chars: Int, bounds: PositionBounds): StepOutcome {
        val start = bounds.clamp(pos).position
        if (chars <= 0) return StepOutcome.Moved(start)

        var current = start
        var remaining = chars
        while (true) {
            val room = bounds.lengthOf(current.chapterIndex, current.paragraphIndex) - current.charOffset
            if (remaining <= room) {
                return StepOutcome.Moved(current.copy(charOffset = current.charOffset + remaining))
            }
            remaining -= room
            val next = nextParagraph(bounds, current) ?: return StepOutcome.AtEnd(
                bounds.lastPosition(current.bookId),
            )
            current = next
        }
    }

    /**
     * 后退 [chars] 字：段内退到段首即进位上段末，本章退完即进位上一章末段；撞书首落
     * [StepOutcome.AtStart]。
     *
     * @param chars 后退字数；非正视为原地不动。
     */
    fun rewind(pos: ReadPosition, chars: Int, bounds: PositionBounds): StepOutcome {
        val start = bounds.clamp(pos).position
        if (chars <= 0) return StepOutcome.Moved(start)

        var current = start
        var remaining = chars
        while (true) {
            val room = current.charOffset
            if (remaining <= room) {
                return StepOutcome.Moved(current.copy(charOffset = current.charOffset - remaining))
            }
            remaining -= room
            val previous = previousParagraph(bounds, current) ?: return StepOutcome.AtStart(
                bounds.firstPosition(current.bookId),
            )
            current = previous
        }
    }

    /** 下一段：章内先退段，章末进位下一章首段；无下一段返 null。 */
    private fun nextParagraph(bounds: PositionBounds, pos: ReadPosition): ReadPosition? {
        if (pos.paragraphIndex + 1 < bounds.paragraphCount(pos.chapterIndex)) {
            return pos.copy(paragraphIndex = pos.paragraphIndex + 1, charOffset = 0)
        }
        if (pos.chapterIndex + 1 < bounds.chapterCount) {
            return ReadPosition(pos.bookId, chapterIndex = pos.chapterIndex + 1, 0, 0)
        }
        return null
    }

    /** 上一段：章内先退段，章首进位上一章末段（贴段末边界）；无上一段返 null。 */
    private fun previousParagraph(bounds: PositionBounds, pos: ReadPosition): ReadPosition? {
        if (pos.paragraphIndex > 0) {
            val previousParagraph = pos.paragraphIndex - 1
            return pos.copy(
                paragraphIndex = previousParagraph,
                charOffset = bounds.lengthOf(pos.chapterIndex, previousParagraph),
            )
        }
        if (pos.chapterIndex > 0) {
            val previousChapter = pos.chapterIndex - 1
            val lastParagraph = (bounds.paragraphCount(previousChapter) - 1).coerceAtLeast(0)
            return ReadPosition(
                bookId = pos.bookId,
                chapterIndex = previousChapter,
                paragraphIndex = lastParagraph,
                charOffset = bounds.lengthOf(previousChapter, lastParagraph),
            )
        }
        return null
    }
}
