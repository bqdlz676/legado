package io.legado.app.ui.font

/**
 * 字体文件安装失败分类器（WB134，纯函数，纯 JVM，零平台依赖）。
 *
 * 裁决口径：
 *  - 拒绝闸顺序固定：路径空白 → 文件大小非正 → 原因未知；任一不过落 [FontInstallState.Rejected]，
 *    不按默认原因兜底、不静默降级；
 *  - 合法原因按 [FontInstallReason] 封闭集映射建议动作；临时类原因进 [FontInstallState.Retriable]，
 *    累计次数达 [FontInstallThresholds.MAX_RETRY_COUNT] 转 [FontInstallState.Unrecoverable]；
 *  - 同原因多条失败聚合去重，按原因回报条数；输出按 [REASON_PRIORITY] 稳定排序，
 *    同组路径字典序去重，结果确定、不依赖 hash 序；
 *  - 纯函数：不修改入参，不读时钟 / 随机源 / 外部字体表，同输入必得同输出（幂等）。
 */
object FontInstallClassifier {

    /**
     * 原因优先级（高 → 低）。聚合输出与同原因排序只按本表下标，禁止改用 hash 序或声明序兜底。
     */
    val REASON_PRIORITY: List<FontInstallReason> = listOf(
        FontInstallReason.NOT_A_FONT_FORMAT,
        FontInstallReason.MISSING_TABLE,
        FontInstallReason.OVERSIZE,
        FontInstallReason.NAME_CONFLICT,
        FontInstallReason.PERMISSION_DENIED,
    )

    /** 原因 → 建议动作唯一映射表；新增原因必须先补本表，禁在分支里散落动作字面量。 */
    private val ACTION_BY_REASON: Map<FontInstallReason, FontInstallAction> = mapOf(
        FontInstallReason.NOT_A_FONT_FORMAT to FontInstallAction.REPLACE_FILE,
        FontInstallReason.MISSING_TABLE to FontInstallAction.REPLACE_FILE,
        FontInstallReason.OVERSIZE to FontInstallAction.REPLACE_FILE,
        FontInstallReason.NAME_CONFLICT to FontInstallAction.CLEAR_DUPLICATE_NAME,
        FontInstallReason.PERMISSION_DENIED to FontInstallAction.OPEN_PERMISSION_SETTINGS,
    )

    /** 可重试原因集：仅临时类原因允许累计重试；永久原因直接落终局分类。 */
    private val RETRYABLE_REASONS: Set<FontInstallReason> = setOf(
        FontInstallReason.PERMISSION_DENIED,
    )

    /**
     * 分类单条安装失败。
     *
     * @param failure 待分类输入事实。
     * @param retryCount 该原因已累计的重试次数（聚合时按同原因条数折算；单条上报默认为 0）。
     * @return 四态之一；非法输入落 [FontInstallState.Rejected] 并携带结构化拒绝原因。
     */
    fun classify(
        failure: FontInstallFailure,
        retryCount: Int = 0,
    ): FontInstallState {
        if (failure.path.isBlank()) {
            return FontInstallState.Rejected(
                rejectReason = FontInstallRejectReason.EMPTY_PATH,
                path = failure.path,
                sizeBytes = failure.sizeBytes,
                detail = "文件路径为空或全空白，不构成可分类的安装失败",
            )
        }
        if (failure.sizeBytes <= 0L) {
            return FontInstallState.Rejected(
                rejectReason = FontInstallRejectReason.NON_POSITIVE_SIZE,
                path = failure.path,
                sizeBytes = failure.sizeBytes,
                detail = "文件大小非正（${failure.sizeBytes} 字节），无法进入安装分类",
            )
        }
        val reason = failure.reason ?: return FontInstallState.Rejected(
            rejectReason = FontInstallRejectReason.UNKNOWN_REASON,
            path = failure.path,
            sizeBytes = failure.sizeBytes,
            detail = "失败原因未知，无法映射到原因封闭集",
        )

        val action = ACTION_BY_REASON.getValue(reason)
        if (reason !in RETRYABLE_REASONS) {
            return FontInstallState.Classified(
                reason = reason,
                action = action,
                path = failure.path,
                sizeBytes = failure.sizeBytes,
            )
        }

        val nextCount = retryCount + 1
        if (nextCount > FontInstallThresholds.MAX_RETRY_COUNT) {
            return FontInstallState.Unrecoverable(
                reason = reason,
                action = action,
                path = failure.path,
                sizeBytes = failure.sizeBytes,
            )
        }
        return FontInstallState.Retriable(
            reason = reason,
            prerequisiteAction = action,
            retryAction = FontInstallAction.RETRY,
            path = failure.path,
            sizeBytes = failure.sizeBytes,
            retryCount = nextCount,
        )
    }

    /**
     * 对一批安装失败聚合：同原因（或同拒绝原因）多条去重合并，回报每条原因的条数。
     *
     * @param inputs 本批失败输入；原列表不被修改。
     * @return 聚合结果，分组按 [REASON_PRIORITY] 稳定排列，组内路径字典序去重。
     */
    fun aggregate(inputs: List<FontInstallFailure>): FontInstallAggregate {
        val grouped = LinkedHashMap<GroupKey, MutableList<FontInstallFailure>>()
        for (failure in inputs) {
            val key = keyOf(failure)
            grouped.getOrPut(key) { mutableListOf() }.add(failure)
        }

        val groups = grouped.entries
            .sortedWith(compareBy({ slotOf(it.key) }))
            .map { (key, list) -> toGroup(key, list) }

        return FontInstallAggregate(groups = groups, total = inputs.size)
    }

    /**
     * 对一个可重试状态推进一次重试计数；不可恢复 / 已分类 / 拒绝状态不重试，原样返回。
     */
    fun retry(state: FontInstallState): FontInstallState = when (state) {
        is FontInstallState.Retriable -> {
            val nextCount = state.retryCount + 1
            if (nextCount > FontInstallThresholds.MAX_RETRY_COUNT) {
                FontInstallState.Unrecoverable(
                    reason = state.reason,
                    action = state.prerequisiteAction,
                    path = state.path,
                    sizeBytes = state.sizeBytes,
                )
            } else {
                state.copy(retryCount = nextCount)
            }
        }
        is FontInstallState.Unrecoverable -> state
        is FontInstallState.Classified -> state
        is FontInstallState.Rejected -> state
    }

    /** 聚合分组键：合法原因按原因分，非法输入按拒绝原因分；两类不混并。 */
    private sealed interface GroupKey

    private data class ByReason(val reason: FontInstallReason) : GroupKey

    private data class ByReject(val reject: FontInstallRejectReason) : GroupKey

    /** 与分类器同一套拒绝闸顺序，保证分组键与单条分类结果一致。 */
    private fun keyOf(failure: FontInstallFailure): GroupKey = when {
        failure.path.isBlank() -> ByReject(FontInstallRejectReason.EMPTY_PATH)
        failure.sizeBytes <= 0L -> ByReject(FontInstallRejectReason.NON_POSITIVE_SIZE)
        failure.reason == null -> ByReject(FontInstallRejectReason.UNKNOWN_REASON)
        else -> ByReason(failure.reason)
    }

    /** 排序槽位：合法原因按优先级下标，拒绝分组排在全部合法原因之后。 */
    private fun slotOf(key: GroupKey): Int = when (key) {
        is ByReason -> REASON_PRIORITY.indexOf(key.reason)
        is ByReject -> REASON_PRIORITY.size + key.reject.ordinal
    }

    /** 把同组输入折成一个分组；可重试组按条数折算累计次数，达上限转不可恢复。 */
    private fun toGroup(
        key: GroupKey,
        list: List<FontInstallFailure>,
    ): FontInstallGroup {
        val paths = list.map { it.path }.distinct().sorted()
        val representative = list.first()
        val state = when (key) {
            is ByReason -> classify(representative, retryCount = list.size - 1)
            is ByReject -> classify(representative)
        }
        return FontInstallGroup(
            state = state,
            reason = (key as? ByReason)?.reason,
            rejectReason = (key as? ByReject)?.reject,
            count = list.size,
            paths = paths,
        )
    }
}

/**
 * 聚合分组结果：同原因多条失败合并为一组，携带分类状态、条数与去重后的路径清单。
 */
data class FontInstallGroup(
    /** 该组代表状态（由组内首条输入分类得出）。 */
    val state: FontInstallState,
    /** 合法原因；拒绝组为 null。 */
    val reason: FontInstallReason?,
    /** 拒绝原因；合法分组为 null。 */
    val rejectReason: FontInstallRejectReason?,
    /** 该组命中的失败条数（含重复路径）。 */
    val count: Int,
    /** 去重并字典序排列后的路径清单。 */
    val paths: List<String>,
)

/**
 * 整批聚合结果：分组清单稳定有序，[total] 为输入总数（含被拒绝的非法输入）。
 */
data class FontInstallAggregate(
    val groups: List<FontInstallGroup>,
    val total: Int,
)
