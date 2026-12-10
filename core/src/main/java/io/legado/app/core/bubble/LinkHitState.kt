package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 气泡内多区间点击命中判定的阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md:18` 只给 Provider 间识别优先级
 * （纪年 → 典故 → 人名 → 地名 → 多字词 → 单字），未给气泡内子区间的可点热区尺寸；
 * 仓内既有热区口径见 `app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:182`
 * `HIT_ZONE_SIDE_DP = 48f`（48dp 下限）。本件按派单口径取抽象单位 44：core 内核不做 dp 换算，
 * 实际宽高由上层排版层注入抽象单位；B 段接线若规格补热区尺寸，只改本常量。
 */
object LinkHitBudget {

    /**
     * 最小可点边长（抽象单位）：区间宽或高低于此值落 [LinkHitState.TooSmall]。
     * 兜底理由：规格切片未给可点热区下限；取 44（Android 无障碍常用 44dp 量级，介于仓内
     * 既有 48dp 与更小字内联区间之间），纯内核不绑定 dp 密度换算。
     */
    const val MIN_TAP_UNITS: Int = 44
}

/**
 * 气泡内可点区间类型：链接 / 引用 / 强调三类子目标；优先级序由 [priority] 收口。
 *
 * 〔口径划界〕本枚举管「气泡正文内叠加的子区间点哪个」，与切片-02:18 的 Provider 识别优先级
 * （决定弹哪种气泡）是两条轴：那条跨 Provider 选词，本件在已弹出气泡内对子区间定落点。
 */
enum class HitRegionType(val wire: String, val priority: Int) {

    /** 外部 / 内文链接（跳转 URL、章节、条目）；优先级最高。 */
    LINK("链接", 0),

    /** 引用出处（书名、篇目、注释回指）；优先级次于链接。 */
    REFERENCE("引用", 1),

    /** 强调标注（加粗、着重、典故下划线词）；优先级最低。 */
    EMPHASIS("强调", 2),
}

/**
 * 一条气泡内可点区间（不可变纯数据；由上层排版 / 标注层注入，本件不做分词与几何排布）。
 *
 * 〔偏移口径〕[start] 含、[end] 含，均为正文偏移；点击点正好落在起点或止点上算命中。
 * [width] / [height] 为排版层测得的抽象单位边长，供最小可点尺寸判定；内核不做像素换算。
 *
 * @param start 区间起点偏移（含）；< 0 判非法区间。
 * @param end 区间止点偏移（含）；小于 [start] 判非法区间。
 * @param type 区间类型（链接 / 引用 / 强调）。
 * @param target 目标标识（URL、条目主键、出处编号等）；空白判拒绝。
 * @param width 区间实测宽（抽象单位）；< [LinkHitBudget.MIN_TAP_UNITS] 尺寸不足。
 * @param height 区间实测高（抽象单位）；同上。
 */
data class HitRegion(
    val start: Int,
    val end: Int,
    val type: HitRegionType,
    val target: String,
    val width: Int,
    val height: Int,
) {

    /** 区间字符长度（含两端）；同类型并列时取更短者为更精确命中。 */
    val length: Int get() = end - start + 1

    /** 点击点是否落在区间内（含起点、含止点）。 */
    fun contains(point: Int): Boolean = point in start..end

    /** 区间结构是否合法：两端非负、起点不大于止点、目标标识非空白。 */
    fun isValid(): Boolean = start >= 0 && end >= start && target.isNotBlank()
}

/** 拒绝态原因码：区间结构非法与目标空白分档，便于上层按码分流，不共用一条笼统失败。 */
enum class LinkHitRejectReason {

    /** 起止偏移非法（负偏移，或起点大于止点）。 */
    INTERVAL_INVALID,

    /** 目标标识为空白（空串 / 纯空白），无可跳转对象。 */
    TARGET_BLANK,
}

/**
 * 点击命中状态机事件；封闭分支，上层按事件驱动 [LinkHitResolver] 推进判定。
 */
sealed class LinkHitEvent {

    /**
     * 一次点击查询：给出正文偏移点；区间清单由解析入口参数传入，事件只携带点击位置。
     *
     * @param point 点击点在正文中的偏移；落在所有区间外落无命中态。
     */
    data class Tap(val point: Int) : LinkHitEvent()
}

/**
 * 点击命中密封结论（sealed 五分支；边界态各带非空原因或候选清单，禁 `null` 兜底、禁静默取一）。
 *
 * 上层 `when(state)` 须穷尽五分支：歧义态必须列候选清单交用户 / 上层选择，不允许在解析层
 * 静默挑第一条；尺寸不足态保留候选，不丢弃。
 */
sealed class LinkHitState {

    /**
     * 无命中：候选清单为空，或点击点未落在任何合法区间内。
     *
     * @param reason 无命中原因留痕；非空。
     */
    data class NoHit(val reason: String) : LinkHitState()

    /**
     * 唯一命中：按类型优先级 → 同类型更短区间 → 起点更小者收口后，唯一胜出的区间。
     *
     * @param region 胜出区间（类型与目标标识随附）。
     */
    data class Hit(val region: HitRegion) : LinkHitState()

    /**
     * 命中歧义：多条候选在类型、区间长度、起点上全部并列，解析层不替选；候选按优先级序排列。
     *
     * @param candidates 并列候选清单（按类型优先级 → 长度 → 起点 → 目标字典序排定）；非空。
     */
    data class Ambiguous(val candidates: List<HitRegion>) : LinkHitState()

    /**
     * 尺寸不足：命中区间的实测宽或高低于最小可点阈值；候选保留不丢弃，提示放大后再点。
     *
     * @param candidates 命中但尺寸不足的候选（已按优先级序排定）；非空。
     * @param actualWidth 首位候选实测宽（抽象单位）。
     * @param actualHeight 首位候选实测高（抽象单位）。
     * @param minUnits 本次判定使用的最小可点边长阈值（回源 [LinkHitBudget.MIN_TAP_UNITS]）。
     */
    data class TooSmall(
        val candidates: List<HitRegion>,
        val actualWidth: Int,
        val actualHeight: Int,
        val minUnits: Int,
    ) : LinkHitState()

    /**
     * 拒绝：输入区间本身非法（起止非法 / 目标空白）；不补默认目标结论。
     *
     * @param reason 拒绝原因码。
     * @param message 非法定位说明留痕；非空。
     * @param rejected 被拒区间清单；可回源是哪一条因何出局。
     */
    data class Rejected(
        val reason: LinkHitRejectReason,
        val message: String,
        val rejected: List<HitRegion>,
    ) : LinkHitState()
}
