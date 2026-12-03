package io.legado.app.core.ink

/**
 * 画板「框选命中」状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕对一批已落墨笔迹做拖拽框选：给定一个选框矩形与命中策略，逐笔按包围盒做几何命中，
 * 回报命中笔画键列表与按策略计数。本件只算矩形与包围盒的纯几何关系，不碰 `Canvas`、不建 `Path`、
 * 不读系统时钟、不接平台随机源，选中后的高亮、移动、删除由上层接线另单。
 *
 * 〔分工划界〕图层归属 / 显隐归 [InkLayerMachine]（图层模型域），单笔画起收笔锋剖面归 render 侧
 * `InkStrokeSnapshot`，撤销 / 重做栈归 [UndoStackMachine]；本件只管「选框与笔迹包围盒是否命中、
 * 命中哪些键、按哪套策略计数」，不持有图层、不持有撤销栈、不改写任何一笔的轨迹。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；框选退化、笔画集为空、坐标越界、点数为零、
 * 笔画数超上限各落显式拒绝分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在
 * [InkMarqueeConfig]，改口径只动这一处。core 侧不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。
 */

/**
 * 框选命中阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时只改本类。
 */
data class InkMarqueeConfig(
    /** 坐标合法上界（含）：选框与笔迹点横纵坐标超过此值落坐标越界拒绝态。 */
    val maxCoordinate: Float = DEFAULT_MAX_COORDINATE,
    /** 单次参与框选的笔迹条数上限；超出落笔画数超上限拒绝态。 */
    val maxStrokes: Int = DEFAULT_MAX_STROKES,
    /** 选框退化最小边长：宽或高不超过此值视为退化框（点选 / 线选无面积），落退化框拒绝态。 */
    val degenerateMinExtent: Float = DEFAULT_DEGENERATE_EXTENT,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkMarqueeConfig = InkMarqueeConfig()

        /**
         * 坐标上界兜底 4096 坐标当量：`docs/落文-规格切片/切片-12-画板InkSlate.md` 与
         * `docs/落文-规格切片/切片-08-性能红线.md` 均未给画布单边像素尺寸；借用 ink 契约内既有最大
         * 单边像素常量 `app/src/main/java/io/legado/app/ui/components/inkslate/contract/
         * InkExportPayload.kt:29` `MAX_SIDE = 4096` 作为本件坐标硬上界。core 坐标当量与 px / dp
         * 当量的换算由上层接线对齐，B 段若接入真实画布尺寸只改本常量。
         */
        const val DEFAULT_MAX_COORDINATE: Float = 4096f

        /**
         * 单次框选笔迹上限 300：锚 `docs/落文-设计规格.md:524` 性能预算表「300 笔 onDraw / 8ms」
         * 单帧工作集基线，框选批次规模不超过一帧可遍历的笔迹量级。注意 `docs/落文-设计规格.md:438`
         * 「撤销栈 300 笔」属撤销域（[UndoStackMachine] 容量口径），与本件批次闸是两条独立上限，
         * 不互相裁剪。
         */
        const val DEFAULT_MAX_STROKES: Int = 300

        /**
         * 退化最小边长兜底 0.0 坐标单位：规格未给框选最小面积 / 边长口径；选框语义是一块二维区域，
         * 宽或高 ≤ 0（含零宽、零高、角点顺序颠倒成负边长）即无面积，不参与命中判定，不把零宽框
         * 解释成「沿一条线选中」。
         */
        const val DEFAULT_DEGENERATE_EXTENT: Float = 0.0f
    }
}

/**
 * 一个笔迹采样点；x / y 均为有限标量且落在坐标合法区间内，非法点不进入本类型。
 *
 * 〔为什么存在〕把命中判定所需的最小坐标绑成不可变值，状态机只在本类型上传递，不泄露可变列表。
 */
data class InkMarqueePoint(
    /** 横坐标（坐标单位）；必为有限值且 ∈ [0, maxCoordinate]。 */
    val x: Float,
    /** 纵坐标（坐标单位）；必为有限值且 ∈ [0, maxCoordinate]。 */
    val y: Float,
)

/**
 * 一条笔迹采样点序列的轴对齐包围盒（AABB）；命中粗筛与策略判定都只在包围盒上做，不逐点展开折线。
 *
 * 〔为什么存在〕把「整笔落在选框内 / 与选框相交 / 中心点落框内」三类判定需要的极值坐标绑成不可变值，
 * 裁决器不再每笔重复求 min / max。
 */
data class InkMarqueeBBox(
    /** 包围盒最小横坐标。 */
    val minX: Float,
    /** 包围盒最小纵坐标。 */
    val minY: Float,
    /** 包围盒最大横坐标。 */
    val maxX: Float,
    /** 包围盒最大纵坐标。 */
    val maxY: Float,
) {
    /** 包围盒中心横坐标（minX 与 maxX 的中点）。 */
    val centerX: Float get() = (minX + maxX) / 2f

    /** 包围盒中心纵坐标（minY 与 maxY 的中点）。 */
    val centerY: Float get() = (minY + maxY) / 2f
}

/**
 * 一条待框选笔迹：稳定键 + 保序采样点序列；包围盒与点数由点序列派生。
 *
 * 〔为什么存在〕命中结论按键回报，上层据此配对原笔；点序即落笔顺序，本件不重排轨迹。
 *
 * @param id 笔迹稳定标识；命中结论原样回带，供上层配对原笔。
 * @param points 点序列；顺序即落笔顺序，包围盒由其极值派生，不做重排。
 */
data class InkMarqueeStroke(
    /** 笔迹稳定键；同批次内不得重复，命中列表按此键稳定排序。 */
    val id: String,
    /** 采样点序列；空序列落点数为零拒绝态，不进入包围盒派生。 */
    val points: List<InkMarqueePoint>,
) {
    /** 采样点数；等于 [points] 大小，便于上层不取点列直接计数。 */
    val pointCount: Int get() = points.size

    /**
     * 采样点序列的轴对齐包围盒；仅在点序列非空时有定义。裁决器先过点数闸再读本属性，空序列不会
     * 派生包围盒。
     */
    val boundingBox: InkMarqueeBBox
        get() {
            val first = points.first()
            var minX = first.x
            var minY = first.y
            var maxX = first.x
            var maxY = first.y
            for (point in points) {
                if (point.x < minX) minX = point.x
                if (point.y < minY) minY = point.y
                if (point.x > maxX) maxX = point.x
                if (point.y > maxY) maxY = point.y
            }
            return InkMarqueeBBox(minX, minY, maxX, maxY)
        }
}

/**
 * 框选矩形；四条边为不可变标量，判定按闭区间处理（边线上的点 / 包围盒边算命中）。
 *
 * @param left 选框左边界横坐标。
 * @param top 选框上边界纵坐标。
 * @param right 选框右边界横坐标；须 ≥ [left]。
 * @param bottom 选框下边界纵坐标；须 ≥ [top]。
 */
data class InkMarqueeRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** 框选命中策略封闭枚举；三档互斥，切换策略后同一批笔迹按新策略重算。 */
enum class InkMarqueeStrategy {

    /** 全包含：笔迹包围盒整体落在选框内部（含边线）才命中。 */
    FULLY_CONTAINED,

    /** 部分相交：笔迹包围盒与选框有任何重叠（含边线贴合）即命中。 */
    PARTIAL_INTERSECT,

    /** 中心点在内：包围盒中心落在选框内部（含边线）即命中。 */
    CENTER_INSIDE,
}

/** 拒绝态原因码；每一条对应一条独立准入分支，不共用一条笼统失败。 */
enum class InkMarqueeRejectReason {

    /** 选框宽或高不超过退化阈值（零宽 / 零高 / 负边长）；无面积，本批不做命中判定。 */
    DEGENERATE_BOX,

    /** 待选笔迹序列为空；无可判定对象，不允许静默返回空命中列表。 */
    EMPTY_STROKES,

    /** 选框坐标或笔迹点坐标为 NaN / ±Infinity，或超出坐标上界；几何比较无意义。 */
    COORD_OUT_OF_RANGE,

    /** 某条笔迹采样点序列为空；无可派生包围盒，不允许静默跳过。 */
    ZERO_POINTS,

    /** 待选笔迹条数超过批次上限；整批拒绝，不按上限裁掉靠后条目。 */
    TOO_MANY_STROKES,
}

/**
 * 框选事件；封闭分支，纯函数裁决器按事件对一批笔迹做命中判定。
 */
sealed class InkMarqueeEvent {

    /**
     * 框选事件：在 [rect] 选框内按 [strategy] 策略框选一批笔迹；同一选框重复作用于同一批笔迹结果幂等。
     *
     * @param rect 选框矩形；退化 / 越界落对应拒绝态。
     * @param strategy 命中策略；切换策略后整批按新策略重算。
     */
    data class SelectBox(
        val rect: InkMarqueeRect,
        val strategy: InkMarqueeStrategy,
    ) : InkMarqueeEvent()
}

/**
 * 框选结论（sealed 两分支；拒绝态带非空原因码与定位说明，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽两分支，不允许把拒绝态读成空命中列表，也不允许把空命中列表读成拒绝。
 */
sealed class InkMarqueeState {

    /**
     * 命中态：准入全部通过后按策略裁决得到的命中结果；无任何笔命中时 [hitStrokeIds] 为空表、
     * [hitStrokeCount] 记 0，这是合法结果而不是拒绝态。
     *
     * @param hitStrokeIds 命中笔迹键列表；按笔画键字典序稳定排列，不依赖 hash 序。
     * @param hitStrokeCount 命中笔数；等于 [hitStrokeIds] 大小，便于上层不取列表直接计数。
     * @param strategy 本次裁决所用策略；结论随策略回带，便于上层留痕。
     */
    data class Hit(
        val hitStrokeIds: List<String>,
        val hitStrokeCount: Int,
        val strategy: InkMarqueeStrategy,
    ) : InkMarqueeState()

    /**
     * 拒绝态：准入 / 输入非法；[detail] 非空带定位说明，供上层留痕。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或原笔 id。
     */
    data class Rejected(
        val reason: InkMarqueeRejectReason,
        val detail: String,
    ) : InkMarqueeState()
}
