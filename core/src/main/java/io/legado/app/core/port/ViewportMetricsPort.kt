package io.legado.app.core.port

/**
 * 视口度量只读端口（纯 JVM 副作用端口，实现可换）。
 *
 * 为什么需要它：卡片尺寸协商（`core/card/CardSizeNegotiator.kt`）在折行 / 比限之前必须先拿到
 * 「这一屏还剩多宽、多高、安全区吃了多少边、每 dp 对应多少 px」；一旦协商侧直读
 * `Resources.getSystem()` / `Configuration`，纯 JVM 单测就无法喂固定窄屏、平板宽屏、大 Insets
 * 夹具。本端口把视口度量快照抽象出去：生产实现接 Compose 窗口度量，测试实现走内存固定值。
 *
 * 与既有 [InsetsPort] 的分工（不造第二份避让语义）：
 * - [InsetsPort]：px 口径、带快照订阅与键盘 / 朝向分型，服务 sheet 弹层避让与裁切安全框；
 * - 本端口：dp 口径、一次性只读快照，服务卡片 / 栅格按视口宽度做尺寸决策；屏幕密度由本端口供给。
 * 两端口都回安全区数值，但单位、订阅模型与消费面不同，不互相替代。
 *
 * 边界口径：端口自身不做折行、不做上下限比对（那是协商器职责）；非法度量（宽高 / 密度 ≤0）
 * 不由本端口抛异常，回传值由协商器各自的闸位（宽非法 / 缺标题）拦截。零平台包依赖：
 * 本件不引用任何 `android.*` / `androidx.*` / `io.legado.app.ui.*` 包（纯度闸见
 * `data_scripts/check-core-purity.py`）。
 */
interface ViewportMetricsPort {

    /** 取当前视口度量快照；不可变纯数据，读取瞬间定版，不随平台度量后续变化而改写。 */
    fun currentMetrics(): ViewportMetrics
}

/**
 * 视口度量快照（不可变纯数据；宽高 / 四边 Insets 单位 dp，密度单位 px/dp）。
 *
 * @param availableWidthDp 扣除宿主已留外边距后卡片可排的版心宽（dp）；≤0 由协商器宽非法闸拦截。
 * @param availableHeightDp 同口径可用高（dp）；供纵向栅格与分栏预算，卡片协商器暂不消费。
 * @param insetLeftDp 安全区左侧被系统栏 / 刘海吃掉的宽度（dp）。
 * @param insetTopDp 安全区顶部被状态栏 / 刘海吃掉的高度（dp）。
 * @param insetRightDp 安全区右侧被系统栏 / 刘海吃掉的宽度（dp）。
 * @param insetBottomDp 安全区底部被导航栏 / 手势条吃掉的高度（dp）。
 * @param density 屏幕密度（px/dp）；与 Compose `Density.density` 同口径，供 px ↔ dp 折算。
 */
data class ViewportMetrics(
    val availableWidthDp: Float,
    val availableHeightDp: Float,
    val insetLeftDp: Float,
    val insetTopDp: Float,
    val insetRightDp: Float,
    val insetBottomDp: Float,
    val density: Float,
)

/**
 * 内存假实现：快照构造时钉死，多次回读逐字段一致；供纯 JVM 夹具预置窄屏 / 常规 / 平板宽屏 /
 * 大 Insets 等视口。非生产件，不读平台度量。
 *
 * @param snapshot 固定回读的度量快照。
 */
class FakeViewportMetricsPort(private val snapshot: ViewportMetrics) : ViewportMetricsPort {

    override fun currentMetrics(): ViewportMetrics = snapshot
}
