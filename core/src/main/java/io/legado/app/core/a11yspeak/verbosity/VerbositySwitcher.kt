package io.legado.app.core.a11yspeak.verbosity

/**
 * 详略档位切换纯计算件：换档后按新档画像过滤、按角色规范序重排、超上限截尾。
 *
 * 为什么独立成件：档位切换是一次确定性重排，结果可单测回放；不读时钟、不接设置存储。
 * 本件只出编排结论，成文拼装由 [VerbosityComposer] 负责，二者互不替代。
 */
object VerbositySwitcher {

    /**
     * 切换封闭结论：显式切换 / 兜底切换两态互斥，禁 `null`。
     */
    sealed class SwitchVerdict {

        /** 显式切换：请求档位合法，记录上一档位便于回退。 */
        data class Switched(
            val level: VerbosityLevel,
            val previous: VerbosityLevel,
            val kept: List<VerboseFragment>,
            val dropped: List<VerboseFragment>,
        ) : SwitchVerdict()

        /** 兜底切换：请求档位缺省 / 未知，已回落中档；`asked` 保留原始输入供对账。 */
        data class Fallback(
            val asked: String?,
            val resolved: VerbosityLevel,
            val kept: List<VerboseFragment>,
            val dropped: List<VerboseFragment>,
        ) : SwitchVerdict()
    }

    /**
     * 切换入口。
     *
     * 规则：解析请求档位（缺档回中档）→ 按画像过滤角色 → 规范序重排 → 超上限截尾；
     * 被角色过滤与被上限截尾的片段一并进 `dropped`，保留片段进 `kept`。
     *
     * @param current 切换前档位，供 `Switched` 记录上一档位。
     * @param askedRaw 请求档位原始字面值；`null` / 空白 / 未知走兜底。
     * @param fragments 待编排片段序列。
     */
    fun switch(
        current: VerbosityLevel,
        askedRaw: String?,
        fragments: List<VerboseFragment>,
    ): SwitchVerdict {
        val parsed = VerbosityLevels.parse(askedRaw)
        val profile = LevelProfiles.forLevel(parsed.level)

        // 角色过滤：不在画像内的角色整段移出，不参与重排。
        val droppedByRole = fragments.filterNot { it.role in profile.includedRoles }
        val keptReordered = LevelProfiles.reorderByRole(
            fragments.filter { it.role in profile.includedRoles },
        )
        // 上限截尾：超出本档片段数上限的尾部片段移出；同角色内稳定保留前段。
        val capped = keptReordered.take(profile.maxFragments)
        val cappedTail = keptReordered.drop(profile.maxFragments)
        val dropped = droppedByRole + cappedTail

        return if (parsed.fallback) {
            SwitchVerdict.Fallback(asked = askedRaw, resolved = parsed.level, kept = capped, dropped = dropped)
        } else {
            SwitchVerdict.Switched(level = parsed.level, previous = current, kept = capped, dropped = dropped)
        }
    }
}
