package io.legado.app.core.annotate

/**
 * 批注锚点漂移判定状态机：旧锚点偏移 / 区间 + 修订后新正文 → 漂移量 + 阈值闸 + 修正区间，
 * 纯规则内核（零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与
 * `io.legado.app.ui.*`，纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 为什么归 core：正文校订 / 段内增删后，旧批注坐标相对新正文漂了多少、是否还在可自动修正
 * 的容差内、修正后该挂哪个区间，是不依赖阅读页与持久化的纯坐标 + 文本比对口径；本件只持有
 * 数据模型、状态类型与阈值定义，纯函数判定见 [AnchorDriftCorrector]。
 *
 * 〔与同包既有件的分工〕
 * - [AnchorRelocator]：拿旧原片段跨章节做子串 / 前后文指纹 / 模糊窗口匹配，回答「批注钉回
 *   新正文哪个区间」；本件只在单篇新正文本体内比对旧偏移与片段位置，出漂移量与超阈闸，不做
 *   跨章消歧与编辑距离近似匹配。
 * - [AnchorShiftCorrector]：给定结构化插入 / 删除事件做坐标平移算术；本件输入是「旧偏移 +
 *   新正文」，不接收编辑事件序列。
 * - [AnnotationMerger]：同章相邻批注区间合并成段；本件不做列表归集与作者归集。
 * - [AnnotationFoldHeightFitter]：折叠窗高度折算；与坐标漂移无关。
 * - [AnnotationValidity]：按相似度判旧批注有效性处境并出处置结论；本件不出处置结论，只出
 *   漂移是否越阈。
 *
 * 〔口径冻结〕
 * - 区间 0 起始半开 `[start, end)`，与 [AnnotationAnchor] 同系；空区间 `start == end` 合法。
 * - 漂移量 `drift = 新起点 − 旧起点`，正为右移、负为左移；取绝对值与阈值比较。
 * - 六类边界全部走显式 sealed 拒绝态并携带中文原因，禁 `null` 兜底、禁静默降级、禁空白态。
 */
object AnchorDriftState {

    /**
     * 漂移容差（字符）：`|drift| ≤ 此值` 判可自动修正；超过即落
     * [RejectReason.DriftOverThreshold]，交上层走重新定位链路，内核不猜落点。
     *
     * 锚点既有件：`core/src/main/java/io/legado/app/core/annotate/AnchorRelocator.kt:39`
     * `OFFSET_TOLERANCE = 6`（候选距旧起点的就近加权容差）；本件漂移阈沿用同一就近容差口径
     * 6 字，避免同域出现两套相邻坐标容差。若调度层裁定漂移判定需独立阈值，改本常量一处即可。
     */
    const val DRIFT_TOLERANCE: Int = 6

    /**
     * 旧批注锚点（不可变纯数据；拒绝分支原值不丢，供上层回显备查）。
     *
     * @param oldStart 旧区间起点（含），0 起始章内坐标；负数为脏数据
     * @param oldEnd 旧区间止点（不含）；`oldStart == oldEnd` 为空区间，合法
     * @param excerpt 被覆盖的原文片段；作为在新正文中定位漂移位置的身份线索，空串无可对齐线索
     */
    data class DriftAnchor(
        val oldStart: Int,
        val oldEnd: Int,
        val excerpt: String,
    )

    /**
     * 修正后落点区间（不可变纯数据；半开 `[start, end)`）。
     *
     * @param start 修正后起点（含）
     * @param end 修正后止点（不含）
     * @param excerpt 定位命中的原文片段，与旧锚点片段同值留档
     */
    data class DriftRange(
        val start: Int,
        val end: Int,
        val excerpt: String,
    )

    /**
     * 拒绝原因六类，与「编辑后失效 / 重新定位」区分开：输入自身非法或越界、身份线索对不上、
     * 漂移越阈；数据补齐或重定位后可重试，全部携带中文短句，禁静默兜底。
     */
    enum class RejectReason {

        /** 偏移为负：旧起点 / 止点坐标含负值。 */
        OffsetNegative,

        /** 偏移越出新文本长度：旧起点或止点落在新正文长度之后（半开止点等于长度合法）。 */
        OffsetOutOfBounds,

        /** 旧区间与新文本无交集：片段为空、片段在新正文中找不到，或旧区间整体落在文本之外。 */
        NoOverlap,

        /** 漂移超阈值：`|drift|` 大于 [DRIFT_TOLERANCE]，自动修正不可信，需重新定位。 */
        DriftOverThreshold,

        /** 文本为空：新正文为空串，无位置可比。 */
        TextEmpty,

        /** 区间倒挂：旧起点 > 旧止点，或修正后新起点 > 新止点。 */
        RangeInverted,
    }

    /**
     * 漂移判定封闭结果两态：阈内已出修正区间 / 拒绝，互斥，禁 `null`。
     */
    sealed interface DriftState {

        /**
         * 阈内对齐：旧锚点在新正文的漂移量不超 [DRIFT_TOLERANCE]，已出修正区间。
         *
         * @param drift 漂移量（字符）；正为右移，负为左移
         * @param corrected 修正后落点区间
         */
        data class Aligned(
            val drift: Int,
            val corrected: DriftRange,
        ) : DriftState

        /**
         * 拒绝：六类边界之一未通过，本次判定不出修正区间；原值 / 线索保留在消息中备查。
         *
         * @param reason 拒绝口径（六类之一）
         * @param message 可直接展示给上层核对的中文短句
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
        ) : DriftState
    }
}
