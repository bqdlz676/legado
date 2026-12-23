package io.legado.app.core.peoplegraph.labelrank

/**
 * 标签落定回执（不可变视图）。
 *
 * @param labelId 标签标识。
 * @param placedX 落定横坐标。
 * @param placedY 落定纵坐标。
 * @param degraded true＝避让未果降级引线；false＝原位或避让位落定。
 */
data class LabelPlacement(
    val labelId: String,
    val placedX: Float,
    val placedY: Float,
    val degraded: Boolean,
)

/**
 * 标签避让封闭结论三态：
 * - [Placed] 避让完成；[placements] 为落定清单，[leaders] 为逐标签引线留痕。
 * - [Empty] 入参无标签：空态结论带原因码，不崩、不产空层伪装成正常结果。
 * - [Unacceptable] 存在非法标签（空白标识／文案、非正宽高、NaN 坐标），列坏标识交上层修数据。
 */
sealed class LabelVerdict {

    /** 避让成功。 */
    data class Placed(
        val placements: List<LabelPlacement>,
        val leaders: List<LeaderTrace>,
    ) : LabelVerdict()

    /** 空态：[reason] 说明缺哪类入参。 */
    data class Empty(val reason: String) : LabelVerdict()

    /** 不可受理：[badLabelIds] 为坏标签标识清单。 */
    data class Unacceptable(val reason: String, val badLabelIds: List<String>) : LabelVerdict()
}

/**
 * 标签避让入口：优先级排序 → 逐件试原位与四向避让 → 仍重叠必降级引线并留痕。
 *
 * 纯函数：不联网、不读存储、不读时钟、不取随机；同入参两次调用结论逐字段一致。
 */
object LabelProcessor {

    /** 空态原因码：入参无标签。 */
    const val EMPTY_NO_LABEL: String = "NO_LABEL"

    /**
     * 避让主入口。
     *
     * 边界口径：
     * - 空标签表 → 空态；非法标签整版拒绝并列坏标识；
     * - 高优先级先占位；同优先级按标识字典序兜底，次序确定；
     * - 候选槽位依次为原位、上、下、左、右；首个不与已占矩形重叠者落定；
     * - 全部槽位重叠 → 必降级引线，标签锚回原位，留痕交上层画线；不反复补位加抖；
     * - 入参列表不被修改，出参走只读回执。
     */
    fun place(entries: List<LabelEntry>, nowMs: Long): LabelVerdict {
        if (entries.isEmpty()) {
            return LabelVerdict.Empty("$EMPTY_NO_LABEL：入参无标签，避让为空态")
        }

        val bad = entries.filter { isInvalid(it) }
            .map { it.labelId.trim().ifEmpty { "<空白labelId>" } }
        if (bad.isNotEmpty()) {
            return LabelVerdict.Unacceptable("存在非法标签：空白标识／文案、非正宽高或 NaN 坐标", bad)
        }

        // 按避让优先级排序后逐件占位；高优先级先挑位，低优先级后避让。
        val ordered = entries.sortedWith(LabelRule::rankOrder)
        val placed = mutableListOf<LabelEntry>()
        val placements = mutableListOf<LabelPlacement>()
        val leaders = mutableListOf<LeaderTrace>()

        ordered.forEach { entry ->
            // 候选槽位：原位优先，再依次上／下／左／右外推。
            val candidates = listOf(0f to 0f) + LabelRule.shiftSlots(entry)
            val slot = candidates.firstOrNull { (dx, dy) ->
                val candidate = entry.copy(x = entry.x + dx, y = entry.y + dy)
                placed.none { occupied -> LabelRule.overlaps(candidate, occupied) }
            }

            if (slot == null) {
                // 避让未果：必降级引线；标签锚回原位，留痕交上层画线，不补推加抖。
                placements.add(LabelPlacement(entry.labelId, entry.x, entry.y, degraded = true))
                leaders.add(
                    LeaderTrace(
                        labelId = entry.labelId,
                        ownerId = entry.ownerId,
                        ownerX = entry.x,
                        ownerY = entry.y,
                        anchorX = entry.x,
                        anchorY = entry.y,
                        degraded = true,
                        nowMs = nowMs,
                    ),
                )
            } else {
                val px = entry.x + slot.first
                val py = entry.y + slot.second
                placements.add(LabelPlacement(entry.labelId, px, py, degraded = false))
                placed.add(entry.copy(x = px, y = py))
                leaders.add(
                    LeaderTrace(
                        labelId = entry.labelId,
                        ownerId = entry.ownerId,
                        ownerX = entry.x,
                        ownerY = entry.y,
                        anchorX = px,
                        anchorY = py,
                        degraded = false,
                        nowMs = nowMs,
                    ),
                )
            }
        }

        // 回执按标识排序，消除内部处理顺序对出参的影响。
        val sortedPlacements = placements.sortedBy { it.labelId }
        val sortedLeaders = leaders.sortedBy { it.labelId }
        return LabelVerdict.Placed(sortedPlacements, sortedLeaders)
    }

    /** 非法判定：空白标识／所属／文案、非正宽高、NaN 坐标；任一命中即坏标签。 */
    private fun isInvalid(entry: LabelEntry): Boolean =
        entry.labelId.trim().isEmpty() || entry.ownerId.trim().isEmpty() ||
            entry.text.trim().isEmpty() || entry.width <= 0f || entry.height <= 0f ||
            entry.x.isNaN() || entry.y.isNaN()
}
