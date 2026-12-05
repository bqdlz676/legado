package io.legado.app.core.port

/**
 * 笔迹存储端口（FU-220：按书页存取手写笔迹）。
 *
 * 为什么需要它：阅读页 / 画板需要把笔迹随书页保存、重进时回显；功能器官若直写私有目录或
 * 平台图形对象，纯 JVM 单测就要起图形环境才能跑。本端口把笔迹的保存与读取抽象出去：生产
 * 实现桥到仓内既有持久化件，测试实现落内存表。
 *
 * 损坏口径：读取到损坏 / 无法解析的数据时，[load] 返回空列表，同时在 [alertCode] 留下
 * 非空告警码；任何损坏都不向调用方抛异常。健康读取后 [alertCode] 为 `null`。
 *
 * 单位与参数顺序：
 *  - [save] 入参顺序固定为 `pageId, strokes`；
 *  - [InkStroke.points] 为笔迹经过的坐标点序列，[InkDot.x] / [InkDot.y] 为页面内坐标；
 *  - [InkStroke.width] 为笔迹宽度（单位由实现层约定，端口不解释像素 / 磅换算）。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface InkStore {

    /** 保存某页的全部笔迹；同页覆盖语义；失败在实现内收敛，不外抛。 */
    fun save(pageId: String, strokes: List<InkStroke>)

    /** 读取某页笔迹；无记录 / 数据损坏返回空列表，损坏时 [alertCode] 留非空告警码，不抛异常。 */
    fun load(pageId: String): List<InkStroke>

    /** 最近一次读取留下的告警码；健康读取返回 `null`。约定见 [Companion]。 */
    fun alertCode(): String?

    /** 告警码约定：端口与实现 / 测试共用同一套字面量。 */
    companion object {
        /** 读取到无法解析的损坏笔迹数据。 */
        const val ALERT_CORRUPT: String = "INK_CORRUPT"

        /** 对应书页没有任何笔迹记录。 */
        const val ALERT_MISSING: String = "INK_MISSING"
    }
}

/**
 * 一条笔迹。
 *
 * @property id 笔迹唯一标识。
 * @property color 颜色值（含义由实现层解释，端口不绑定平台色值类型）。
 * @property width 笔迹宽度。
 * @property points 坐标点序列，按落笔顺序排列。
 */
data class InkStroke(
    val id: String,
    val color: Int,
    val width: Float,
    val points: List<InkDot>,
)

/**
 * 笔迹坐标点。
 *
 * @property x 页面内横向坐标。
 * @property y 页面内纵向坐标。
 */
data class InkDot(
    val x: Float,
    val y: Float,
)
