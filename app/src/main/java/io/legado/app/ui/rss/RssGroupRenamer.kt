package io.legado.app.ui.rss

/**
 * 分组重命名 / 撞名裁决 / 并入的纯函数迁移器（[RssGroupRenameState] 七态 × [RssGroupRenameEvent] 两类）。
 *
 * 为什么存在：把「改名归一、撞名不覆盖、并入守恒、空组清除、空名 / 超长 / 组不存在 / 超上限拒绝」的规则从
 * ViewModel 抽成无状态纯函数：同一入参两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态，可在单测里
 * 逐分支推演。入参分组表不被修改，迁移产出新表。
 *
 * 〔迁移口径〕
 * - 名归一：去首尾空白 + 内部连续空白压成单个空格；撞名按归一结果大小写不敏感比较；
 * - 撞名不静默覆盖：新标签命中既有组时落 [RssGroupRenameState.ConflictPending]，两侧组与计数随态携带，
 *   由调用方选择并入或放弃；
 * - 并入守恒：被并组订阅数 / 来源数加到目标组后移除被并组，订阅不丢、不复制第二份；
 * - 只改标签：正常重命名只换组名，订阅数与来源数保持原值，归属不挪动；
 * - 幂等：归一后新旧标签相同，原样返回当前表，不产生副本；
 * - 边界拒绝：空名 / 纯空白、超长、组不存在、组数超限分别落对应拒绝态，保留迁移前分组表。
 */
object RssGroupRenamer {

    /**
     * 改名入口：纯函数，返回迁移后的新状态；不修改入参分组表。
     *
     * @param groups 当前分组快照表
     * @param oldName 原分组标签（大小写不敏感匹配台账）
     * @param newName 拟用新分组标签（归一后比较）
     * @return 改名 / 待裁决 / 幂等 / 各拒绝态；拒绝态保留迁移前分组表
     */
    fun rename(
        groups: List<RssGroup>,
        oldName: String,
        newName: String,
    ): RssGroupRenameState {
        val normalizedNew = normalize(newName)
        if (normalizedNew.isEmpty()) {
            return RssGroupRenameState.RejectedBlank(
                reason = "新组名为空或纯空白，未落空白分组",
                retainedGroups = groups,
            )
        }
        if (normalizedNew.length > RenameLimits.MAX_NAME_LENGTH) {
            return RssGroupRenameState.RejectedTooLong(
                reason = "组名 ${normalizedNew.length} 个码元，超上限 ${RenameLimits.MAX_NAME_LENGTH}",
                retainedGroups = groups,
            )
        }
        val old = findGroup(groups, oldName)
            ?: return RssGroupRenameState.RejectedUnknown(
                reason = "分组「$oldName」不存在，未做改名",
                retainedGroups = groups,
            )

        val oldKey = matchKey(old.name)
        val newKey = matchKey(normalizedNew)
        if (newKey == oldKey) {
            // 幂等：归一后新旧标签相同；台账名一并归一到归一标签，不保留首尾空白副本。
            val normalized = old.copy(name = normalizedNew)
            val next = groups.map { if (matchKey(it.name) == oldKey) normalized else it }
            return RssGroupRenameState.Renamed(
                originalName = old.name,
                newName = normalizedNew,
                groups = next,
            )
        }

        val existing = groups.firstOrNull { matchKey(it.name) == newKey }
        if (existing != null) {
            // 撞名待裁决：不覆盖既有组，两侧快照与计数随态交由调用方选择。
            return RssGroupRenameState.ConflictPending(
                renamingGroup = old,
                existingGroup = existing,
                retainedGroups = groups,
            )
        }

        if (groups.size >= RenameLimits.MAX_GROUP_COUNT) {
            return RssGroupRenameState.RejectedGroupLimit(
                reason = "分组已达上限 ${RenameLimits.MAX_GROUP_COUNT}，引入新标签被拒绝；请先并入腾槽",
                retainedGroups = groups,
            )
        }

        // 只改标签：订阅数 / 来源数保持原值，归属不挪动。
        val renamed = old.copy(name = normalizedNew)
        val next = groups.map { if (matchKey(it.name) == oldKey) renamed else it }
        return RssGroupRenameState.Renamed(
            originalName = old.name,
            newName = normalizedNew,
            groups = next,
        )
    }

    /**
     * 并入入口：纯函数，把被并组并入目标组；两侧计数守恒相加后移除被并组。
     *
     * @param groups 当前分组快照表
     * @param targetName 保留下来的目标组标签（大小写不敏感匹配）
     * @param absorbedName 待清除的被并组标签（大小写不敏感匹配）
     * @return 已并入 / 组不存在 / 空名拒绝态；拒绝态保留迁移前分组表
     */
    fun merge(
        groups: List<RssGroup>,
        targetName: String,
        absorbedName: String,
    ): RssGroupRenameState {
        if (normalize(targetName).isEmpty() || normalize(absorbedName).isEmpty()) {
            return RssGroupRenameState.RejectedBlank(
                reason = "并入或目标组名为空或纯空白，未做并入",
                retainedGroups = groups,
            )
        }
        val target = findGroup(groups, targetName)
            ?: return RssGroupRenameState.RejectedUnknown(
                reason = "目标分组「$targetName」不存在，未做并入",
                retainedGroups = groups,
            )
        val absorbed = findGroup(groups, absorbedName)
            ?: return RssGroupRenameState.RejectedUnknown(
                reason = "被并分组「$absorbedName」不存在，未做并入",
                retainedGroups = groups,
            )
        if (matchKey(target.name) == matchKey(absorbed.name)) {
            return RssGroupRenameState.RejectedUnknown(
                reason = "并入组与目标组相同，属非法自并入",
                retainedGroups = groups,
            )
        }
        if (target.subscriptionCount < 0 || absorbed.subscriptionCount < 0 ||
            target.sourceCount < 0 || absorbed.sourceCount < 0
        ) {
            return RssGroupRenameState.RejectedUnknown(
                reason = "分组计数为负，属非法台账，未做并入",
                retainedGroups = groups,
            )
        }

        val merged = target.copy(
            subscriptionCount = target.subscriptionCount + absorbed.subscriptionCount,
            sourceCount = target.sourceCount + absorbed.sourceCount,
        )
        val absorbedKey = matchKey(absorbed.name)
        val targetKey = matchKey(target.name)
        val next = groups
            .filterNot { matchKey(it.name) == absorbedKey }
            .map { if (matchKey(it.name) == targetKey) merged else it }
        return RssGroupRenameState.Merged(
            targetGroup = merged,
            absorbedGroup = absorbed,
            groups = next,
        )
    }

    /**
     * 名归一：去首尾空白，内部连续空白压成单个空格；空串返回空串。
     *
     * @param raw 原始组名
     * @return 归一后的组名，供展示与落库使用
     */
    internal fun normalize(raw: String): String =
        raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * 撞名比较键：归一后转小写，做大小写不敏感比较；键只用于判定相等，不回写台账。
     *
     * @param raw 原始组名
     * @return 比较键；空名的键为空串
     */
    internal fun matchKey(raw: String): String = normalize(raw).lowercase()

    /** 在表内按比较键大小写不敏感查找分组；未登记返回 `null`。 */
    private fun findGroup(groups: List<RssGroup>, label: String): RssGroup? =
        groups.firstOrNull { matchKey(it.name) == matchKey(label) }
}
