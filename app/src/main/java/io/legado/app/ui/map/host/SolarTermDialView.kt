package io.legado.app.ui.map.host

import io.legado.app.core.sky.SolarDialGeometry2
import io.legado.app.core.sky.SolarDialGeometryContract2

/**
 * FU-238 节气盘与卦条（视觉侧宿主，乙-3 天球与历法盘，挂载 D17；规格 §FU-238）。
 *
 * 数据来源：消费甲-3 纯算门面 [SolarDialGeometry2]——
 *  - `dialPoints(): List<DialPoint>`（24 节气刻度点位）；
 *  - `guaSegments(): List<GuaSegment>`（12 消息卦段弧）。
 * 契约文件 [SolarDialGeometryContract2] 只读引用，不改。
 *
 * 三态（规格 §FU-238）：纯算未就绪 → 画空盘骨架（24 刻度位 + 12 卦段位），禁空白；
 * 加载 → 骨架保持；失败 → 骨架 + 原因角标。本件不出任何视图对象。
 */

/** 视图阶段：空 / 加载 / 就绪 / 失败。 */
enum class SolarTermDialPhase { EMPTY, LOADING, READY, FAILED }

/** 节气刻度位视图模型（不可变）。 */
data class DialNodeView(
    val index: Int,
    val termName: String,
    val angleDeg: Double,
)

/** 卦段弧视图模型（不可变）。 */
data class DialArcView(
    val index: Int,
    val guaName: String,
    val startDeg: Double,
    val endDeg: Double,
)

/**
 * 节气盘不可变帧快照。
 *
 * @param nodes 24 节气刻度位；未就绪 / 失败为空表。
 * @param arcs 12 卦段弧；未就绪 / 失败为空表。
 * @param skeletonVisible 是否绘制空盘骨架；未就绪与失败态必须为 true（禁空白）。
 * @param phase 三态 + 就绪态封闭枚举。
 * @param message 空态提示或失败原因；就绪态为 null。
 */
data class SolarTermDialState(
    val nodes: List<DialNodeView>,
    val arcs: List<DialArcView>,
    val skeletonVisible: Boolean,
    val phase: SolarTermDialPhase,
    val message: String?,
) {
    companion object {
        /** 空盘骨架刻度位总数：二十四节气。 */
        const val SKELETON_NODE_COUNT: Int = 24

        /** 空盘骨架卦段总数：十二辟卦。 */
        const val SKELETON_ARC_COUNT: Int = 12

        /** 纯算未就绪：空盘骨架 + 提示，禁空白。 */
        fun empty(): SolarTermDialState = SolarTermDialState(
            nodes = emptyList(),
            arcs = emptyList(),
            skeletonVisible = true,
            phase = SolarTermDialPhase.EMPTY,
            message = "节气纯算未就绪：先画空盘骨架（24 刻度位 + 12 卦段位）",
        )

        /** 加载态：骨架保持可见。 */
        fun loading(previous: SolarTermDialState): SolarTermDialState = previous.copy(
            phase = SolarTermDialPhase.LOADING,
            message = "节气盘装载中：骨架保持",
        )

        /** 失败态：骨架仍在 + 原因。 */
        fun failed(reason: String): SolarTermDialState = SolarTermDialState(
            nodes = emptyList(),
            arcs = emptyList(),
            skeletonVisible = true,
            phase = SolarTermDialPhase.FAILED,
            message = reason,
        )
    }
}

/** 节气盘动作密封面。 */
sealed interface SolarTermDialAction {
    /** 发起纯算结果装载。 */
    data object Load : SolarTermDialAction

    /** 纯算解得，回写点位与卦段。 */
    data class Ready(
        val nodes: List<DialNodeView>,
        val arcs: List<DialArcView>,
    ) : SolarTermDialAction

    /** 纯算未就绪 / 异常：落失败态，骨架兜底。 */
    data class Failed(val reason: String) : SolarTermDialAction
}

/**
 * 节气盘状态持有与副作用登记。
 *
 * - 默认接线真实甲-3 门面 [SolarDialGeometry2]；provider 接缝可注入替身用于失败路径测试。
 * - 不持 View / Context，不 startActivity；纯算异常被收口为失败态，不抛到渲染层。
 */
class SolarTermDialStore(
    private val pointProvider: () -> List<SolarDialGeometryContract2.DialPoint> =
        { SolarDialGeometry2.dialPoints() },
    private val segmentProvider: () -> List<SolarDialGeometryContract2.GuaSegment> =
        { SolarDialGeometry2.guaSegments() },
) {
    private var state: SolarTermDialState = SolarTermDialState.empty()
    private val observers: MutableList<(SolarTermDialState) -> Unit> = mutableListOf()
    private val sideEffects: MutableList<String> = mutableListOf()

    /** 当前帧快照。 */
    fun currentState(): SolarTermDialState = state

    fun registerObserver(observer: (SolarTermDialState) -> Unit) {
        observers.add(observer)
    }

    /** 已登记副作用台账（只读副本）。 */
    fun recordedSideEffects(): List<String> = sideEffects.toList()

    /** 动作收口入口。 */
    fun dispatch(action: SolarTermDialAction) {
        state = when (action) {
            SolarTermDialAction.Load -> load()
            is SolarTermDialAction.Ready -> action.toState()
            is SolarTermDialAction.Failed -> SolarTermDialState.failed(action.reason)
        }
        observers.forEach { it(state) }
    }

    /** 调甲-3 纯算门面装配帧；任何异常落失败态，骨架兜底。 */
    private fun load(): SolarTermDialState {
        return try {
            val nodes = pointProvider().map {
                DialNodeView(index = it.index, termName = it.termName, angleDeg = it.angleDeg)
            }
            val arcs = segmentProvider().map {
                DialArcView(
                    index = it.index,
                    guaName = it.guaName,
                    startDeg = it.startDeg,
                    endDeg = it.endDeg,
                )
            }
            SolarTermDialState(
                nodes = nodes,
                arcs = arcs,
                skeletonVisible = false,
                phase = SolarTermDialPhase.READY,
                message = null,
            )
        } catch (t: Throwable) {
            SolarTermDialState.failed(t.message ?: "节气纯算异常，未给出原因")
        }
    }

    private fun SolarTermDialAction.Ready.toState(): SolarTermDialState = SolarTermDialState(
        nodes = nodes.toList(),
        arcs = arcs.toList(),
        skeletonVisible = false,
        phase = SolarTermDialPhase.READY,
        message = null,
    )

    /** 三态落点：无数据。 */
    fun isEmpty(): Boolean = state.phase == SolarTermDialPhase.EMPTY

    /** 三态落点：加载。 */
    fun isLoading(): Boolean = state.phase == SolarTermDialPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = state.phase == SolarTermDialPhase.FAILED
}
