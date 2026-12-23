package io.legado.app.core.a11yspeak.verbosity

/**
 * 按档编排纯计算内核：档位解析 → 角色过滤 → 规范序重排 → 上限截尾 → 留痕。
 *
 * 为什么是纯对象：同一份输入两次编排结果逐字一致；不读钟、不联网、不引平台 API。
 * 本件与既有 `a11y.deepen.speak` 各件按 FQN 隔离，互不 import。
 */
object VerbosityComposer {

    /** 空输入原因：过滤与截尾后无任何成文片段。 */
    const val REASON_EMPTY: String = "片段全空，无可按档编排内容"

    /** 编排封闭结果：就绪 / 空输入两态互斥，禁 `null`。 */
    sealed class ComposeResult {

        /** 就绪：成文片段清单 + 命中画像 + 编排留痕。 */
        data class Ready(
            val fragments: List<VerboseFragment>,
            val profile: LevelProfile,
            val trace: VerboseTrace,
        ) : ComposeResult()

        /** 空输入：无可编排内容，上层须先回传页面内容。 */
        data class EmptyInput(val reason: String) : ComposeResult()
    }

    /**
     * 编排留痕载体：落定档位、移出片段数、是否兜底、时刻入参，供回放对账。
     *
     * @param level 落定档位。
     * @param droppedCount 被角色过滤与上限截尾移出的片段总数。
     * @param fallbackUsed 档位输入是否走了兜底（缺档 / 未知 → 中档）。
     * @param nowMs 本次编排时刻（毫秒，入参化，禁读系统钟）。
     * @param reason 判定分支一句话说明。
     */
    data class VerboseTrace(
        val level: VerbosityLevel,
        val droppedCount: Int,
        val fallbackUsed: Boolean,
        val nowMs: Long,
        val reason: String,
    )

    /**
     * 编排入口。
     *
     * 规则：档位缺省 / 未知回中档；按画像过滤角色；规范序重排；超上限截尾；
     * 最终成文为空时回 [ComposeResult.EmptyInput]，不抛异常、不补默认片段。
     *
     * @param fragments 待编排片段序列。
     * @param levelRaw 请求档位原始字面值；`null` / 空白 / 未知走兜底。
     * @param nowMs 编排时刻（毫秒，入参化，禁读系统钟）。
     */
    fun compose(
        fragments: List<VerboseFragment>,
        levelRaw: String?,
        nowMs: Long,
    ): ComposeResult {
        val parsed = VerbosityLevels.parse(levelRaw)
        val profile = LevelProfiles.forLevel(parsed.level)

        val retained = fragments.filter { it.role in profile.includedRoles }
        val reordered = LevelProfiles.reorderByRole(retained)
        val capped = reordered.take(profile.maxFragments)
        val droppedCount = fragments.size - capped.size

        if (capped.isEmpty()) {
            return ComposeResult.EmptyInput(reason = REASON_EMPTY)
        }

        val trace = VerboseTrace(
            level = parsed.level,
            droppedCount = droppedCount,
            fallbackUsed = parsed.fallback,
            nowMs = nowMs,
            reason = if (parsed.fallback) "档位输入缺省 / 未知，已回中档" else "按档编排就绪",
        )
        return ComposeResult.Ready(fragments = capped, profile = profile, trace = trace)
    }
}
