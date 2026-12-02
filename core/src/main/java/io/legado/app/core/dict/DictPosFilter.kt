package io.legado.app.core.dict

/**
 * 词性白名单过滤纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：兼类词 / 同形词的多个义项分属不同词性，展示层按选定词性白名单收窄义项；
 * 本件把一批原始义项转为三态结论：命中则按白名单保留并回报保留 / 剔除条数；零命中则
 * 降级展示全部（不吐空列表）；输入越界则整批拒绝、逐条带原因。
 *
 * 〔口径〕
 * 1. 白名单先去重；义项词性键归一（去空白、转小写）后与封闭集代码比对；
 * 2. 任一义项词性键不在 [PosTag] 封闭集 → 整批落 [PosFilterResult.Rejected]，不猜词性；
 * 3. 顺序号在同一批内重复 → 整批拒绝，不替上游选先后；
 * 4. 白名单为空 / 输入为空 → 整批拒绝，不猜默认词性、不挂空清单；
 * 5. 零命中 → [PosFilterResult.Downgraded] 展示全部，原因透传，禁静默返回空；
 * 6. 输出按顺序号升序稳定排列；同一输入两次调用结论逐字段一致（幂等），不依赖 hash 序。
 *
 * 〔分工边界〕本件只做词性过滤与降级 / 拒绝分流；义项档位排序、文本归一去重、长度与
 * 条数裁剪在 [DictSenseRanker]，查词链路与展示层在 ui/dict 侧；本件不引用其内部符号。
 *
 * 纯函数、确定性：不联网、不读时钟、不持有可变状态，可并发调用。
 */
object DictPosFilter {

    /**
     * 过滤入口：把原始义项序列按词性白名单转为 sealed 结论。
     *
     * @param senses 上游字典件落成的原始义项；[PosSense.order] 须同批唯一
     * @param whitelist 生效词性白名单；空列表整批拒绝，重复条目自动去重
     * @return 三态之一：[PosFilterResult.Filtered] / [PosFilterResult.Downgraded] /
     *         [PosFilterResult.Rejected]
     */
    fun filter(senses: List<PosSense>, whitelist: List<PosTag>): PosFilterResult {
        val allowed = whitelist.distinct()

        // 闸一：白名单为空。不猜默认词性，整批拒绝并带原因。
        if (allowed.isEmpty()) {
            return PosFilterResult.Rejected(
                reason = "白名单为空：未指定任何词性，整批拒绝",
                offenses = listOf(
                    PosFilterOffense(
                        kind = PosFilterOffense.Kind.EMPTY_WHITELIST,
                        order = null,
                        offendingKey = null,
                        reason = "白名单列表长度为 0，无任何允许的词性",
                    ),
                ),
            )
        }

        // 闸二：输入为空。降级态不允许挂空清单，故空输入走拒绝，交上游补数据。
        if (senses.isEmpty()) {
            return PosFilterResult.Rejected(
                reason = "输入义项列表为空：无释义可过滤",
                offenses = listOf(
                    PosFilterOffense(
                        kind = PosFilterOffense.Kind.EMPTY_SENSES,
                        order = null,
                        offendingKey = null,
                        reason = "义项列表长度为 0，无释义可按白名单过滤",
                    ),
                ),
            )
        }

        // 闸三：词性键封闭集校验。任一越界即整批拒绝，逐条带顺序号与原始键名。
        val illegalOffenses = senses.mapNotNull { sense ->
            if (PosTag.fromCode(sense.posKey) == null) {
                PosFilterOffense(
                    kind = PosFilterOffense.Kind.ILLEGAL_POS_KEY,
                    order = sense.order,
                    offendingKey = sense.posKey,
                    reason = "词性键「${sense.posKey}」不在封闭集 ${allowedCodes()} 内",
                )
            } else {
                null
            }
        }

        // 闸四：顺序号唯一性校验。重复即整批拒绝，不替上游保首现。
        val duplicateOffenses = duplicateOrderOffenses(senses)

        val offenses = illegalOffenses + duplicateOffenses
        if (offenses.isNotEmpty()) {
            return PosFilterResult.Rejected(
                reason = "输入校验未过：${illegalOffenses.size} 条非法词性键，" +
                    "${duplicateOffenses.size} 条顺序号重复记录",
                offenses = offenses,
            )
        }

        // 匹配：义项归一后的词性是否在白名单内；封闭集已验明，这里可安全取值。
        val kept = mutableListOf<PosSense>()
        val dropped = mutableListOf<PosSense>()
        for (sense in senses) {
            val tag = PosTag.fromCode(sense.posKey)!!
            if (tag in allowed) {
                kept += sense
            } else {
                dropped += sense
            }
        }

        val baseEvents = mutableListOf<PosFilterEvent>(
            PosFilterEvent.Submitted(inputCount = senses.size, whitelistCount = allowed.size),
        )

        // 闸五：零命中降级。展示全部义项（按顺序号升序），不返回空列表。
        if (kept.isEmpty()) {
            val shown = senses.sortedBy { it.order }
            val reason = "白名单无命中：全部义项词性均不在白名单内，降级展示全部，不返回空"
            baseEvents += PosFilterEvent.DowngradeApplied(
                reason = reason,
                shownCount = shown.size,
            )
            return PosFilterResult.Downgraded(
                senses = shown,
                reason = reason,
                whitelist = allowed,
                events = baseEvents.toList(),
            )
        }

        // 命中态：保留 / 剔除逐条留痕；输出按顺序号升序稳定排列（sortedBy 稳定，不依赖 hash 序）。
        val keptSorted = kept.sortedBy { it.order }
        val droppedSorted = dropped.sortedBy { it.order }
        for (sense in keptSorted) {
            baseEvents += PosFilterEvent.Kept(order = sense.order, posKey = sense.posKey)
        }
        for (sense in droppedSorted) {
            baseEvents += PosFilterEvent.Dropped(
                order = sense.order,
                posKey = sense.posKey,
                text = sense.text,
            )
        }

        return PosFilterResult.Filtered(
            senses = keptSorted,
            keptCount = keptSorted.size,
            droppedCount = droppedSorted.size,
            whitelist = allowed,
            events = baseEvents.toList(),
        )
    }

    /** 重复顺序号逐条成 offense：同号组内每条各记一条，键名取该条词性键原始写法。 */
    private fun duplicateOrderOffenses(senses: List<PosSense>): List<PosFilterOffense> {
        val grouped = senses.groupBy { it.order }
        return grouped.filter { it.value.size > 1 }.flatMap { (order, items) ->
            items.mapIndexed { index, sense ->
                PosFilterOffense(
                    kind = PosFilterOffense.Kind.DUPLICATE_ORDER,
                    order = sense.order,
                    offendingKey = sense.posKey,
                    reason = "顺序号 $order 出现 ${items.size} 次（第 ${index + 1} 条，词性 ${sense.posKey}）",
                )
            }
        }
    }

    /** 封闭集代码清单，供拒绝原因回源核对；集中一处，扩类只改 [PosTag]。 */
    private fun allowedCodes(): String =
        PosTag.values().joinToString(" / ") { it.code }
}
