package io.legado.app.core.ink

/**
 * 墨迹图层层级与不透明度状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕把画板可重排图层栈抽成「层 id + 次序 + 不透明度」不可变条目列：上移 / 下移
 * 只换一位，置顶 / 置底移到两端，指定次序落到目标位；不透明度在 [0,1] 内夹取，非有限值、
 * 层 id 不存在、层数超上限、次序越界各落显式拒绝分支并带原因码。本件不碰 `Canvas`、不读
 * 时钟、不接平台随机源，渲染与接线另单。
 *
 * 〔次序口径〕条目列首端为置顶端（视觉最上层），尾端为置底端（最底层）；[InkLayerEntry.order]
 * 为栈内次序，0 即置顶端，越大越靠置底端。输出严格保输入序，不依赖 hash 序。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；阈值集中在 [LayerConfig]，改口径只动这一处。
 * core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 图层栈阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到规格的逐条标文件:行号；规格未给的写兜底取值理由，B 段接线补口径时只改本类。
 */
data class LayerConfig(
    /** 允许同时存在的图层数上限；超出落 [InkLayerRejectionReason.TOO_MANY_LAYERS]。 */
    val maxLayers: Int = DEFAULT_MAX_LAYERS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: LayerConfig = LayerConfig()

        /**
         * 层数上限 2：锚 `docs/落文-规格切片/切片-12-画板InkSlate.md:9`「图层（底图+墨迹两层）」，
         * 并对齐 `docs/落文-设计规格.md:405` 画板保留条目「图层（底图 + 墨迹）」。规格只给画板
         * 固定两层，未给可重排栈的扩展上限；core 上限对齐两层，B 段若放开多层再调本常量。
         */
        const val DEFAULT_MAX_LAYERS: Int = 2

        /** 不透明度下限（含）：完全透明。 */
        const val OPACITY_MIN: Float = 0f

        /** 不透明度上限（含）：完全不透明。 */
        const val OPACITY_MAX: Float = 1f
    }
}

/**
 * 一个墨迹图层条目：稳定层标识 + 当前栈内次序 + 不透明度，整体不可变。
 *
 * 〔为什么存在〕状态机只在本类型上传递，不泄露可变列表；次序由条目列下标派生，不透明度夹取
 * 结果回写到本条目，原始越界值由结论分支单独回带，不在条目内静默覆盖。
 */
data class InkLayerEntry(
    /** 层稳定标识；同栈内由调用方保证唯一，状态机按首个匹配定位。 */
    val id: String,
    /** 栈内次序：0 = 置顶端，越大越靠置底端；重排后由机器按下标重算。 */
    val order: Int,
    /** 不透明度 ∈ [0,1]；越界有限值在应用时夹取，非有限值落拒绝态。 */
    val opacity: Float,
)

/** 拒绝态原因码；每一条对应一条独立准入 / 校验分支，不共用一条笼统失败。 */
enum class InkLayerRejectionReason {

    /** 待操作层 id 在当前栈内不存在。 */
    LAYER_NOT_FOUND,

    /** 条目层数超过 [LayerConfig.maxLayers] 上限，栈原样不动。 */
    TOO_MANY_LAYERS,

    /** 不透明度为 NaN / ±Infinity 等非有限值，无法在其上做确定性夹取。 */
    OPACITY_OUT_OF_RANGE,

    /** 指定次序下标 < 0 或 ≥ 层数，目标位不存在。 */
    RANK_OUT_OF_RANGE,
}

/**
 * 图层栈操作事件；封闭分支，上层按事件驱动 [InkLayerMachine] 推进状态。
 */
sealed class InkLayerEvent {

    /** 上移一位：向置顶端方向与相邻层交换；已在置顶端则原样未变并显式回报。 */
    data class MoveUp(val layerId: String) : InkLayerEvent()

    /** 下移一位：向置底端方向与相邻层交换；已在置底端则原样未变并显式回报。 */
    data class MoveDown(val layerId: String) : InkLayerEvent()

    /** 置顶：移到置顶端；已在置顶端则原样未变并显式回报。 */
    data class MoveToTop(val layerId: String) : InkLayerEvent()

    /** 置底：移到置底端；已在置底端则原样未变并显式回报。 */
    data class MoveToBottom(val layerId: String) : InkLayerEvent()

    /**
     * 落到指定次序；目标位 < 0 或 ≥ 层数落 [InkLayerRejectionReason.RANK_OUT_OF_RANGE]。
     *
     * @param layerId 待定位层 id。
     * @param rank 目标次序（0 = 置顶端）；越界拒绝。
     */
    data class MoveToRank(val layerId: String, val rank: Int) : InkLayerEvent()

    /** 设置不透明度；有限越界值夹取到 [0,1] 并回带原值，非有限值落拒绝态。 */
    data class SetOpacity(val layerId: String, val opacity: Float) : InkLayerEvent()
}

/**
 * 图层栈结论（sealed 分支；每个边界态都带非空原因码或条目列，禁 `null` 兜底）。
 *
 * 上层 `when(result)` 须穷尽各分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed class InkLayerResult {

    /**
     * 已调整态：上移 / 下移 / 指定次序完成一次换位；[changed] 为 `false` 时表示已在边界位、
     * 栈原样未变，仍显式回报层 id 与未变前后次序，不静默吞掉操作。
     *
     * @param entries 调整后的条目列；次序按下标重算。
     * @param layerId 被操作层 id。
     * @param previousOrder 调整前次序。
     * @param newOrder 调整后次序；[changed] 为 `false` 时与 [previousOrder] 相等。
     * @param changed 是否实际发生换位；`false` = 边界位未变。
     */
    data class Reordered(
        val entries: List<InkLayerEntry>,
        val layerId: String,
        val previousOrder: Int,
        val newOrder: Int,
        val changed: Boolean,
    ) : InkLayerResult()

    /**
     * 已置顶态：目标层移到置顶端（次序 0）；已在置顶端时 [changed] 为 `false`、栈原样未变。
     *
     * @param entries 调整后的条目列。
     * @param layerId 被置顶层 id。
     * @param previousOrder 置顶前次序。
     * @param newOrder 置顶后次序；恒为 0。
     * @param changed 是否实际发生换位。
     */
    data class MovedToTop(
        val entries: List<InkLayerEntry>,
        val layerId: String,
        val previousOrder: Int,
        val newOrder: Int,
        val changed: Boolean,
    ) : InkLayerResult()

    /**
     * 已置底态：目标层移到置底端（次序 = 层数 − 1）；已在置底端时 [changed] 为 `false`、栈原样未变。
     *
     * @param entries 调整后的条目列。
     * @param layerId 被置底层 id。
     * @param previousOrder 置底前次序。
     * @param newOrder 置底后次序；恒为末位下标。
     * @param changed 是否实际发生换位。
     */
    data class MovedToBottom(
        val entries: List<InkLayerEntry>,
        val layerId: String,
        val previousOrder: Int,
        val newOrder: Int,
        val changed: Boolean,
    ) : InkLayerResult()

    /**
     * 不透明度已应用态：有限越界值夹取到 [LayerConfig.OPACITY_MIN]..[LayerConfig.OPACITY_MAX]；
     * [rawOpacity] 原样回带调用方传入值，[appliedOpacity] 为落栈值，[clamped] 标记是否发生夹取。
     *
     * @param entries 应用后的条目列；除目标层外其余条目原样保留。
     * @param layerId 被设不透明度层 id。
     * @param rawOpacity 调用方原始传入值（未夹取）。
     * @param appliedOpacity 实际落栈的夹取值。
     * @param clamped 原始值是否超出 [0,1]；未超界时为 `false`。
     */
    data class OpacityApplied(
        val entries: List<InkLayerEntry>,
        val layerId: String,
        val rawOpacity: Float,
        val appliedOpacity: Float,
        val clamped: Boolean,
    ) : InkLayerResult()

    /**
     * 拒绝态：准入 / 校验非法；[entries] 保留拒绝前原样条目列，[detail] 非空带定位说明。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或下标，供上层留痕。
     * @param layerId 触发拒绝的层 id；层数越界等无定位层时为 `null`。
     * @param entries 拒绝前原样条目列，未被改动。
     */
    data class Rejected(
        val reason: InkLayerRejectionReason,
        val detail: String,
        val layerId: String?,
        val entries: List<InkLayerEntry>,
    ) : InkLayerResult()
}
