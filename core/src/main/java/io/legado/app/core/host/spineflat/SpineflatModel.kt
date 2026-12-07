package io.legado.app.core.host.spineflat

/**
 * 平铺书脊排布规格（纯整数几何，不做渲染）。
 *
 * 为什么只收排布口径：平铺层只算每本的槽位坐标与朝向；书脊封面、
 * 高光与纹理由呈现层另取，本件不持有绘制参数。
 *
 * @param bookCount 书序本数；合法 >=1
 * @param columns 每行陈列列数；合法 >=1
 * @param screenWidth 屏宽整数像素；合法 >= [SpineflatHost.MIN_SCREEN]
 * @param gap 相邻书脊水平间隙整数像素；负值由 Host 钳到 0
 */
data class SpineflatSpec(
    val bookCount: Int,
    val columns: Int,
    val screenWidth: Int,
    val gap: Int,
)

/**
 * 单本平铺槽位只读快照。
 *
 * @param index 书序序号（0 起）
 * @param row 行号（0 起）
 * @param col 行内列号（0 起）
 * @param x 槽位左上 x 整数像素
 * @param width 书脊宽整数像素
 * @param faceRight 书脊是否朝右；偶数列朝右、奇数列朝左交替排架
 */
data class SpineflatSlot(
    val index: Int,
    val row: Int,
    val col: Int,
    val x: Int,
    val width: Int,
    val faceRight: Boolean,
)

/**
 * 平铺排布只读快照。
 *
 * @param bookCount 实际参与排布的本数
 * @param columns 实际采用的列数（非法列数已由 Host 钳制）
 * @param screenWidth 屏宽整数像素
 * @param rows 占用行数；本数为 0 记 0
 * @param slots 逐本槽位序列，顺序与书序一致
 * @param reason 判定说明；正常通过为空串，不用 null 兜底
 */
data class SpineflatState(
    val bookCount: Int,
    val columns: Int,
    val screenWidth: Int,
    val rows: Int,
    val slots: List<SpineflatSlot>,
    val reason: String,
)

/**
 * 平铺排布事件封闭集合。
 *
 * 呈现层只把「进入书架 / 复位」翻译成这些事件；坐标、宽度与朝向
 * 口径全部收口在 [SpineflatHost]，外部不得就地改快照。
 */
sealed interface SpineflatEvent {

    /** 按规格排布一次；nowMs 为注入的时间戳，Host 不读系统钟。 */
    data class Arrange(
        val bookCount: Int,
        val columns: Int,
        val screenWidth: Int,
        val gap: Int,
        val nowMs: Long,
    ) : SpineflatEvent

    /** 复位：清空排布结果；累计统计不清零。 */
    data object Reset : SpineflatEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpineflatMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpineflatStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
