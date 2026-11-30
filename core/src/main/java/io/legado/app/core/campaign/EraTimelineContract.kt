package io.legado.app.core.campaign

import kotlin.math.abs

/**
 * D17 沙盘 · 年代滑条交互契约（功能侧冻结项，视觉接缝）。
 *
 * 边界口径同 [io.legado.app.core.host.ReadingHost]：本契约只声明年代快照 [EraState]、
 * 动作 [EraAction] 与迁移规则 [EraTimelineReducer]；滑条配色、刻度文案、拖动手感归视觉侧，
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`）。
 *
 * 〔缺口背景〕crossing 引擎侧现状只有静态朝代标签 `CampaignDefinition.era: String`
 * （`model/CampaignModels.kt:116`）与回合计数 `turn` / `elapsedDays`
 * （`model/CampaignModels.kt:271-272`），没有日历年刻度、粒度吸附、边界夹取与缺年降级口径；
 * 本契约把这套时间轴规则收口为纯函数。
 *
 * 〔无数据口径·冻结〕某年份在数据集中缺失时不许出空白态：滑条位置夹取在战役年代区间内，
 * 内容回退到最近已知年份并挂降级标志；已知年份集合为空时保留夹取后的年份、标降级、
 * 兜底年份为 null，视觉侧渲染基线地形层，不得因无数据崩屏或留白。
 */
interface EraTimelineContract {

    /** 吸附粒度：年（不吸附）/ 十年（整十）/ 朝代（落到所在朝代起始年）。 */
    enum class EraGranularity { YEAR, DECADE, DYNASTY }

    /** 朝代区间静态定义：闭区间 [startYear, endYear]；[name] 为注记文案，不参与比对。 */
    data class DynastySpan(val name: String, val startYear: Int, val endYear: Int)

    /**
     * 年代滑条快照。
     *
     * @param startYear 战役年代区间下界（含）
     * @param endYear 战役年代区间上界（含）
     * @param dynasties 朝代区间表；DYNASTY 粒度吸附与按朝代跳转消费
     * @param year 当前落到的年份（已夹取 + 已吸附）
     * @param granularity 当前吸附粒度
     * @param knownYears 数据覆盖年份集合；空集 = 本战役暂无年份数据，走基线降级
     * @param degraded true = 当前年份无直接数据，命中 [fallbackYear] 兜底；false = 直取当年
     * @param fallbackYear 兜底年份；null = 无可用兜底（空数据集，或 degraded=false 直取当年时亦为 null），由视觉侧渲染基线层
     */
    data class EraState(
        val startYear: Int,
        val endYear: Int,
        val dynasties: List<DynastySpan>,
        val year: Int,
        val granularity: EraGranularity,
        val knownYears: Set<Int>,
        val degraded: Boolean,
        val fallbackYear: Int?,
    )

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface EraAction {
        /** 滑条拖动 / 跳转：[rawYear] 为手势落点年份，可能越界，迁移器负责夹取。 */
        data class Seek(val rawYear: Int) : EraAction

        /** 切换吸附粒度；当前年份按新粒度重新吸附并重新解析数据覆盖。 */
        data class SetGranularity(val granularity: EraGranularity) : EraAction

        /** 按朝代名跳转；找不到同名朝代时保持当前年，不抛异常。 */
        data class SelectDynasty(val name: String) : EraAction

        /** 复位到战役起始年。 */
        data object Reset : EraAction
    }

    /** 迁移规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {
        /** 边界夹取：raw 年落入 [startYear, endYear]；区间倒置时以窄端为准，不抛。 */
        fun clampYear(raw: Int, startYear: Int, endYear: Int): Int {
            val lo = minOf(startYear, endYear)
            val hi = maxOf(startYear, endYear)
            return raw.coerceIn(lo, hi)
        }

        /** 十年粒度吸附：最近整十年；距离并列取更早十年（如 1935 → 1930）。 */
        fun snapDecade(year: Int): Int {
            val down = year - (year % 10)
            val up = down + 10
            return if (year - down <= up - year) down else up
        }

        /** 朝代粒度吸附：返回包含该年的朝代起始年；落区间外返回 null。 */
        fun snapDynasty(year: Int, dynasties: List<DynastySpan>): Int? =
            dynasties.firstOrNull { year in it.startYear..it.endYear }?.startYear

        /**
         * 缺失年份降级口径：在 knownYears 里取距离最近者；并列取更早年份；空集回 null。
         * 为什么距离并列取更早：史料编排上早年档更稳，避免滑条在并列候选间来回跳。
         */
        fun nearestKnown(year: Int, knownYears: Set<Int>): Int? {
            if (knownYears.isEmpty()) return null
            return knownYears
                .sortedWith(compareBy<Int> { abs(it - year) }.thenBy { it })
                .firstOrNull()
        }
    }
}

/**
 * 年代滑条纯函数迁移器（归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapLayerReducer]：object 实现接口时
 * 实现体内一律用全限定名 [EraTimelineContract.EraState] / [EraTimelineContract.EraAction.X]，
 * 不裸写嵌套类型、不用 typealias 绕行（CI 实红先例见
 * `core/src/main/java/io/legado/app/core/host/ReadingHost.kt:68-71`）。
 */
object EraTimelineReducer : EraTimelineContract {

    fun reduce(
        state: EraTimelineContract.EraState,
        action: EraTimelineContract.EraAction,
    ): EraTimelineContract.EraState = when (action) {
        is EraTimelineContract.EraAction.Seek -> resolve(
            state,
            rawYear = action.rawYear,
            granularity = state.granularity,
        )

        is EraTimelineContract.EraAction.SetGranularity ->
            resolve(state, rawYear = state.year, granularity = action.granularity)

        is EraTimelineContract.EraAction.SelectDynasty -> selectDynasty(state, action.name)

        EraTimelineContract.EraAction.Reset ->
            resolve(state, rawYear = state.startYear, granularity = state.granularity)
    }

    /** 选朝代：名匹配（忽略大小写 / 首尾空白）命中则跳到该朝代起始年；未命中保持原态。 */
    private fun selectDynasty(
        state: EraTimelineContract.EraState,
        name: String,
    ): EraTimelineContract.EraState {
        val key = name.trim().lowercase()
        val dynasty = state.dynasties.firstOrNull { it.name.trim().lowercase() == key }
            ?: return state
        return resolve(state, rawYear = dynasty.startYear, granularity = state.granularity)
    }

    /**
     * 主流水线：夹取 → 按粒度吸附 → 重新夹取（十年 / 朝代吸附可能越界）→ 解析数据覆盖。
     * 缺年降级口径：当年不在 knownYears 时回最近已知年份；空数据集降级但不崩。
     */
    private fun resolve(
        state: EraTimelineContract.EraState,
        rawYear: Int,
        granularity: EraTimelineContract.EraGranularity,
    ): EraTimelineContract.EraState {
        val clamped = EraTimelineContract.Contract.clampYear(
            raw = rawYear,
            startYear = state.startYear,
            endYear = state.endYear,
        )
        val snapped = when (granularity) {
            EraTimelineContract.EraGranularity.YEAR -> clamped
            EraTimelineContract.EraGranularity.DECADE -> {
                val decade = EraTimelineContract.Contract.snapDecade(clamped)
                EraTimelineContract.Contract.clampYear(decade, state.startYear, state.endYear)
            }
            EraTimelineContract.EraGranularity.DYNASTY -> {
                val dynastyYear = EraTimelineContract.Contract.snapDynasty(clamped, state.dynasties)
                    ?: clamped
                EraTimelineContract.Contract.clampYear(dynastyYear, state.startYear, state.endYear)
            }
        }

        val fallback = EraTimelineContract.Contract.nearestKnown(snapped, state.knownYears)
        val degraded = snapped !in state.knownYears
        return state.copy(
            year = snapped,
            granularity = granularity,
            degraded = degraded,
            // 兜底年份只在降级时有意义：有直接数据时最近已知年就是自身，若照填会让调用方
            // 把「无兜底」误读成「兜底到当年」，KDoc 口径为 null = 无兜底。
            fallbackYear = if (degraded) fallback else null,
        )
    }
}
