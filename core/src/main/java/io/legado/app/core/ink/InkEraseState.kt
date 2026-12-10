package io.legado.app.core.ink

/**
 * 橡皮擦「命中判定 + 局部切段」状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕对一批待擦除笔迹做橡皮探针命中：逐点比较到探针中心的距离（平方距离，不开方），
 * 整笔全部落点落进半径才整笔擦除；仅部分命中时按命中点把笔迹切成若干连续保留段并保序，
 * 切出段数随结论回报。本件只算几何命中与分段，不碰 `Canvas`、不建 `Path`、不接平台随机源，
 * 着色与路径重绘由上层接线另单。
 *
 * 〔分工划界〕轨迹采样抽稀归 [InkStrokeSampler]，几何平滑归 [StrokeSmoother]，单笔画形态剖面归
 * render 侧 `InkStrokeSnapshot`；本件只管「橡皮半径命中笔迹点、整笔擦除 vs 局部切段、擦除后
 * 笔迹分裂成多段并保序」，不重复上游采样口径。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；半径非法、空笔迹、坐标非有限各落显式拒绝分支并带
 * 原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [InkEraseConfig]，改口径只动这一处。
 * core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 擦除阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时只改本类。
 */
data class InkEraseConfig(
    /** 半径合法下界（开区间）：半径须严格大于此值；等于 / 小于即落半径非法拒绝态。 */
    val minRadius: Float = DEFAULT_MIN_RADIUS,
    /** 半径合法上界（闭区间）：半径超过此值落半径非法拒绝态，防止橡皮放大到吞掉整屏。 */
    val maxRadius: Float = DEFAULT_MAX_RADIUS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkEraseConfig = InkEraseConfig()

        /**
         * 半径下界兜底 0.0：橡皮半径语义为长度，必须严格为正；切片-12 未给半径档位，取 0 为开区间
         * 下界，`radius <= 0` 一律拒绝，不把零半径解释成「只擦中心点」。
         */
        const val DEFAULT_MIN_RADIUS: Float = 0.0f

        /**
         * 半径上界兜底 26.4 坐标当量：`docs/落文-规格切片/切片-12-画板InkSlate.md:9` 仅保留橡皮功能
         * 条目，未给半径数值；取 UI 层既有口径乘积——线宽上限 `app/src/main/java/io/legado/app/ui/
         * components/inkslate/InkSlateModel.kt:65` `WIDTH_MAX = 12f` × 橡皮放大系数同文件 `:71`
         * `ERASER_RADIUS_FACTOR = 2.2f` = 26.4，core 坐标当量与 dp 当量的换算由上层接线对齐，
         * 本件只守相对量级上限。
         */
        const val DEFAULT_MAX_RADIUS: Float = 26.4f
    }
}

/**
 * 一个待擦除的笔迹坐标点；x / y 均为有限标量，非有限点不进入本类型。
 *
 * 〔为什么存在〕把命中判定所需的最小坐标绑成不可变值，状态机只在本类型上传递，不泄露可变列表。
 */
data class InkErasePoint(
    /** 横坐标（坐标单位）；必为有限值。 */
    val x: Float,
    /** 纵坐标（坐标单位）；必为有限值。 */
    val y: Float,
)

/**
 * 一条待擦除笔迹：稳定 id + 保序点序列 + 是否闭笔。
 *
 * 〔为什么存在〕局部切段后需要按原笔 id 回报分段来源；闭笔标记供上层接线判断切段后是否需要
 * 恢复首末闭合，本件只透传不重算。
 *
 * @param id 笔迹稳定标识；局部切段结论原样回带，供上层配对原笔。
 * @param points 点序列；顺序即落笔顺序，命中分段严格按此序切，不做重排。
 * @param closed 是否闭笔（首末点相连）；开笔折线取 `false`。
 */
data class InkEraseStroke(
    val id: String,
    val points: List<InkErasePoint>,
    val closed: Boolean = false,
)

/** 拒绝态原因码；每一条对应一条独立准入分支，不共用一条笼统失败。 */
enum class InkEraseRejectReason {

    /** 半径非有限、≤ 下界或超过上界；探针半径非法，本批不做命中判定。 */
    RADIUS_INVALID,

    /** 触点坐标或探针中心为 NaN / ±Infinity 等非有限值；距离比较无意义。 */
    NON_FINITE_COORD,

    /** 笔迹点序列为空；无可判定落点，不允许静默擦除或静默保留。 */
    EMPTY_STROKE,
}

/**
 * 擦除事件；封闭分支，纯函数裁决器按事件对一批笔迹做命中判定。
 */
sealed class InkEraseEvent {

    /**
     * 橡皮探针事件：在 (cx, cy) 处以 radius 半径探一笔；同一探针重复作用于同一批笔迹结果幂等。
     *
     * @param cx 探针中心横坐标；非有限值落 [InkEraseRejectReason.NON_FINITE_COORD] 拒绝态。
     * @param cy 探针中心纵坐标；非有限值落同拒绝态。
     * @param radius 橡皮半径（坐标当量）；非法落 [InkEraseRejectReason.RADIUS_INVALID] 拒绝态。
     */
    data class EraseProbe(
        val cx: Float,
        val cy: Float,
        val radius: Float,
    ) : InkEraseEvent()
}

/**
 * 擦除结论（sealed 四分支；每个边界态都带非空原因码 / 命中计数 / 段列，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽四分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class InkEraseState {

    /**
     * 整笔擦除态：该笔全部落点都落在橡皮半径内，原笔整条移除。
     *
     * @param hitStrokeCount 本批被整笔擦除的笔数；同一批内各整笔结论回带同一计数。
     */
    data class WholeErased(val hitStrokeCount: Int) : InkEraseState()

    /**
     * 局部切段态：仅部分落点命中；命中点之间及两端未命中的落点切成若干连续保留段，段序与原笔
     * 落笔顺序一致。部分命中禁止静默整笔删除——只要有一个未命中点，就必须以分段态保留下来。
     *
     * @param originalStrokeId 被切段的原笔 id，与 [InkEraseStroke.id] 对应。
     * @param segmentCount 切出的连续保留段数；等于 [segments] 大小，便于上层不取段列直接计数。
     * @param segments 保留段列；每段内部点序保序，段间按原笔先后排列；闭笔的首末闭合关系由上层
     * 接线恢复，本件不对切段重算闭合。
     */
    data class PartiallyCut(
        val originalStrokeId: String,
        val segmentCount: Int,
        val segments: List<List<InkErasePoint>>,
    ) : InkEraseState()

    /** 未命中态：该笔无任何落点落在半径内，原笔原样保留。 */
    object Missed : InkEraseState()

    /**
     * 拒绝态：准入 / 输入非法；[detail] 非空带定位说明，供上层留痕。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或原笔 id。
     */
    data class Rejected(
        val reason: InkEraseRejectReason,
        val detail: String,
    ) : InkEraseState()
}
