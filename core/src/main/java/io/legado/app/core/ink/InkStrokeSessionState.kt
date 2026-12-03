package io.legado.app.core.ink

/**
 * 单笔落墨「会话级」生命周期状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕把一笔落墨从起笔到收口的会话生命周期收口成两个终态出口：
 * ① [StrokeSessionState.Committed]——草稿落笔成立，产出可入撤销栈的笔迹；
 * ② [StrokeSessionState.Cancelled]——中途取消（用户 abort / 悬停超时 / 采样准入作废），
 * 草稿已采点整笔回滚，不产撤销记录。会话起笔即绑定归属页标识 [ownerPageId]，提交笔迹回带该归属。
 *
 * 〔分工划界〕逐触点准入、双阈值抽稀与速度反比笔宽归 [InkStrokeSampler] / [StrokeState]；
 * 几何 RDP 抽稀与贝塞尔骨架归 [StrokeSmoother]；压感 → 笔宽曲线归 [PressureCurveMapper]；
 * 操作批次撤销 / 重做双栈归 [InkUndoStack]；页底越界切段与跨页续写归 [InkPageSplitter]。
 * 本件不重复上述任一裁决，只承担「会话收口 + 取消回滚出口 + 归属绑定」，不碰 `Canvas`、
 * 不建 `Path`、不读时钟、不接平台随机源。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；未起笔、空笔提交、标识空白、采样准入失败各落
 * 显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级。core 侧不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 */

/**
 * 会话阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕规格切片-12 未给会话草稿上限；草稿点数上限对齐单笔采样上限
 * [StrokeConfig.DEFAULT_MAX_POINTS]（`InkStrokeState.kt:62`，256），避免会话层先于采样层溢出。
 */
data class StrokeSessionConfig(
    /** 单笔会话草稿保留点上限；达到后再来合格点落采样超点数失败分支。 */
    val draftCap: Int = DEFAULT_DRAFT_CAP,
) {

    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: StrokeSessionConfig = StrokeSessionConfig()

        /** 草稿点数兜底上限 256：对齐 [StrokeConfig.DEFAULT_MAX_POINTS]，两道上限取齐。 */
        const val DEFAULT_DRAFT_CAP: Int = 256
    }
}

/** 会话失败 / 拒绝原因码；每一条对应一条独立准入或迁移分支，不共用一条笼统失败。 */
enum class StrokeSessionFailureReason {

    /** 尚未起笔（Begin）就收到移动 / 提交 / 取消事件。 */
    NOT_STARTED,

    /** 草稿点列为空即提交：无点成笔，不产 Committed 出口。 */
    EMPTY_COMMIT,

    /** 提交笔迹标识为空白串；与 [InkUndoStack] 的非空标识口径对齐。 */
    ILLEGAL_STROKE_ID,

    /** 归属页标识为空白串；会话无法回带页归属，起笔即拒绝。 */
    ILLEGAL_OWNER,

    /** 采样器准入 / 迁移失败（非有限值、压感越界、时间倒退、抬笔后追加等）；回显采样原因。 */
    SAMPLE_FAILED,

    /** 会话配置非法：草稿点数上限越界；起笔即拒绝，不进入草稿态。 */
    CONFIG_INVALID,
}

/** 取消出口的作废原因；供上层区分主动 abort 与超时 / 采样作废，分别留痕。 */
enum class CancelReason {

    /** 用户在落墨中途主动取消：草稿整笔丢弃，不产撤销记录。 */
    USER_ABORT,

    /** 悬停超时取消：相邻触点停顿超过采样超时间隙，草稿按超时出口回滚。 */
    SESSION_TIMEOUT,

    /** 采样准入失败导致会话作废：草稿在失败前已采点一并回滚。 */
    SAMPLE_REJECTED,
}

/**
 * 会话事件；封闭分支，上层按事件驱动 [InkStrokeSessionMachine] 推进状态。
 */
sealed class StrokeSessionEvent {

    /**
     * 起笔事件：绑定归属页标识，草稿会话开始。
     *
     * @param ownerPageId 归属页标识（章节内页序 / 页锚点）；须非空白串，空白落 [StrokeSessionState.Failed]。
     */
    data class Begin(val ownerPageId: String) : StrokeSessionEvent()

    /**
     * 触点移动事件：转交给采样器做准入与抽稀；本件不重复几何 / 时间闸。
     *
     * @param x 横坐标；非有限值由采样器判失败。
     * @param y 纵坐标；非有限值由采样器判失败。
     * @param timestampMs 触点时间戳（毫秒）；须不早于上一保留点。
     * @param pressure 压感；须 ∈ [0,1]。
     */
    data class Move(
        val x: Float,
        val y: Float,
        val timestampMs: Long,
        val pressure: Float,
    ) : StrokeSessionEvent()

    /**
     * 提交事件：收口草稿为成立笔迹；空草稿 / 标识空白落失败态，否则落 [StrokeSessionState.Committed]。
     *
     * @param strokeId 本笔稳定标识；须非空白串，提交后由上层记入撤销栈。
     */
    data class Commit(val strokeId: String) : StrokeSessionEvent()

    /** 取消事件：草稿整笔回滚，已采点全部丢弃，不产撤销记录；落 [StrokeSessionState.Cancelled]。 */
    object Cancel : StrokeSessionEvent()

    /**
     * 超时事件：上层判定悬停超时后注入；草稿按超时取消出口回滚，已采点不产 Committed。
     *
     * @param timestampMs 判定时刻（毫秒）；仅回显，本件不读系统时钟。
     */
    data class Timeout(val timestampMs: Long) : StrokeSessionEvent()
}

/**
 * 会话结论（sealed 五分支；每个边界态都带非空原因码 / 点数 / 点列，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽五分支，不允许把任一结论读成默认空列表或空占位。是否需要登记
 * 撤销记录由各态的 [requiresUndoRecord] 显式给出：只有提交成立的笔迹为 `true`，
 * 取消 / 失败出口恒为 `false`，杜绝草稿误记入撤销栈。
 */
sealed class StrokeSessionState {

    /** 未开始态：尚未收到起笔事件，不持有草稿点列。 */
    object Idle : StrokeSessionState()

    /**
     * 草稿态：已起笔、未收口，[points] 为截至当前的保留点列（只读）。
     *
     * @param points 已通过采样准入与抽稀的保留点列；顺序与触点顺序一致。
     * @param ownerPageId 起笔绑定的归属页标识。
     */
    data class Drafting(
        val points: List<InkStrokeSample>,
        val ownerPageId: String,
    ) : StrokeSessionState() {

        /** 草稿已保留点数；便于上层不取点列直接计数与回滚对账。 */
        val retainedCount: Int get() = points.size
    }

    /**
     * 提交成立态：草稿收口为一条可落板笔迹；[points] 为最终保留点列，回带归属页标识。
     *
     * @param strokeId 本笔稳定标识。
     * @param ownerPageId 起笔绑定的归属页标识；跨页切段仍归 [InkPageSplitter]，本件只记归属。
     * @param points 最终保留点列；单点笔也允许提交，点列为单点。
     * @param pointCount 最终保留点数；等于 [points] 大小。
     */
    data class Committed(
        val strokeId: String,
        val ownerPageId: String,
        val points: List<InkStrokeSample>,
        val pointCount: Int,
    ) : StrokeSessionState() {

        /** 提交成立的笔迹必须由上层记入撤销栈；取消出口恒为 `false`。 */
        val requiresUndoRecord: Boolean = true
    }

    /**
     * 已取消回滚态：草稿整笔作废，[discardedCount] 为回滚前草稿保留点数；本态不产撤销记录。
     *
     * @param ownerPageId 起笔绑定的归属页标识；取消留痕便于对账「哪一页的草稿被回滚」。
     * @param discardedCount 被回滚丢弃的草稿点数；与取消前 [Drafting.retainedCount] 相等。
     * @param reason 作废原因，见 [CancelReason]。
     */
    data class Cancelled(
        val ownerPageId: String,
        val discardedCount: Int,
        val reason: CancelReason,
    ) : StrokeSessionState() {

        /** 取消出口不产撤销记录；上层不得据此压撤销栈。 */
        val requiresUndoRecord: Boolean = false
    }

    /**
     * 失败态：准入 / 迁移非法；[retained] 保留失败前草稿点列，[detail] 非空带定位说明。
     *
     * @param reason 失败原因码。
     * @param detail 非空定位说明，带非法值或原状态，供上层留痕。
     * @param retained 失败前草稿点列；无已采点时为空表。
     * @param ownerPageId 起笔绑定的归属页；未起笔失败时为 `null`。
     */
    data class Failed(
        val reason: StrokeSessionFailureReason,
        val detail: String,
        val retained: List<InkStrokeSample>,
        val ownerPageId: String?,
    ) : StrokeSessionState() {

        /** 失败出口不产撤销记录。 */
        val requiresUndoRecord: Boolean = false
    }
}
