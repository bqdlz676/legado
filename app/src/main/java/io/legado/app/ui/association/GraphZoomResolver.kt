package io.legado.app.ui.association

/**
 * 关系图缩放档位求解器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[GraphZoomState] 只钉出口形状与阈值；本件把可迁移规则收成一组无状态纯函数——
 * 比例落入档区间定档、升档立即生效、降档须越过滞后带宽才换档、非法输入按 sealed 分支拒绝。
 * 同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；档表次序以传入清单
 * 为准（入口校验严格升序），遍历按清单固定序，不依赖 hash 序。
 *
 * 边界口径：比例零 / 负 / 非有限、档表为空、档表下界非升序、滞后带宽越界 →
 * [GraphZoomState.Rejected] 带原因码；其余按定档 / 保持出口分流，不静默改写输入、不出降级默认档。
 */
object GraphZoomResolver {

    /**
     * 求解一轮比例应落的档位。输入清单不可变，结果为纯数据快照；调用方不得回写返回的档位。
     *
     * @param scale 本轮视口比例；≤0 或非有限走 [ZoomRejectReason.SCALE_NON_POSITIVE]。
     * @param current 上一轮落定档位；null 为首观察，直接按区间定档、不设滞后。
     * @param tiers 档位表（下界严格升序）；空表走 [ZoomRejectReason.EMPTY_TIER_TABLE]，
     *   次序倒置走 [ZoomRejectReason.NON_ASCENDING_TABLE]。
     * @param band 滞后带宽（相对当前档下界的比例），∈ [0, 1)；越界走 [ZoomRejectReason.INVALID_BAND]。
     * @return [GraphZoomState.Decided] 已定档；[GraphZoomState.Kept] 滞后带内保持当前档；
     *   [GraphZoomState.Rejected] 输入或档表硬伤。
     */
    fun resolve(
        scale: Double,
        current: ZoomTier?,
        tiers: List<ZoomTier> = GraphZoomLimits.DEFAULT_TIERS,
        band: Double = GraphZoomLimits.HYSTERESIS_BAND,
    ): GraphZoomState {
        // 闸门①：比例非法。零、负、NaN、±Infinity 一律判无效，不进区间比较，不钳成默认档。
        if (!scale.isFinite() || scale <= 0.0) {
            return GraphZoomState.Rejected(
                ZoomRejectReason.SCALE_NON_POSITIVE,
                "比例非法：scale=$scale（须为有限正比例）",
            )
        }

        // 闸门②：空档表。无档可归属，显式拒绝，不出「落到第一档」的静默兜底。
        if (tiers.isEmpty()) {
            return GraphZoomState.Rejected(
                ZoomRejectReason.EMPTY_TIER_TABLE,
                "档表为空，无可归属档位",
            )
        }

        // 闸门③：档表严格升序。下界相等或倒置会让左右区间方向反转，入口即拒。
        for (i in 1 until tiers.size) {
            if (tiers[i].lowerBound <= tiers[i - 1].lowerBound) {
                return GraphZoomState.Rejected(
                    ZoomRejectReason.NON_ASCENDING_TABLE,
                    "档表下界非严格升序：第 ${i - 1} 档 ${tiers[i - 1].lowerBound} ≥ " +
                        "第 $i 档 ${tiers[i].lowerBound}",
                )
            }
        }

        // 闸门④：带宽非法。负带宽反转滞后方向，≥1 把整档区间吞进保持带，二者都无定义。
        if (band < 0.0 || band >= 1.0) {
            return GraphZoomState.Rejected(
                ZoomRejectReason.INVALID_BAND,
                "滞后带宽非法：band=$band（须 ∈ [0, 1)）",
            )
        }

        val target = tierForScale(scale, tiers)

        // 首观察：无当前档可滞后，直接按区间定档。
        if (current == null) {
            return GraphZoomState.Decided(target, scale)
        }

        // 当前档须落在在册档表内；查无此档视为参照失效，按无当前档口径定档，不沿用野档。
        val currentTier = tiers.firstOrNull { it.index == current.index } ?: target

        return when {
            // 升档立即生效：比例进入更高档区间即换档，不设上行滞后。
            target.index > currentTier.index -> GraphZoomState.Decided(target, scale)

            // 同档：目标档与当前档一致，定档回写当前档与本轮比例。
            target.index == currentTier.index -> GraphZoomState.Decided(target, scale)

            // 降向：滞后带内保持当前档；跌破「当前档下界 × (1 − band)」才降到目标档。
            else -> {
                val keepFloor = currentTier.lowerBound * (1.0 - band)
                if (scale >= keepFloor) {
                    GraphZoomState.Kept(currentTier, scale)
                } else {
                    GraphZoomState.Decided(target, scale)
                }
            }
        }
    }

    /**
     * 按比例查目标档：最高一个下界 ≤ 比例的档；低于首档下界落首档，高于末档落末档。
     * 遍历按档表清单固定序，同输入同结论，不依赖 hash 序。
     */
    private fun tierForScale(scale: Double, tiers: List<ZoomTier>): ZoomTier {
        var hit = tiers.first()
        for (tier in tiers) {
            if (scale >= tier.lowerBound) {
                hit = tier
            } else {
                break
            }
        }
        return hit
    }
}
