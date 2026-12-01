package io.legado.app.core.compute

/**
 * 排版结果缓存的键构造与失效决策契约（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：命中与否、未命中原因、超限淘汰次序，都是给定「章节 id + 内容版本 +
 * 排版几何 + 字体族 + 语言方向」后的纯规则判定；不持有 `Paint`、不读时钟与全局状态，
 * 不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸 check-core-purity.py 判红）。
 * 缓存表落地、LRU 链表、序列化与 UI 接线归后续单，本件只出四类决策数据。
 *
 * 〔键口径〕任一字段变化旧结果都不可复用；版本递增表示正文已改、整体作废；版本回退属
 * 信号非法，拒绝命中。键不可变，[LayoutCacheKey.fingerprint] 为确定性串供表键与回源。
 *
 * 〔边界口径〕字号 0、版心宽高 0、行距非正、id / 字体族空白、容量 0、批量超限落
 * [LayoutCacheDecision.InsufficientData]；脏标记、字段漂移、版本递增落 [Miss] 并写明
 * 原因；禁 `null` 兜底、禁静默复用旧排版、禁猜默认几何。
 */
object LayoutCacheContract {

    /**
     * 缓存容量下限（条目数，含本阈值合法）。
     *
     * 依据：容量 0 无法容纳条目，属配置非法；阈值集中此处定义，分支不散落魔法容量数。
     */
    const val MIN_CACHE_CAPACITY: Int = 1

    /**
     * 单次批量淘汰决策允许的最大键数。
     *
     * 依据：一次带上百键多为批量预取越界；上限先挡住批量异常，超出走超限分支并报本批
     * 数量，由上层拆批再决。
     */
    const val MAX_BATCH_KEYS: Int = 64

    /**
     * 由请求规格构造缓存键（纯字段拷贝；合法性校验归 [resolve] / [planEviction]）。
     *
     * 为什么单独拆出：键稳定性与指纹核对需在不落决策时独立构造同规格键。
     */
    fun buildKey(spec: LayoutCacheSpec): LayoutCacheKey = LayoutCacheKey(
        chapterId = spec.chapterId,
        contentVersion = spec.contentVersion,
        fontSize = spec.fontSize,
        lineSpacing = spec.lineSpacing,
        contentWidth = spec.contentWidth,
        contentHeight = spec.contentHeight,
        fontFamily = spec.fontFamily,
        textDirection = spec.textDirection,
    )

    /**
     * 对一次排版请求出缓存命中决策。
     *
     * 校验顺序：字段缺失闸 → 几何闸（字号 / 行距 / 版心宽高）→ 容量闸 → 版本回退闸 →
     * 脏标记闸 → 空位闸 → 逐字段漂移比对。非法维度落封闭 sealed 分支，禁 `null` 兜底。
     *
     * @param spec 本次排版请求快照。
     * @param stored 命中位现存条目；`null` 表示空位未命中。
     * @param snapshot 全量快照：容量与 LRU 序（头最久未用，尾最近使用）。
     */
    fun resolve(
        spec: LayoutCacheSpec,
        stored: LayoutCacheEntry?,
        snapshot: CacheSnapshot,
    ): LayoutCacheDecision {
        // 键字段缺失闸：章节 id 定位不到章节，字体族空白定位不到字形谱系，二者都不足以成键。
        if (spec.chapterId.isBlank()) {
            return LayoutCacheDecision.InsufficientData(
                "键字段缺失：章节 id 为空白，无法定位章节排版条目；须上层回传有效章节 id",
            )
        }
        if (spec.fontFamily.isBlank()) {
            return LayoutCacheDecision.InsufficientData(
                "键字段缺失：字体族为空白，无法定位字形谱系；须上层回传有效字体族标识",
            )
        }
        // 几何合法性闸：字号 / 行距 / 版心宽高任一非正，排版几何非法，不可复用任何旧结果。
        if (spec.fontSize <= 0f) {
            return LayoutCacheDecision.InsufficientData(
                "字号为 ${spec.fontSize}（≤ 0），字身占格无定义；须上层回传有效正字号",
            )
        }
        if (spec.lineSpacing <= 0f) {
            return LayoutCacheDecision.InsufficientData(
                "行距系数为 ${spec.lineSpacing}（≤ 0），行高无定义；须上层回传正行距系数",
            )
        }
        if (spec.contentWidth <= 0f) {
            return LayoutCacheDecision.InsufficientData(
                "版心宽为 ${spec.contentWidth}（≤ 0），横向无可用版心；须上层回传有效版心宽",
            )
        }
        if (spec.contentHeight <= 0f) {
            return LayoutCacheDecision.InsufficientData(
                "版心高为 ${spec.contentHeight}（≤ 0），纵向无可用版心；须上层回传有效版心高",
            )
        }
        // 容量闸：容量低于下限属配置非法，决策不成立。
        if (snapshot.capacity < MIN_CACHE_CAPACITY) {
            return LayoutCacheDecision.InsufficientData(
                "缓存容量为 ${snapshot.capacity}（< ${MIN_CACHE_CAPACITY}），配置非法；" +
                    "须上层回传正容量",
            )
        }

        val requestKey = buildKey(spec)

        // 版本回退闸：请求版本低于现存条目版本，属正文信号倒流，拒绝按旧条目命中。
        if (stored != null && spec.contentVersion < stored.key.contentVersion) {
            return LayoutCacheDecision.InsufficientData(
                "版本回退拒绝：请求版本 ${spec.contentVersion} 低于现存条目版本 " +
                    "${stored.key.contentVersion}，正文信号倒流；须上层核对版本来源后再排",
            )
        }

        // 脏标记闸：请求侧待重排，或现存条目已被标记脏，旧结果一律不可复用。
        if (spec.dirty) {
            return LayoutCacheDecision.Miss(
                key = requestKey,
                reason = "脏标记失效：请求侧标记待重排，现存排版结果不得复用；须按新请求重排",
            )
        }
        if (stored != null && stored.dirty) {
            return LayoutCacheDecision.Miss(
                key = requestKey,
                reason = "脏标记失效：缓存条目已被标记脏（章节内容或排版规格已变更）；须重排后回填",
            )
        }

        // 空位闸：该键从未落缓存，不存在可命中条目。
        if (stored == null) {
            return LayoutCacheDecision.Miss(
                key = requestKey,
                reason = "缓存空位：该章节本键尚未落排版缓存；须现排一次后回填条目",
            )
        }

        // 逐字段漂移比对：定位第一个不一致字段作为未命中原因，便于上层按维度失效。
        val drift = driftReason(stored.key, requestKey)
        if (drift != null) {
            return LayoutCacheDecision.Miss(key = requestKey, reason = drift)
        }

        return LayoutCacheDecision.Hit(entry = stored)
    }

    /**
     * 对一批待入条目出 LRU 淘汰决策。
     *
     * 校验顺序：容量闸 → 批量上限闸 → 余量判定。未超容量返回空键表；超容量按 LRU 序
     * （头最久未用）从头淘汰溢出量条目。
     *
     * @param capacity 缓存容量（条目数）；小于 [MIN_CACHE_CAPACITY] 非法。
     * @param entries 现存条目（LRU 序：头最久未用，尾最近使用）。
     * @param incomingKeys 本批待入键；超 [MAX_BATCH_KEYS] 属批量超限。
     */
    fun planEviction(
        capacity: Int,
        entries: List<LayoutCacheEntry>,
        incomingKeys: List<LayoutCacheKey>,
    ): LayoutCacheDecision {
        if (capacity < MIN_CACHE_CAPACITY) {
            return LayoutCacheDecision.InsufficientData(
                "缓存容量为 ${capacity}（< ${MIN_CACHE_CAPACITY}），配置非法；须上层回传正容量",
            )
        }
        if (incomingKeys.size > MAX_BATCH_KEYS) {
            return LayoutCacheDecision.InsufficientData(
                "批量超限：本批 ${incomingKeys.size} 个键超过单次决策上限 ${MAX_BATCH_KEYS}；" +
                    "须上层拆批后再决淘汰",
            )
        }

        val afterCount = entries.size + incomingKeys.size
        if (afterCount <= capacity) {
            return LayoutCacheDecision.Evicted(
                keys = emptyList(),
                reason = "容量未满：现存 ${entries.size} + 待入 ${incomingKeys.size} ≤ 容量 " +
                    "${capacity}，无需 LRU 淘汰",
            )
        }

        val overflow = afterCount - capacity
        val evicted = entries.take(overflow)
        return LayoutCacheDecision.Evicted(
            keys = evicted.map { it.key },
            reason = "LRU 淘汰：现存 ${entries.size} + 待入 ${incomingKeys.size} 超容量 " +
                "${capacity}，按最久未用序淘汰 ${evicted.size} 条",
        )
    }

    /**
     * 逐字段比对两个键，返回首个不一致字段的中文原因；全等返回 `null`。
     * 顺序：章节 id → 版本 → 字号 → 行距 → 版心 → 字体族 → 方向；版本递增单独成句。
     */
    private fun driftReason(stored: LayoutCacheKey, request: LayoutCacheKey): String? {
        if (stored.chapterId != request.chapterId) {
            return "章节 id 不一致：现存「${stored.chapterId}」，请求「${request.chapterId}」；" +
                "跨章条目不可复用"
        }
        if (stored.contentVersion != request.contentVersion) {
            if (request.contentVersion > stored.contentVersion) {
                return "内容版本递增：现存版本 ${stored.contentVersion}，请求版本 " +
                    "${request.contentVersion}，旧排版随正文变更作废"
            }
            // 回退已在 resolve 闸口拒绝；此处仅防御性兜底，理论上不可达。
            return "内容版本回退：现存版本 ${stored.contentVersion}，请求版本 " +
                "${request.contentVersion}，信号倒流不可复用"
        }
        if (stored.fontSize != request.fontSize) {
            return "字号变化：现存 ${stored.fontSize}px，请求 ${request.fontSize}px；" +
                "字身占格改变，分页结果不可复用"
        }
        if (stored.lineSpacing != request.lineSpacing) {
            return "行距变化：现存 ${stored.lineSpacing}，请求 ${request.lineSpacing}；" +
                "行高排布改变，分页结果不可复用"
        }
        if (stored.contentWidth != request.contentWidth ||
            stored.contentHeight != request.contentHeight
        ) {
            return "版心变化：现存 ${stored.contentWidth}×${stored.contentHeight}，" +
                "请求 ${request.contentWidth}×${request.contentHeight}；版心几何改变，" +
                "折行分页结果不可复用"
        }
        if (stored.fontFamily != request.fontFamily) {
            return "字体族变化：现存「${stored.fontFamily}」，请求「${request.fontFamily}」；" +
                "字形度量谱系改变，排版结果不可复用"
        }
        if (stored.textDirection != request.textDirection) {
            return "语言方向变化：现存 ${stored.textDirection}，请求 ${request.textDirection}；" +
                "行序列序改变，翻页结构不可复用"
        }
        return null
    }
}

/**
 * 语言方向：排版行序 / 列序口径，作为缓存键字段参与一致性判定。
 *
 * 为什么入键：横排左起、横排右起、竖排的行序列序互不相同，方向变了翻页结构整体作废，
 * 不能与字号 / 行距共用一个「规格变化」原因而不区分。
 */
enum class TextDirection {
    /** 横排左起（现代汉语常规）。 */
    Ltr,

    /** 横排右起（右行文字与仿古横排）。 */
    Rtl,

    /** 竖排右起左行（古籍 / 传统版式）。 */
    Vertical,
}

/**
 * 排版请求快照（不可变纯数据；判定函数只读它，不就地改字段）。
 *
 * @param chapterId 章节标识；空白属键字段缺失。
 * @param contentVersion 正文版本号；递增表示正文已改，低于现存条目属回退非法。
 * @param fontSize 字号（px）；非正数几何非法。@param lineSpacing 行距系数（1.0 单倍字身高）；非正数非法。
 * @param contentWidth 版心宽（px）；非正数非法。@param contentHeight 版心高（px）；非正数非法。
 * @param fontFamily 字体族标识；空白属键字段缺失。@param textDirection 语言方向。
 * @param dirty 请求侧脏标记；为真时现存结果一律不可复用。
 */
data class LayoutCacheSpec(
    val chapterId: String,
    val contentVersion: Long,
    val fontSize: Float,
    val lineSpacing: Float,
    val contentWidth: Float,
    val contentHeight: Float,
    val fontFamily: String,
    val textDirection: TextDirection,
    val dirty: Boolean,
)

/**
 * 排版缓存键（不可变；逐字段参与一致性判定，全等方可命中）。
 *
 * @param chapterId 章节标识。@param contentVersion 正文版本号。@param fontSize 字号（px）。
 * @param lineSpacing 行距系数。@param contentWidth 版心宽（px）。@param contentHeight 版心高（px）。
 * @param fontFamily 字体族标识。@param textDirection 语言方向。
 */
data class LayoutCacheKey(
    val chapterId: String,
    val contentVersion: Long,
    val fontSize: Float,
    val lineSpacing: Float,
    val contentWidth: Float,
    val contentHeight: Float,
    val fontFamily: String,
    val textDirection: TextDirection,
) {

    /**
     * 确定性指纹串：字段顺序固定、同规格同串，供表键与回源核对；不参与命中判定本身。
     */
    val fingerprint: String
        get() = "chap=$chapterId|ver=$contentVersion|font=$fontSize|gap=$lineSpacing|" +
            "w=$contentWidth|h=$contentHeight|fam=$fontFamily|dir=$textDirection"
}

/**
 * 现存缓存条目（不可变；LRU 次序由 [CacheSnapshot.entries] 位置表达，条目内不存访问戳）。
 *
 * @param key 条目对应缓存键。
 * @param dirty 条目脏标记；为真时条目虽在表内，但结果已不可复用。
 */
data class LayoutCacheEntry(
    val key: LayoutCacheKey,
    val dirty: Boolean,
)

/**
 * 全量缓存快照（不可变纯数据；淘汰决策只读它）。
 *
 * @param capacity 缓存容量（条目数）；小于 [LayoutCacheContract.MIN_CACHE_CAPACITY] 非法。
 * @param entries 现存条目 LRU 序：头 = 最久未用，尾 = 最近使用；淘汰从头取。
 */
data class CacheSnapshot(
    val capacity: Int,
    val entries: List<LayoutCacheEntry>,
)

/**
 * 缓存决策封闭结果：命中 / 未命中 / 淘汰 / 数据不足 四态互斥，禁 `null`。
 *
 * 未命中与数据不足均带非空原因；淘汰态带被淘汰键表。视觉样式、回填时机与表结构不在
 * 本件，归落地层与 UI 接线另单。
 */
sealed class LayoutCacheDecision {

    /**
     * 命中：键全等、版本一致、两侧均未标脏，现存条目可直接复用。
     *
     * @param entry 可复用的现存条目。
     */
    data class Hit(
        val entry: LayoutCacheEntry,
    ) : LayoutCacheDecision()

    /**
     * 未命中：键空位、脏标记失效或字段漂移；[reason] 写明为什么不可复用。
     *
     * @param key 本次请求构造的键。
     * @param reason 未命中原因（中文短句，含现存 / 请求取值与处置方向，可直接展示核对）。
     */
    data class Miss(
        val key: LayoutCacheKey,
        val reason: String,
    ) : LayoutCacheDecision()

    /**
     * 淘汰：超容量后按 LRU 序出局的键表；容量未满时 [keys] 为空表并注明无需淘汰。
     *
     * @param keys 被淘汰条目键（LRU 最久未用序）；无需淘汰时为空表。
     * @param reason 淘汰依据（中文短句，含现存 / 待入 / 容量 / 淘汰数）。
     */
    data class Evicted(
        val keys: List<LayoutCacheKey>,
        val reason: String,
    ) : LayoutCacheDecision()

    /**
     * 数据不足 / 规格非法：字段缺失、几何非正、容量非法、版本回退、批量超限；
     * 上层须先补数据或拆批再决策，不得猜默认值兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : LayoutCacheDecision()
}
