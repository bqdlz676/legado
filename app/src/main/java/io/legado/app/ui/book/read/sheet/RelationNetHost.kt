package io.legado.app.ui.book.read.sheet

import io.legado.app.core.component.FEdge2
import io.legado.app.core.component.FNode2
import io.legado.app.core.component.FPoint2
import io.legado.app.core.component.ForceLayout2

/**
 * FU-265 人物 Sheet 关系网络（乙-7 人物与沙盘，挂载人物 Sheet）。
 *
 * 〔依赖〕甲-2 FU-126 力导向布局计算。Host **不做迭代计算**：斥力 / 弹簧 / 松弛一律
 * 归 FU-126 内核，本件只消费 [ForceLayout2.layout2] 产出的坐标快照。
 * 工作树核查：FU-126 交付件在 `core/component/ForceLayout2.kt`，入口签名
 * `layout2(nodes, edges, width, height, iterations): Map<String, FPoint2>`，已按真实签名接线。
 *
 * 〔三态落点〕
 *  - 无关系（[RelationPhase.EMPTY]）：文案「此人暂无关联」，不画空网络；
 *  - 计算中（[RelationPhase.LOADING]）：中心点 + 骨架圆占位；
 *  - 失败（[RelationPhase.ERROR]）：退化为列表，[RelationNetState.fallbackList] 全量回读。
 *
 * 〔边界〕Host 不持 View、不 startActivity；坐标计算经 [RelationLayoutProvider] 口，
 * 测试可替桩，生产默认接 FU-126。
 */

/** 关系节点展示槽。 */
data class RelationNode(
    val id: String,
    val label: String,
)

/** 关系边展示槽。 */
data class RelationLink(
    val a: String,
    val b: String,
    val weight: Float = 1f,
)

/** 关系网络装载阶段封闭集。 */
enum class RelationPhase {
    /** 无关系：节点清单为空。 */
    EMPTY,

    /** 计算中：等待布局坐标回填。 */
    LOADING,

    /** 就绪：坐标已上屏。 */
    READY,

    /** 失败：退化为列表。 */
    ERROR,
}

/**
 * 关系网络不可变快照。
 *
 * @param nodes 节点槽位。
 * @param links 关系边槽位。
 * @param points FU-126 产出的节点坐标（id → 坐标）；未就绪为空表。
 * @param phase 装载阶段。
 * @param fallbackList 失败降级列表；失败态回读全量节点。
 * @param error 失败原因；非失败态为 null。
 */
data class RelationNetState(
    val nodes: List<RelationNode>,
    val links: List<RelationLink>,
    val points: Map<String, FPoint2>,
    val phase: RelationPhase,
    val fallbackList: List<RelationNode>,
    val error: String?,
)

/** 关系网络事件封闭集合。 */
sealed interface RelationNetAction {

    /** 发起装载：进入计算中态，经 provider 取坐标。 */
    data object Load : RelationNetAction

    /** 失败后重试。 */
    data object Retry : RelationNetAction

    /** 布局坐标就绪回填。 */
    data class LayoutReady(val points: Map<String, FPoint2>) : RelationNetAction

    /** 装载 / 计算失败：登记原因并退化为列表。 */
    data class Failed(val message: String) : RelationNetAction
}

/**
 * 坐标提供端口：把节点 / 边交给布局内核，回传坐标。
 * Host 只消费结果，不在本件内实现力导向迭代。
 */
interface RelationLayoutProvider {

    /** 计算并返回节点坐标；实现内部可抛异常，由 Store 收口落失败态。 */
    fun layout(
        nodes: List<RelationNode>,
        links: List<RelationLink>,
        width: Float,
        height: Float,
    ): Map<String, FPoint2>
}

/**
 * 默认 provider：接线 FU-126 [ForceLayout2]。
 * 仅做输入面翻译（本件槽位 → FU-126 输入件），不复制任何迭代逻辑。
 */
object ForceLayout2Provider : RelationLayoutProvider {
    override fun layout(
        nodes: List<RelationNode>,
        links: List<RelationLink>,
        width: Float,
        height: Float,
    ): Map<String, FPoint2> = ForceLayout2.layout2(
        nodes = nodes.map { FNode2(it.id) },
        edges = links.map { FEdge2(it.a, it.b, it.weight) },
        width = width,
        height = height,
    )
}

/**
 * 关系网络状态持有。
 *
 * 纪律：不持 View、不 startActivity；迭代计算不在本类，坐标唯一来源是 provider 回传；
 * 失败时 [RelationNetState.fallbackList] 退化列表全量保留节点，不静默丢条目。
 */
class RelationNetStore(
    private val provider: RelationLayoutProvider = ForceLayout2Provider,
    private val canvasWidth: Float = DEFAULT_CANVAS_WIDTH,
    private val canvasHeight: Float = DEFAULT_CANVAS_HEIGHT,
) {
    private var nodes: List<RelationNode> = emptyList()
    private var links: List<RelationLink> = emptyList()
    private var points: Map<String, FPoint2> = emptyMap()
    private var phase: RelationPhase = RelationPhase.EMPTY
    private var fallbackList: List<RelationNode> = emptyList()
    private var error: String? = null

    /** 当前不可变快照。 */
    val state: RelationNetState
        get() = RelationNetState(
            nodes = nodes.toList(),
            links = links.toList(),
            points = points.toMap(),
            phase = phase,
            fallbackList = fallbackList.toList(),
            error = error,
        )

    /** 事件收口。 */
    fun dispatch(action: RelationNetAction) {
        when (action) {
            RelationNetAction.Load -> load()
            RelationNetAction.Retry -> load()
            is RelationNetAction.LayoutReady -> {
                points = action.points
                phase = RelationPhase.READY
                error = null
            }
            is RelationNetAction.Failed -> {
                phase = RelationPhase.ERROR
                fallbackList = nodes.toList()
                error = action.message
            }
        }
    }

    /** 注入待展示的节点 / 边（装配层解析完成后调用）。 */
    fun bind(nodes: List<RelationNode>, links: List<RelationLink>) {
        this.nodes = nodes
        this.links = links
    }

    private fun load() {
        phase = RelationPhase.LOADING
        error = null
        if (nodes.isEmpty()) {
            phase = RelationPhase.EMPTY
            return
        }
        try {
            val computed = provider.layout(nodes, links, canvasWidth, canvasHeight)
            dispatch(RelationNetAction.LayoutReady(computed))
        } catch (t: Throwable) {
            dispatch(RelationNetAction.Failed(t.message ?: "关系网络计算失败"))
        }
    }

    /** 三态落点：无关系。 */
    fun isEmpty(): Boolean = phase == RelationPhase.EMPTY

    /** 三态落点：计算中。 */
    fun isLoading(): Boolean = phase == RelationPhase.LOADING

    /** 三态落点：失败退化列表。 */
    fun isFailed(): Boolean = phase == RelationPhase.ERROR

    /** 失败退化列表条数。 */
    fun fallbackCount(): Int = fallbackList.size

    /** 最近失败原因。 */
    fun currentError(): String? = error

    /** 测试 / 装配回读：当前坐标 provider 身份（Host 不持迭代内核的凭据）。 */
    internal fun providerIdentity(): String = provider.javaClass.simpleName

    private companion object {
        /** 默认画布宽（坐标上限）；装配层可按 Sheet 尺寸覆盖。 */
        const val DEFAULT_CANVAS_WIDTH: Float = 320f

        /** 默认画布高（坐标上限）。 */
        const val DEFAULT_CANVAS_HEIGHT: Float = 480f
    }
}
