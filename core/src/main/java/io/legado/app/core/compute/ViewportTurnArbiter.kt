package io.legado.app.core.compute

import kotlin.math.abs

/**
 * 可视页窗口与换页时机裁决（ViewportTurnArbiter，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕[LayoutPipelineDirector] 五段流水末段「可视页」的换页裁决件：上承
 * [LinePageAssembler] 章级页清单与 [PrefetchWindowPlanner] / [ChapterPrefetchPolicy]
 * 预取就绪结论，回答——当前可视窗渲染哪几页、绘制顺序；手势 / 按钮何时落地翻页、翻向哪页；
 * 跨章衔接与未就绪兜底收口。不做绘制、不重算预取窗口、不做度量、不挂 ViewHolder；不读
 * 时钟 / 网络 / 文件 / 随机，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格锚定〕
 * - 切片-08:9「预加载下一页排版数据，翻页前已在内存，16ms/帧」：目标未装好只出 [TurnVerdict.Held]
 *   停留原页给提示，绝不白屏；就绪才出 [TurnVerdict.Committed]。
 * - 切片-08:11 / 切片-09:29「字位缓存 sparse array，重排 ×3」：消费已缓存装配产物，不重新分页；
 *   字位缓存命中归 [LayoutCacheContract]。
 * - 切片-08:12「预载前后各一章，章节切换 0 白屏」：跨章只跳就绪章，未就绪邻居走兜底停留。
 * - 切片-08:62「只留前后各 3 章排版缓存」：章级淘汰归缓存 / 预取件；本件只带页级缓存页数留痕。
 * - 切片-09:7 / :12「保留 Legado 解析 / 分章 / 分页 / 翻页」：几何口径由度量 / 装配件折算传入，
 *   本件不做 sp→px 换算；:7 对照书双列「左原书右对照，两列各翻各的」见 [ViewMode.VERTICAL_DUAL_COLUMN]。
 * - 落文-原文-04:187「分页阶段逐字扫描」、:212「偏移映射到页号 + 行号」：位置坐标（章 id +
 *   页号 + 页内偏移）回源 [LinePageAssembler.AssemblyMapping]，不另造偏移口径。
 *
 * 〔与动画边界〕只给「何时翻、翻向哪页、几步」；翻纸曲线 / 时长 / 回弹动效归
 * `core/render/PageTurnMotionContract`，本件不写 ms 曲线与弹簧参数。
 *
 * 〔确定性〕纯函数 + 不可变数据，同输入两次裁决逐位相等；进度上层喂入，不记手势历史、不起定时器。
 * 非法 / 残缺输入落封闭 sealed 分支，禁 `null` 兜底、禁静默降级、禁空白态；阈值集中常量区。
 *
 * 〔分工〕触摸序列识别归 `core/gesture/PageTurnGestureClassifier`；章级预取清单 / 预算归
 * [PrefetchWindowPlanner]；单章预取时机归 [ChapterPrefetchPolicy]；长列表行挂载归
 * [VisibleWindowMount]；页内双栏分配与对照对齐归 [DualColumnSync]；本件只做窗口与时机裁决。
 */
object ViewportTurnArbiter {

    // ─────────────────────────── 一、常量（口径集中此处，分支不散落魔法数） ───────────────────────────

    /**
     * 拖拽过阈进度（闭区间 [0,1]）：松手 / 拖拽进度 ≥ 此值判吸附翻页，低于此值回弹原页。
     *
     * 兜底理由：规格切片只给定翻纸动效 400ms（切片-09:7，曲线时长归 motion 单），未给
     * 过阈进度线；纸翻页交互常用过半吸附，0.5 给出对称回弹区间，避免贴近边缘反复横跳。
     * B 段可按真实触摸样本复核。
     */
    const val TURN_COMMIT_THRESHOLD: Float = 0.5f

    /**
     * 一次合并最多落地的翻页数：快速连翻在合并窗口内收口为一次跳转，净翻步数钳制到此值；
     * 超出部分保留在待翻队列，就绪后续翻，不丢页、不跳页。
     *
     * 兜底理由：规格未给连翻合并窗口；单帧落地 3 页以上，动画衔接与逐页就绪检查都跟不上，
     * 取 3 为单次落地硬顶；队列余量由 [PendingTurn] 带回接线层重试。
     */
    const val COALESCE_MAX_MERGED_TURNS: Int = 3

    /**
     * 页级前后缓存页数（每页侧）：仅作输入留痕与窗口描述口径，淘汰计算归缓存件。
     *
     * 依据：切片-08:62 章口径「前后各 3 章」；页级缓存页数规格未单列，按一屏一页兜底取
     * 3 页 / 侧，覆盖快速连翻两三页不出现空槽。
     */
    const val DEFAULT_NEIGHBOR_CACHE_PAGES: Int = 3

    /** 预载邻居章数（章口径留痕）。依据：切片-08:12「预载前后各一章的排版缓存」。 */
    const val PREFETCH_NEIGHBOR_CHAPTERS: Int = 1

    /** 浮点比较容差（进度口径）：进度累计误差约 1e-6，留此容差避免贴边被误判未过阈。 */
    private const val PROGRESS_EPSILON: Float = 1e-6f

    // ─────────────────────────── 二、版式 / 方向 / 相位枚举 ───────────────────────────

    /** 可视窗口版式：单页 / 双页摊开 / 竖排对照双列。 */
    enum class ViewMode {
        /** 单页：一次可视一张整页。 */
        SINGLE,

        /** 双页摊开：左右两张对页同时可视；章内按 (0 右留白,1)、(2,3) 成对排布。 */
        DUAL,

        /** 竖排对照双列：左列原书、右列对照书，两列各自独立翻页（切片-09 第四节）。 */
        VERTICAL_DUAL_COLUMN,
    }

    /** 翻页方向：中性化口径，横排 / 竖排镜像归接线层解释。 */
    enum class TurnDirection {
        /** 前向：下一页 / 下一章。 */
        FORWARD,

        /** 后向：上一页 / 上一章。 */
        BACKWARD,

        /** 未定：尚未起拖或方向信号缺失。 */
        NEUTRAL,
    }

    /** 手势相位：拖拽中 / 已松手 / 轻点 / 按钮；不同相位走不同阈值闸。 */
    enum class GesturePhase {
        /** 拖拽中：进度随拖动连续变化；未过阈只出预览，不落地。 */
        DRAGGING,

        /** 已松手：按过阈进度裁决吸附翻页或回弹。 */
        RELEASED,

        /** 轻点热区：直接过阈，不看拖拽进度阈值。 */
        TAP,

        /** 物理 / 虚拟按钮跳页：直接过阈。 */
        BUTTON,
    }

    /** 对照双列模式下本次翻页意图作用的列；其余模式恒为 [BOTH]。 */
    enum class ColumnTarget {
        /** 左列（原书）。 */
        LEFT,

        /** 右列（对照书）。 */
        RIGHT,

        /** 两列同进 / 版式非双列。 */
        BOTH,
    }

    /** 章就绪态：由接线层从预取结论映射注入，本件不重算预取窗口。 */
    enum class ChapterReadiness {
        /** 页清单已装好，可渲染。 */
        READY,

        /** 预取 / 排版未完成：翻过去会白屏，走未就绪兜底停留。 */
        PENDING,

        /** 空章：标题与正文皆空、页清单为空；翻页时跳过。 */
        EMPTY,

        /** 目录内不存在 / 已淘汰出窗：越界槽位。 */
        ABSENT,
    }

    /** 槽位角色：决定绘制顺序与渲染层贴槽口径。 */
    enum class SlotRole {
        /** 单页主槽。 */
        MAIN,

        /** 双页摊开左页。 */
        LEFT,

        /** 双页摊开右页。 */
        RIGHT,

        /** 对照双列左列（原书）。 */
        LEFT_COLUMN,

        /** 对照双列右列（对照书）。 */
        RIGHT_COLUMN,

        /** 留白占位槽：无页可渲染（摊开头版心 / 对照列缺书），不造占位页。 */
        PLACEHOLDER,
    }

    // ─────────────────────────── 三、输入密封类型（不可变纯数据） ───────────────────────────

    /**
     * 章快照（不可变；接线层从 [LinePageAssembler.AssemblyResult.Paged] 装配）。
     * @param chapterId 章标识（全书唯一；空白属键字段缺失，入口闸拒入）。
     * @param title 章节标题原文；跨章衔接留痕展示用。
     * @param readiness 章就绪态；与 [PrefetchReadiness] 交叉校验，后者优先。
     * @param pages 装配页清单；空清单且非 PENDING 按空章收口。
     * @param leadingBlankLines 章首空行数（标题 / 正文前空白折算留痕）。
     */
    data class ChapterSnapshot(
        val chapterId: String,
        val title: String,
        val readiness: ChapterReadiness,
        val pages: List<LinePageAssembler.AssembledPage>,
        val leadingBlankLines: Int,
    )

    /**
     * 阅读位置坐标（不可变；回源 [LinePageAssembler.AssemblyMapping] 偏移口径）。
     *
     * @param chapterId 当前章标识。
     * @param pageIndex 章内页下标（0 起）。
     * @param inPageOffset 页内偏移（与装配产物全局偏移同口径）；快照未给时取 0 兜底。
     */
    data class ReadingPosition(
        val chapterId: String,
        val pageIndex: Int,
        val inPageOffset: Int,
    )

    /**
     * 预取就绪结论快照（不可变；接线层从 [PrefetchWindowPlanner] 规划结果 + 缓存现状映射
     * 注入，本件只消费结论，不重算预取顺序 / 预算 / 水位）。
     * @param readyChapters 已在缓存 / 已装好可渲染的章 id 集。
     * @param pendingChapters 预取排队中、尚未装好的章 id 集。
     * @param abandoned 放弃 / 越界章留痕：章 id → 原因短句（回源预取件放弃标签）。
     */
    data class PrefetchReadiness(
        val readyChapters: Set<String>,
        val pendingChapters: Set<String>,
        val abandoned: Map<String, String>,
    )

    /**
     * 一次翻页意图（不可变；手势进度由上层喂入，本件不读触摸序列、不记历史）。
     * @param phase 手势相位；决定阈值闸口径。
     * @param direction 翻页方向；NEUTRAL 不产生落地翻页。
     * @param progress 拖拽进度闭区间 [0,1]；TAP / BUTTON 口径固定 1.0；非有限 / 越界拒入。
     * @param targetColumn 双列模式下意图作用列；其余模式为 [ColumnTarget.BOTH]。
     * @param queuedForward 合并窗口内累计前向请求数（不含本次）；负值拒入。
     * @param queuedBackward 合并窗口内累计后向请求数（不含本次）；负值拒入。
     */
    data class TurnRequest(
        val phase: GesturePhase,
        val direction: TurnDirection,
        val progress: Float,
        val targetColumn: ColumnTarget,
        val queuedForward: Int,
        val queuedBackward: Int,
    )

    // ─────────────────────────── 四、产物密封类型（不可变纯数据） ───────────────────────────

    /**
     * 可视窗槽位（不可变；渲染层按 [WindowSlot.role] 贴槽，拿不到内核可变状态）。
     *
     * @param role 槽位角色，决定绘制顺序。
     * @param chapterId 槽位归属章标识；占位槽为空串。
     * @param pageIndex 章内页下标；占位槽为 -1。
     * @param page 装配页产物；未就绪 / 占位槽为 `null`，留痕不造占位页。
     * @param ready 槽位内容是否已装好可渲染。
     * @param placeholder 是否留白占位槽（无内容可渲染，渲染层贴版心留白）。
     */
    data class WindowSlot(
        val role: SlotRole,
        val chapterId: String,
        val pageIndex: Int,
        val page: LinePageAssembler.AssembledPage?,
        val ready: Boolean,
        val placeholder: Boolean,
    )

    /**
     * 可视窗快照（不可变；当前应渲染的页集合与绘制顺序即 [slots] 清单次序）。
     *
     * @param mode 版式。
     * @param anchor 锚点阅读位置。
     * @param slots 渲染槽位清单；次序即绘制顺序。
     * @param neighborCachePages 本窗前后各缓存页数（输入留痕，不做淘汰计算）。
     * @param crossedChapters 本次裁决途经 / 接力的章 id 清单（含跳过的空章留痕）。
     */
    data class VisibleWindow(
        val mode: ViewMode,
        val anchor: ReadingPosition,
        val slots: List<WindowSlot>,
        val neighborCachePages: Int,
        val crossedChapters: List<String>,
    )

    /**
     * 未就绪兜底保留的待翻请求（不可变）：目标装好后由接线层按此步数续翻。
     *
     * @param direction 待翻方向。
     * @param steps 尚未落地的净翻页数（含合并窗口余量）。
     * @param targetHint 目标可读提示（章 / 页定位短句，可直接展示）。
     */
    data class PendingTurn(
        val direction: TurnDirection,
        val steps: Int,
        val targetHint: String,
    )

    /**
     * 换页裁决封闭结论：挂载 / 拖拽预览 / 落地翻页 / 回弹 / 未就绪停留 / 空态 / 非法 七态互斥，
     * 禁 `null`、禁裸抛运行时异常。
     */
    sealed interface TurnVerdict {

        /** 初始挂载 / 窗口重建：输入合法，当前可视窗齐备。 */
        data class Mounted(val window: VisibleWindow) : TurnVerdict

        /**
         * 拖拽预览：手指未抬起，窗仍为原窗；[thresholdPassed] 标注当前进度是否已过阈，
         * 供接线层决定松手后吸附还是回弹；本态不落地翻页。
         */
        data class Previewing(
            val window: VisibleWindow,
            val progress: Float,
            val thresholdPassed: Boolean,
            val direction: TurnDirection,
        ) : TurnVerdict

        /** 过阈 / 直接跳页：目标窗就绪，可开始翻向目标；动效曲线归 motion 单。
         * [queuedOverflow] 为超出合并硬顶、仍待续翻的步数，接线层保留队列不丢请求。 */
        data class Committed(
            val window: VisibleWindow,
            val direction: TurnDirection,
            val steps: Int,
            val queuedOverflow: Int,
            val crossedChapters: List<String>,
        ) : TurnVerdict

        /** 未过阈回弹：手势进度低于阈值，回到原窗；回弹动效归 motion 单。 */
        data class Bounced(val window: VisibleWindow, val reason: String) : TurnVerdict

        /** 未就绪兜底：目标章 / 页尚未装好，停留原窗并给可读提示；待翻请求保留待重试。 */
        data class Held(val window: VisibleWindow, val reason: String, val pending: PendingTurn) : TurnVerdict

        /** 空态：当前章与可到达邻居皆无内容可排；给可展示空态描述，不造占位页。 */
        data class EmptyState(val summary: String) : TurnVerdict

        /** 输入非法：位置 / 进度 / 队列 / 版式等维度非法；上层先修快照，不猜默认位置。 */
        data class Unacceptable(val reason: String) : TurnVerdict
    }

    // ─────────────────────────── 五、公开入口 ───────────────────────────

    /**
     * 挂载当前可视窗（初始进入 / 回弹复位 / 版式切换重建用）：定位锚点章 → 跳过空章 →
     * 按版式出槽位清单。不产生翻页意图。
     *
     * @param position 当前阅读位置。
     * @param chapters 章快照清单（顺序即书序）。
     * @param mode 可视版式。
     * @param readiness 预取就绪结论快照。
     * @param neighborCachePages 前后各缓存页数（留痕）；负值拒入。
     * @param companionPosition 对照双列右列位置；非双列模式或无对照书时为 `null`。
     */
    fun resolveWindow(
        position: ReadingPosition,
        chapters: List<ChapterSnapshot>,
        mode: ViewMode,
        readiness: PrefetchReadiness,
        neighborCachePages: Int = DEFAULT_NEIGHBOR_CACHE_PAGES,
        companionPosition: ReadingPosition? = null,
    ): TurnVerdict {
        val invalid = validateStatic(chapters, readiness, neighborCachePages, position.chapterId)
        if (invalid != null) return invalid

        val normalized = normalizeAnchor(chapters, position, mode, readiness)
        return when (normalized) {
            is AnchorOutcome.Resolved -> TurnVerdict.Mounted(
                buildWindow(chapters, normalized.position, mode, readiness, neighborCachePages, companionPosition, normalized.crossed),
            )
            is AnchorOutcome.HeldOut -> normalized.verdict
            is AnchorOutcome.EmptyOut -> TurnVerdict.EmptyState(normalized.summary)
        }
    }

    /**
     * 裁决一次翻页意图：阈值闸 → 合并连翻步数 → 逐页 / 逐章走查就绪态 → 出落地 / 回弹 /
     * 停留 / 空态结论。纯函数、确定性；不就地改动入参。
     *
     * @param current 当前可视窗（上一帧裁决产物；回弹 / 停留都回它）。
     * @param request 翻页意图（相位 / 方向 / 进度 / 合并队列）。
     * @param chapters 章快照清单。
     * @param mode 可视版式。
     * @param readiness 预取就绪结论快照。
     * @param neighborCachePages 前后各缓存页数（留痕）。
     * @param companionPosition 对照双列右列位置；口径同 [resolveWindow]。
     */
    fun arbitrate(
        current: VisibleWindow,
        request: TurnRequest,
        chapters: List<ChapterSnapshot>,
        mode: ViewMode,
        readiness: PrefetchReadiness,
        neighborCachePages: Int = DEFAULT_NEIGHBOR_CACHE_PAGES,
        companionPosition: ReadingPosition? = null,
    ): TurnVerdict {
        val invalid = validateStatic(chapters, readiness, neighborCachePages, current.anchor.chapterId)
        if (invalid != null) return invalid
        if (!request.progress.isFinite() || request.progress < -PROGRESS_EPSILON ||
            request.progress > 1f + PROGRESS_EPSILON
        ) {
            return TurnVerdict.Unacceptable(
                "翻页进度非法：${request.progress}（须为 [0,1] 内有限值）",
            )
        }
        if (request.queuedForward < 0 || request.queuedBackward < 0) {
            return TurnVerdict.Unacceptable(
                "连翻队列计数为负：前向 ${request.queuedForward} / 后向 ${request.queuedBackward}",
            )
        }

        // 拖拽中：不落地，只回预览与过阈标记；窗保持原窗。
        if (request.phase == GesturePhase.DRAGGING) {
            val passed = request.progress >= TURN_COMMIT_THRESHOLD - PROGRESS_EPSILON
            return TurnVerdict.Previewing(current, request.progress.coerceIn(0f, 1f), passed, request.direction)
        }

        // 未过阈松手：回弹原页。轻点 / 按钮直接过阈，不走进度阈值。
        if (request.phase == GesturePhase.RELEASED &&
            request.progress < TURN_COMMIT_THRESHOLD - PROGRESS_EPSILON
        ) {
            return TurnVerdict.Bounced(current, "拖拽进度 ${request.progress} 未达过阈线 $TURN_COMMIT_THRESHOLD，回弹原页")
        }

        if (request.direction == TurnDirection.NEUTRAL) {
            return TurnVerdict.Bounced(current, "翻页方向未定，停留原页")
        }

        val baseStep = if (request.direction == TurnDirection.FORWARD) 1 else -1
        val queuedNet = request.queuedForward - request.queuedBackward
        val rawSteps = baseStep + queuedNet
        val mergedSteps = rawSteps.coerceIn(-COALESCE_MAX_MERGED_TURNS, COALESCE_MAX_MERGED_TURNS)
        val overflow = rawSteps - mergedSteps

        if (mergedSteps == 0) {
            return TurnVerdict.Bounced(current, "合并后净翻页数为 0，停留原页")
        }

        // 对照双列：右列意图只走右列槽位身份，左列保持不动；其余意图走主锚点。
        val walkRightColumn = mode == ViewMode.VERTICAL_DUAL_COLUMN &&
            request.targetColumn == ColumnTarget.RIGHT
        val walkAnchor = if (walkRightColumn) {
            val rightSlot = current.slots.firstOrNull { it.role == SlotRole.RIGHT_COLUMN }
            if (rightSlot == null || rightSlot.placeholder || !rightSlot.ready) {
                return TurnVerdict.Held(
                    current,
                    "对照右列无已装好内容，停留原列待装",
                    PendingTurn(request.direction, abs(mergedSteps), "对照右列"),
                )
            }
            ReadingPosition(rightSlot.chapterId, rightSlot.pageIndex, current.anchor.inPageOffset)
        } else {
            current.anchor
        }

        val startIndex = chapters.indexOfFirst { it.chapterId == walkAnchor.chapterId }
        if (startIndex < 0) {
            return TurnVerdict.Held(
                current,
                "当前章「${walkAnchor.chapterId}」不在目录清单内，停留原页待接线层校正",
                PendingTurn(request.direction, abs(mergedSteps), "定位当前章失败"),
            )
        }

        val walk = walkChapters(
            chapters = chapters,
            startIndex = startIndex,
            startPage = walkAnchor.pageIndex,
            steps = mergedSteps,
            readiness = readiness,
        )

        return when (walk) {
            is WalkOutcome.Reached -> {
                val targetChapter = chapters[walk.chapterIndex]
                val walkedPosition = ReadingPosition(
                    chapterId = targetChapter.chapterId,
                    pageIndex = walk.pageIndex,
                    inPageOffset = current.anchor.inPageOffset,
                )
                // 右列翻页：主锚点不动，伴生位置换成走查结果；其余意图反之。
                val mainPosition = if (walkRightColumn) current.anchor else walkedPosition
                val companionPos = if (walkRightColumn) walkedPosition else companionPosition
                val targetWindow = buildWindow(
                    chapters = chapters,
                    anchor = mainPosition,
                    mode = mode,
                    readiness = readiness,
                    neighborCachePages = neighborCachePages,
                    companionPosition = companionPos,
                    crossed = walk.crossed,
                )
                TurnVerdict.Committed(targetWindow, request.direction, mergedSteps, overflow, walk.crossed)
            }
            is WalkOutcome.Blocked -> TurnVerdict.Held(
                current,
                walk.reason,
                PendingTurn(
                    direction = request.direction,
                    steps = walk.remainingSteps + overflow,
                    targetHint = walk.blockedChapterId,
                ),
            )
            is WalkOutcome.Boundary -> TurnVerdict.Held(
                current,
                walk.reason,
                PendingTurn(TurnDirection.NEUTRAL, 0, walk.reason),
            )
        }
    }

    // ─────────────────────────── 六、内部实现：校验 / 锚点归一 ───────────────────────────

    /** 静态公共校验：目录结构 / 就绪集 / 缓存页数 / 锚点键字段；合法返回 `null`。 */
    private fun validateStatic(
        chapters: List<ChapterSnapshot>,
        readiness: PrefetchReadiness,
        neighborCachePages: Int,
        anchorChapterId: String,
    ): TurnVerdict.Unacceptable? {
        if (chapters.isEmpty()) return null // 空目录走空态分支，不算非法输入。
        if (anchorChapterId.isBlank()) {
            return TurnVerdict.Unacceptable("锚点章标识为空白，位置键字段缺失")
        }
        if (neighborCachePages < 0) {
            return TurnVerdict.Unacceptable("邻居缓存页数为负：$neighborCachePages")
        }
        val duplicate = chapters.groupingBy { it.chapterId }.eachCount().entries.firstOrNull { it.value > 1 }
        if (duplicate != null) {
            return TurnVerdict.Unacceptable("章标识重复：「${duplicate.key}」出现 ${duplicate.value} 次，目录拓扑不唯一")
        }
        val blankId = chapters.firstOrNull { it.chapterId.isBlank() }
        if (blankId != null) {
            return TurnVerdict.Unacceptable("存在空白章标识的章快照，目录键字段缺失")
        }
        val badReady = readiness.readyChapters.firstOrNull { it.isBlank() }
        if (badReady != null) {
            return TurnVerdict.Unacceptable("就绪章集含空白标识：「$badReady」")
        }
        return null
    }

    /** 锚点归一结果：定位成功 / 停留兜底 / 空态三向。 */
    private sealed interface AnchorOutcome {
        data class Resolved(val position: ReadingPosition, val crossed: List<String>) : AnchorOutcome
        data class HeldOut(val verdict: TurnVerdict.Held) : AnchorOutcome
        data class EmptyOut(val summary: String) : AnchorOutcome
    }

    /**
     * 锚点归一：定位章 → 就绪态收口（空章前后搜寻非空就绪章；被未就绪章包围则停留兜底；
     * 全无内容空态）→ 页下标夹取。同输入归一结果唯一。
     */
    private fun normalizeAnchor(
        chapters: List<ChapterSnapshot>,
        position: ReadingPosition,
        mode: ViewMode,
        readiness: PrefetchReadiness,
    ): AnchorOutcome {
        if (chapters.isEmpty()) {
            return AnchorOutcome.EmptyOut("目录为空：没有可排版的章节。")
        }

        val index = chapters.indexOfFirst { it.chapterId == position.chapterId }
        val start = if (index >= 0) index else firstReadyIndex(chapters, readiness)

        if (start == null) {
            val pending = chapters.any { readinessOf(it, readiness) == ChapterReadiness.PENDING }
            return if (pending) {
                AnchorOutcome.HeldOut(
                    TurnVerdict.Held(
                        window = emptyWindow(chapters, position, mode, readiness),
                        reason = "当前无已装好的章节，邻居章仍在预取排队中，停留待装",
                        pending = PendingTurn(TurnDirection.NEUTRAL, 0, "等待章节排版完成"),
                    ),
                )
            } else {
                AnchorOutcome.EmptyOut("全书无正文内容：所有章节为空章或已越界。")
            }
        }

        var cursor = checkNotNull(start) { "空章兜底已返回，此处应非空" }
        val crossed = mutableListOf<String>()
        while (true) {
            val chapter = chapters[cursor]
            when (readinessOf(chapter, readiness)) {
                ChapterReadiness.READY -> {
                    val clampedPage = position.pageIndex.coerceIn(0, chapter.pages.lastIndex.coerceAtLeast(0))
                    val resolved = ReadingPosition(chapter.chapterId, clampedPage, position.inPageOffset)
                    return AnchorOutcome.Resolved(resolved, crossed.toList())
                }
                ChapterReadiness.EMPTY, ChapterReadiness.ABSENT -> {
                    val next = locateNeighbor(chapters, cursor, readiness, forward = true)
                        .takeIf { it is Neighbor.At }
                        ?: locateNeighbor(chapters, cursor, readiness, forward = false)
                    when (next) {
                        is Neighbor.At -> {
                            crossed += chapter.chapterId
                            crossed += next.skippedEmpties
                            cursor = next.index
                        }
                        is Neighbor.Pending -> return AnchorOutcome.HeldOut(holdPending(chapters, position, mode, readiness, chapters[next.index].chapterId))
                        Neighbor.Boundary ->
                            return AnchorOutcome.EmptyOut("当前章「${chapter.chapterId}」为空章，前后均无可用非空章。")
                        null -> return AnchorOutcome.EmptyOut("当前章「${chapter.chapterId}」为空章，前后均无可用非空章。")
                    }
                }
                ChapterReadiness.PENDING -> {
                    val neighbor = locateNeighbor(chapters, cursor, readiness, forward = true)
                        .takeIf { it is Neighbor.At }
                        ?: locateNeighbor(chapters, cursor, readiness, forward = false)
                    when (neighbor) {
                        is Neighbor.At -> {
                            crossed += chapter.chapterId
                            cursor = neighbor.index
                        }
                        is Neighbor.Pending, Neighbor.Boundary, null ->
                            return AnchorOutcome.HeldOut(holdPending(chapters, position, mode, readiness, chapter.chapterId))
                    }
                }
            }
        }
    }

    /** 未就绪停留兜底结论：空窗 + 可读提示 + 待翻请求留痕。 */
    private fun holdPending(
        chapters: List<ChapterSnapshot>,
        position: ReadingPosition,
        mode: ViewMode,
        readiness: PrefetchReadiness,
        chapterId: String,
    ): TurnVerdict.Held = TurnVerdict.Held(
        window = emptyWindow(chapters, position, mode, readiness),
        reason = "章「$chapterId」尚未装好（预取排队中），邻居章亦未就绪，停留待装",
        pending = PendingTurn(TurnDirection.NEUTRAL, 0, "等待「$chapterId」排版完成"),
    )

    /** 首个就绪非空章下标；无则 `null`。 */
    private fun firstReadyIndex(chapters: List<ChapterSnapshot>, readiness: PrefetchReadiness): Int? {
        val i = chapters.indexOfFirst { readinessOf(it, readiness) == ChapterReadiness.READY }
        return if (i >= 0) i else null
    }

    /** 空窗快照（兜底 / 空态留痕用）：无槽位，锚点保留原位置。 */
    private fun emptyWindow(
        chapters: List<ChapterSnapshot>,
        position: ReadingPosition,
        mode: ViewMode,
        readiness: PrefetchReadiness,
    ): VisibleWindow = VisibleWindow(
        mode = mode,
        anchor = position,
        slots = emptyList(),
        neighborCachePages = DEFAULT_NEIGHBOR_CACHE_PAGES,
        crossedChapters = chapters.filter { readinessOf(it, readiness) == ChapterReadiness.EMPTY }.map { it.chapterId },
    )

    // ─────────────────────────── 七、内部实现：逐页 / 逐章走查 ───────────────────────────

    /** 邻居章定位结果。 */
    private sealed interface Neighbor {
        data class At(val index: Int, val skippedEmpties: List<String>) : Neighbor
        data class Pending(val index: Int, val skippedEmpties: List<String>) : Neighbor
        object Boundary : Neighbor
    }

    /** 走查结果：到达目标 / 被未就绪章阻断 / 触全书边界。 */
    private sealed interface WalkOutcome {
        data class Reached(val chapterIndex: Int, val pageIndex: Int, val crossed: List<String>) : WalkOutcome
        data class Blocked(
            val reason: String,
            val remainingSteps: Int,
            val blockedChapterId: String,
            val crossed: List<String>,
        ) : WalkOutcome
        data class Boundary(val reason: String, val crossed: List<String>) : WalkOutcome
    }

    /**
     * 按步数逐页走查：章内逐页推进；章末 / 章首跨章衔接，空章跳过，未就绪章阻断停留。
     * 跨章不重复渲染同一页：落点恒为目标章首页（前向）或末页（后向），与离开页身份不同。
     */
    private fun walkChapters(
        chapters: List<ChapterSnapshot>,
        startIndex: Int,
        startPage: Int,
        steps: Int,
        readiness: PrefetchReadiness,
    ): WalkOutcome {
        var index = startIndex
        var page = startPage.coerceIn(0, chapters[index].pages.lastIndex.coerceAtLeast(0))
        var remaining = steps
        val crossed = mutableListOf<String>()

        while (remaining != 0) {
            val forward = remaining > 0
            val chapter = chapters[index]
            val pageCount = chapter.pages.size

            if (forward) {
                if (page < pageCount - 1) {
                    page += 1
                    remaining -= 1
                    continue
                }
                val neighbor = locateNeighbor(chapters, index, readiness, forward = true)
                when (neighbor) {
                    is Neighbor.Boundary ->
                        return WalkOutcome.Boundary("已到全书末页，无前向可翻内容", crossed.toList())
                    is Neighbor.Pending -> {
                        val hint = chapters[neighbor.index].chapterId
                        return WalkOutcome.Blocked(
                            "下一章「$hint」尚未装好（预取排队中），已停留本页，待装好转续翻",
                            remainingSteps = remaining,
                            blockedChapterId = hint,
                            crossed = crossed.toList(),
                        )
                    }
                    is Neighbor.At -> {
                        crossed += chapter.chapterId
                        crossed += neighbor.skippedEmpties
                        index = neighbor.index
                        page = 0
                        remaining -= 1
                    }
                }
            } else {
                if (page > 0) {
                    page -= 1
                    remaining += 1
                    continue
                }
                val neighbor = locateNeighbor(chapters, index, readiness, forward = false)
                when (neighbor) {
                    is Neighbor.Boundary ->
                        return WalkOutcome.Boundary("已到全书首页，无后向可翻内容", crossed.toList())
                    is Neighbor.Pending -> {
                        val hint = chapters[neighbor.index].chapterId
                        return WalkOutcome.Blocked(
                            "上一章「$hint」尚未装好（预取排队中），已停留本页，待装好转续翻",
                            remainingSteps = -remaining,
                            blockedChapterId = hint,
                            crossed = crossed.toList(),
                        )
                    }
                    is Neighbor.At -> {
                        crossed += chapter.chapterId
                        crossed += neighbor.skippedEmpties
                        index = neighbor.index
                        page = chapters[neighbor.index].pages.lastIndex
                        remaining += 1
                    }
                }
            }
        }
        return WalkOutcome.Reached(index, page, crossed.toList())
    }

    /** 沿方向扫邻居章：跳过空章 / 越界槽；遇到 PENDING 停下留痕；READY 落点返回下标。 */
    private fun locateNeighbor(
        chapters: List<ChapterSnapshot>,
        fromIndex: Int,
        readiness: PrefetchReadiness,
        forward: Boolean,
    ): Neighbor {
        val dir = if (forward) 1 else -1
        var i = fromIndex + dir
        val skipped = mutableListOf<String>()
        while (i in chapters.indices) {
            val chapter = chapters[i]
            when (readinessOf(chapter, readiness)) {
                ChapterReadiness.READY -> return Neighbor.At(i, skipped.toList())
                ChapterReadiness.EMPTY, ChapterReadiness.ABSENT -> {
                    skipped += chapter.chapterId
                    i += dir
                }
                ChapterReadiness.PENDING -> return Neighbor.Pending(i, skipped.toList())
            }
        }
        return Neighbor.Boundary
    }

    // ─────────────────────────── 八、内部实现：可视窗装配 ───────────────────────────

    /** 按版式把锚点位置装配成槽位清单；清单次序即绘制顺序；同身份页去重，跨章不重复渲染。 */
    private fun buildWindow(
        chapters: List<ChapterSnapshot>,
        anchor: ReadingPosition,
        mode: ViewMode,
        readiness: PrefetchReadiness,
        neighborCachePages: Int,
        companionPosition: ReadingPosition?,
        crossed: List<String>,
    ): VisibleWindow {
        val anchorIndex = chapters.indexOfFirst { it.chapterId == anchor.chapterId }
        val slots = when (mode) {
            ViewMode.SINGLE -> buildSingle(chapters, anchorIndex, anchor, readiness)
            ViewMode.DUAL -> buildDual(chapters, anchorIndex, anchor, readiness)
            ViewMode.VERTICAL_DUAL_COLUMN ->
                buildDualColumn(chapters, anchorIndex, anchor, companionPosition, readiness)
        }
        val distinct = slots.distinctBy { slotIdentity(it) }
        return VisibleWindow(
            mode = mode,
            anchor = anchor,
            slots = distinct,
            neighborCachePages = neighborCachePages,
            crossedChapters = crossed,
        )
    }

    /** 单页：主槽一张。 */
    private fun buildSingle(
        chapters: List<ChapterSnapshot>,
        anchorIndex: Int,
        anchor: ReadingPosition,
        readiness: PrefetchReadiness,
    ): List<WindowSlot> {
        if (anchorIndex < 0) return listOf(placeholderSlot(SlotRole.MAIN, anchor.chapterId))
        return listOf(slotFor(SlotRole.MAIN, chapters[anchorIndex], anchor.pageIndex, readiness))
    }

    /** 双页摊开：章内第 0 页坐右槽、左槽留白；其后左右成对，尾页右槽缺页留白。 */
    private fun buildDual(
        chapters: List<ChapterSnapshot>,
        anchorIndex: Int,
        anchor: ReadingPosition,
        readiness: PrefetchReadiness,
    ): List<WindowSlot> {
        if (anchorIndex < 0) {
            return listOf(
                placeholderSlot(SlotRole.LEFT, anchor.chapterId),
                placeholderSlot(SlotRole.RIGHT, anchor.chapterId),
            )
        }
        val chapter = chapters[anchorIndex]
        val last = chapter.pages.lastIndex
        val leftIndex: Int
        val rightIndex: Int
        if (anchor.pageIndex == 0) {
            leftIndex = -1
            rightIndex = 0
        } else {
            leftIndex = anchor.pageIndex - 1
            rightIndex = anchor.pageIndex
        }
        val left = if (leftIndex < 0) {
            placeholderSlot(SlotRole.LEFT, chapter.chapterId)
        } else {
            slotFor(SlotRole.LEFT, chapter, leftIndex, readiness)
        }
        val right = if (rightIndex > last) {
            placeholderSlot(SlotRole.RIGHT, chapter.chapterId)
        } else {
            slotFor(SlotRole.RIGHT, chapter, rightIndex, readiness)
        }
        return listOf(left, right)
    }

    /** 对照双列：左列原书锚点页，右列对照书伴生位置页；伴生缺失右槽留白。 */
    private fun buildDualColumn(
        chapters: List<ChapterSnapshot>,
        anchorIndex: Int,
        anchor: ReadingPosition,
        companionPosition: ReadingPosition?,
        readiness: PrefetchReadiness,
    ): List<WindowSlot> {
        val left = if (anchorIndex < 0) {
            placeholderSlot(SlotRole.LEFT_COLUMN, anchor.chapterId)
        } else {
            slotFor(SlotRole.LEFT_COLUMN, chapters[anchorIndex], anchor.pageIndex, readiness)
        }
        val right = if (companionPosition == null) {
            placeholderSlot(SlotRole.RIGHT_COLUMN, "")
        } else {
            val companionIndex = chapters.indexOfFirst { it.chapterId == companionPosition.chapterId }
            if (companionIndex < 0) {
                placeholderSlot(SlotRole.RIGHT_COLUMN, companionPosition.chapterId)
            } else {
                slotFor(SlotRole.RIGHT_COLUMN, chapters[companionIndex], companionPosition.pageIndex, readiness)
            }
        }
        return listOf(left, right)
    }

    /** 装配单槽：就绪态取页产物；PENDING 槽留痕未就绪；空章 / 越界槽留白。 */
    private fun slotFor(
        role: SlotRole,
        chapter: ChapterSnapshot,
        pageIndex: Int,
        readiness: PrefetchReadiness,
    ): WindowSlot {
        val r = readinessOf(chapter, readiness)
        if (r == ChapterReadiness.PENDING) {
            return WindowSlot(role, chapter.chapterId, pageIndex, null, ready = false, placeholder = false)
        }
        if (r == ChapterReadiness.EMPTY || r == ChapterReadiness.ABSENT || pageIndex !in chapter.pages.indices) {
            return placeholderSlot(role, chapter.chapterId)
        }
        val page = chapter.pages[pageIndex]
        return WindowSlot(role, chapter.chapterId, pageIndex, page, ready = true, placeholder = false)
    }

    /** 留白占位槽：无页不渲染内容，不造占位页。 */
    private fun placeholderSlot(role: SlotRole, chapterId: String): WindowSlot =
        WindowSlot(role, chapterId, pageIndex = -1, page = null, ready = false, placeholder = true)

    /** 槽位身份键：章 id + 页号；占位槽身份独立，不参与去重碰撞。 */
    private fun slotIdentity(slot: WindowSlot): Pair<String, Int> =
        if (slot.placeholder) slot.role.name to -1
        else slot.chapterId to slot.pageIndex

    /** 就绪态交叉校验：预取结论集优先，章快照 readiness 兜底。 */
    private fun readinessOf(chapter: ChapterSnapshot, readiness: PrefetchReadiness): ChapterReadiness =
        when {
            chapter.chapterId in readiness.readyChapters -> ChapterReadiness.READY
            chapter.chapterId in readiness.pendingChapters -> ChapterReadiness.PENDING
            else -> chapter.readiness
        }
}
