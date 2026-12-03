package io.legado.app.ui.ocr

/**
 * WB324 · OCR 识别结果清洗与置信阈值判定状态模型（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：图片识别引擎返回的块列表混有低置信块与纯空白块，上层需要一份
 * 「识别块列表 + 置信阈值 → 清洗后文本块 + 丢弃留痕 + 显式空页态」的确定性归约。
 * 若用可变累积态加可空结果，空列表、置信度越界、阈值越界、序号重复、整页全丢这些
 * 边界会藏进默认值；本件把每条出口钉成 sealed 分支：已清洗态携带保留块、拼接文本、
 * 两类丢弃计数与留痕；空页态显式回报整页被丢；拒绝态携带原因码与定位明细，消费方
 * 按态穷尽分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只管「阈值过滤、空白块剔除、阅读顺序拼接、整页全丢空态」的出口形状与
 * 留痕模型；识别引擎调用、图像采集、视图渲染与段落排版分别归接线层与视觉层，本件不
 * 调识别引擎、不做 IO、不读系统时钟与配置。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.ocr` 非 import；同包类型可直接引用）。
 */

// ─────────────────────────── 输入模型 ───────────────────────────

/**
 * 一个识别块：阅读顺序号 [order] + 识别文本 [text] + 归一化置信度 [confidence]。
 *
 * [confidence] 口径为 [OcrCleanLimits.CONFIDENCE_MIN]..[OcrCleanLimits.CONFIDENCE_MAX]，
 * 越界在入口被拒，不进有效路径。[order] 为阅读顺序号，同号重复在入口被拒；保留块按
 * 本号升序稳定输出，不依赖输入插入序。
 *
 * @property order 阅读顺序号；同包内唯一。
 * @property text 识别文本；trim 后为空白的块在归约时丢弃并留痕。
 * @property confidence 归一化置信度，Float 显式判 [0,1]。
 */
data class OcrBlock(
    val order: Int,
    val text: String,
    val confidence: Float,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 清洗链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，归约器与测试都回源这里。
 */
object OcrCleanLimits {

    /**
     * 置信度下限：归一化口径 0f。
     *
     * 〔W21 兜底〕`docs/落文-规格切片/` 与既有识别相关件未给置信度条目；0f 为 OCR 通用
     * 归一化置信度下限，规格补条目后只改本常量。
     */
    const val CONFIDENCE_MIN: Float = 0f

    /**
     * 置信度上限：归一化口径 1f。
     *
     * 〔W21 兜底〕同上；1f 为 OCR 通用归一化置信度上限。
     */
    const val CONFIDENCE_MAX: Float = 1f

    /**
     * 保留块之间的拼接分隔符：逐行拼接用换行串。
     *
     * 〔W21 兜底〕识别块按行输出，行与行之间用换行分隔；不在代码面散落字面量。
     */
    const val BLOCK_SEPARATOR: String = "\n"
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/** 清洗拒绝原因码封闭集合：与归约器拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class OcrCleanRejectReason {

    /** 块列表为空：无底数可清洗；显式拒绝，不生成空页默认态。 */
    EMPTY_BLOCK_LIST,

    /** 块置信度越界：某块置信度低于 0f 或高于 1f，不在归一化口径内。 */
    CONFIDENCE_OUT_OF_RANGE,

    /** 阈值为负：置信阈值低于下限；整批拒绝，不落半批。 */
    THRESHOLD_NEGATIVE,

    /** 阈值超上限：置信阈值高于 1f，超过归一化口径；整批拒绝，不落半批。 */
    THRESHOLD_ABOVE_MAX,

    /** 块序号重复：两个及以上块共用同一阅读顺序号，阅读顺序无法稳定建立。 */
    DUPLICATE_ORDER_INDEX,
}

// ─────────────────────────── 丢弃留痕 ───────────────────────────

/** 块被丢弃的原因封闭集合：低置信与空白两类，互不混计。 */
enum class OcrDropReason {

    /** 置信度低于阈值：按 `OcrCleanPlanner` 阈值口径丢弃。 */
    LOW_CONFIDENCE,

    /** 文本空白：trim 后为空串，无可见字形。 */
    BLANK_TEXT,
}

/**
 * 单条丢弃留痕：记录被丢块的序号、规整后文本预览与丢弃原因，供上层对账与回溯。
 *
 * @property order 被丢块的阅读顺序号。
 * @property textPreview 规整（trim）后的文本预览；空白块预览为空串。
 * @property reason 丢弃原因。
 */
data class OcrDroppedTrace(
    val order: Int,
    val textPreview: String,
    val reason: OcrDropReason,
)

// ─────────────────────────── 三态 ───────────────────────────

/**
 * 清洗结果三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽三分支：[Cleaned] 给保留块与拼接文本；[EmptyPage] 显式回报
 * 整页被丢；[Rejected] 回退原因码与定位明细。空页由 [EmptyPage] 显式携带，不靠「块清单
 * 为空」这一歧义形态推断。
 */
sealed interface OcrCleanState {

    /**
     * 已清洗：至少一块保留；保留块按阅读序号升序稳定输出，拼接文本与两类丢弃计数显式回报。
     *
     * @property blocks 保留块清单（按 [OcrBlock.order] 升序）。
     * @property joinedText 保留块按 [OcrCleanLimits.BLOCK_SEPARATOR] 拼接后的文本。
     * @property droppedLowConfidence 低置信丢弃条数。
     * @property droppedBlank 空白块丢弃条数。
     * @property traces 全部丢弃块留痕（按序号升序）。
     * @property totalCount 输入块总数，恒等于调用方传入清单大小。
     * @property threshold 本轮生效置信阈值。
     */
    data class Cleaned(
        val blocks: List<OcrBlock>,
        val joinedText: String,
        val droppedLowConfidence: Int,
        val droppedBlank: Int,
        val traces: List<OcrDroppedTrace>,
        val totalCount: Int,
        val threshold: Float,
    ) : OcrCleanState

    /**
     * 空页：整页识别块全部被丢（空白或低置信）；显式空态，附留痕与计数对账。
     *
     * @property traces 全部丢弃块留痕（按序号升序）。
     * @property totalCount 输入块总数。
     * @property droppedLowConfidence 低置信丢弃条数。
     * @property droppedBlank 空白块丢弃条数。
     * @property threshold 本轮生效置信阈值。
     */
    data class EmptyPage(
        val traces: List<OcrDroppedTrace>,
        val totalCount: Int,
        val droppedLowConfidence: Int,
        val droppedBlank: Int,
        val threshold: Float,
    ) : OcrCleanState

    /**
     * 拒绝：空列表 / 置信度越界 / 阈值为负 / 阈值超上限 / 序号重复，未生效清洗。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与口径范围，供上层留痕。
     */
    data class Rejected(
        val reason: OcrCleanRejectReason,
        val detail: String,
    ) : OcrCleanState
}
