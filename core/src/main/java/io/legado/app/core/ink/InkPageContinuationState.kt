package io.legado.app.core.ink

/**
 * 墨迹「跨页续写与页底剪切」状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕一笔落墨在画板上从本页画到页底边界后，被切成「本页段」与「下一页段」：
 * 切点按相邻两点线性插值算出，两段各保留该插值端点；下一页段带回续画标记与来源笔 id，
 * 供上层在新页起笔时接续原笔。本件只定义笔迹模型、页界模型、封闭状态与阈值配置，
 * 不碰 `Canvas`、不建 `Path`、不读时钟、不接平台随机源，几何切分归 [InkPageSplitter]。
 *
 * 〔分工划界〕轨迹采样抽稀归 [InkStrokeSampler]，几何平滑归 [StrokeSmoother]，橡皮命中切段归
 * [InkEraser]；本件只管「笔迹在页底越界后被切分为本页段与下一页段、跨页段带来源笔 id 与
 * 续画标记、页边界裁剪不改变笔迹形状」，不重复上游采样与擦除口径。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；页高非法、页顶负值、坐标非有限、空笔迹各落显式
 * 拒绝分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [InkContinuationConfig]，
 * 改口径只动这一处。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 跨页续写阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时只改本类。
 */
data class InkContinuationConfig(
    /** 越界容差（坐标单位）：点的绝对 y ≥ 页底 + 容差 判越界；容差以内仍算本页。 */
    val overflowTolerance: Float = DEFAULT_OVERFLOW_TOLERANCE,
    /** 最小段点数：切出的下一页段原始点数小于此值时短尾并入前段，不单独成段。 */
    val minSegmentPoints: Int = DEFAULT_MIN_SEGMENT_POINTS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkContinuationConfig = InkContinuationConfig()

        /**
         * 越界容差兜底 0.0 坐标单位：`docs/落文-规格切片/切片-12-画板InkSlate.md` 与
         * `docs/落文-设计规格.md:439` 仅给「按页绑定笔迹」的存储口径，未给页底收边余量；取 0.0
         * 即页底为闭边界——绝对 y ≥ 页顶 + 页高即判越界，与任务书页界口径一致。容差字段保留，
         * 供 B 段接线按笔宽收边调档，不在实现里自拟余量。
         */
        const val DEFAULT_OVERFLOW_TOLERANCE: Float = 0.0f

        /**
         * 最小段点数兜底 2：规格未给跨页尾段的成段下限；取 2 表示下一页段至少保留「插值端点 +
         * 一个原始越界点」，单点尾段没有可续画的几何走向，并入前段保留，不裁成孤点。
         */
        const val DEFAULT_MIN_SEGMENT_POINTS: Int = 2
    }
}

/**
 * 一个跨页判定用的笔迹点；x / y 均为有限标量，非有限点不进入本类型。
 *
 * 〔为什么存在〕把页界比较所需的最小坐标绑成不可变值，状态机只在本类型上传递，不泄露可变列表。
 */
data class InkContinuationPoint(
    /** 横坐标（坐标单位）；必为有限值。 */
    val x: Float,
    /** 纵坐标（绝对坐标单位，向下为正）；必为有限值。 */
    val y: Float,
)

/**
 * 一条待跨页判定的笔迹：稳定 id + 保序点序列。
 *
 * 〔为什么存在〕切分后下一页段需要按原笔 id 配对回原笔；点序即落笔顺序，页底切分严格按此序。
 *
 * @param id 笔迹稳定标识；切分结论原样回带，供上层配对原笔。
 * @param points 点序列；顺序即落笔顺序，切分严格按此序，不做重排。
 */
data class InkContinuationStroke(
    val id: String,
    val points: List<InkContinuationPoint>,
)

/**
 * 一页的页界模型：页顶偏移 + 页高；页底 = 页顶偏移 + 页高（绝对 y 口径）。
 *
 * 〔为什么存在〕把切分判定的几何边界绑成不可变值；页高必须严格为正、页顶偏移不得为负，
 * 非法页界落拒绝态，不在切分器内静默夹取。
 *
 * @param pageHeight 页高（坐标单位）；必须有限且严格大于 0。
 * @param pageTopOffset 页顶相对画布原点的纵向偏移（坐标单位）；必须有限且 ≥ 0。
 */
data class InkPageBounds(
    val pageHeight: Float,
    val pageTopOffset: Float,
) {
    /** 页底绝对纵坐标 = 页顶偏移 + 页高；供切分器做越界比较。 */
    val bottomY: Float get() = pageTopOffset + pageHeight
}

/** 拒绝态原因码；每一条对应一条独立准入分支，不共用一条笼统失败。 */
enum class ContinuationRejectReason {

    /** 页高非有限、≤ 0；页界不成立，本笔不做页底切分。 */
    PAGE_HEIGHT_INVALID,

    /** 页顶偏移非有限或为负；页界起点非法。 */
    PAGE_TOP_INVALID,

    /** 笔迹点坐标为 NaN / ±Infinity 等非有限值；页界比较无意义。 */
    NON_FINITE_COORD,

    /** 笔迹点序列为空；无可判定落点，不允许静默保留或静默丢弃。 */
    EMPTY_STROKE,
}

/**
 * 跨页续写事件；封闭分支，纯函数裁决器按事件对一条笔迹做页底切分判定。
 */
sealed class ContinuationEvent {

    /**
     * 页界探针事件：在给定页界上判定一条笔迹是否越界、是否需要切成两段；同一探针重复作用于
     * 同一笔迹结果幂等。
     *
     * @param stroke 待判定笔迹；空序列 / 非有限坐标落对应拒绝态。
     * @param bounds 页界（页高 + 页顶偏移）；页高非正 / 页顶负值落对应拒绝态。
     */
    data class PageProbe(
        val stroke: InkContinuationStroke,
        val bounds: InkPageBounds,
    ) : ContinuationEvent()
}

/**
 * 跨页续写结论（sealed 四分支；每个边界态都带非空原因码 / 点数 / 点列，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽四分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class ContinuationState {

    /**
     * 未越界态：全部落点都在本页页界以内，原笔整笔保留；[strokeId] 回带原笔 id。
     *
     * @param strokeId 原笔 id，与 [InkContinuationStroke.id] 对应。
     * @param points 本页保留点列；顺序与落笔顺序一致，未做裁剪重排。
     */
    data class OnPage(
        val strokeId: String,
        val points: List<InkContinuationPoint>,
    ) : ContinuationState()

    /**
     * 已切分态：部分落点越过页底，笔迹切成本页段与下一页段；两段在插值端点处相接，页边界裁剪
     * 不改变笔迹走向。下一页段带续画标记 [continuation] 与来源笔 id [originalStrokeId]。
     *
     * @param originalStrokeId 被切分的来源笔 id，与 [InkContinuationStroke.id] 对应。
     * @param currentPagePoints 本页段点列；末点为页底插值端点。
     * @param nextPagePoints 下一页段点列；首点为同一插值端点，供新页接续原笔起画。
     * @param continuation 续画标记：下一页段为原笔跨页延续时恒为 `true`，供上层配对续笔。
     * @param overflowCount 越过页底的原始点数（不含插值端点）；用于留痕与对账。
     */
    data class Split(
        val originalStrokeId: String,
        val currentPagePoints: List<InkContinuationPoint>,
        val nextPagePoints: List<InkContinuationPoint>,
        val continuation: Boolean,
        val overflowCount: Int,
    ) : ContinuationState() {

        /** 本页段点数；等于 [currentPagePoints] 大小，便于上层不取段列直接计数。 */
        val currentPageCount: Int get() = currentPagePoints.size

        /** 下一页段点数；等于 [nextPagePoints] 大小，便于上层不取段列直接计数。 */
        val nextPageCount: Int get() = nextPagePoints.size
    }

    /**
     * 已越界拒绝态：起笔即在页界之外（本页无可保留段），整笔属后续页；[overflowCount] 为越界
     * 点数，[detail] 非空带定位说明。本件不把整笔硬裁进本页，交由上层按后续页接线。
     *
     * @param strokeId 原笔 id。
     * @param overflowCount 落在页界之外的点数。
     * @param detail 非空定位说明，带页界与首点坐标。
     */
    data class OverflowRejected(
        val strokeId: String,
        val overflowCount: Int,
        val detail: String,
    ) : ContinuationState()

    /**
     * 拒绝态：准入 / 输入非法；[detail] 非空带定位说明，供上层留痕。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或原笔 id。
     */
    data class Rejected(
        val reason: ContinuationRejectReason,
        val detail: String,
    ) : ContinuationState()
}
