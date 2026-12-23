package io.legado.app.ui.book.read.sharecard

import android.net.Uri
import io.legado.app.core.compute.card.CardPlate
import io.legado.app.core.compute.card.DrawCommand
import io.legado.app.core.compute.card.ExportTask
import io.legado.app.core.compute.card.ShareCardBackground
import io.legado.app.core.compute.card.watermark.mark.WatermarkBox
import io.legado.app.core.compute.card.watermark.mark.WatermarkFit
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.core.compute.card.watermark.sign.GuardVerdict
import io.legado.app.core.compute.card.watermark.sign.SignatureBand
import io.legado.app.core.compute.card.watermark.sign.WatermarkTrace
import io.legado.app.core.compute.card.watermark.tile.LatticeCell
import io.legado.app.core.compute.card.watermark.tile.RotationAngle
import io.legado.app.core.compute.card.watermark.tile.TileCount
import io.legado.app.core.compute.card.watermark.tile.TileLattice

/**
 * 落文 · 书摘分享卡桥接件数据模型（X44 接线）。
 *
 * 职责边界：本包只消费 `core/compute/card` 与其 `watermark` 子包的**真实公开 API**，
 * 不向内核补适配层；版式丈量、换行行序列、中性绘制指令、水印落点全部由内核契约产出，
 * 渲染层（[ShareCardRenderer]）只把指令翻译成 Android Canvas 落笔，不自拟第二套版式。
 *
 * 兜底口径：书摘正文为空时 [ShareCardLayoutBridge.plan] 返回空表，导出层给确定失败原因，
 * 不产空卡、不崩；旧纯文本分享路径保留为主备兜底（见回执「主备关系」）。
 */

/**
 * 一张书摘卡的入参（阅读页装配；纯数据，不持平台对象）。
 *
 * @property bookTitle 书名（标题带文案）；空白由桥接层回落「未命名书籍」。
 * @property author 作者（出处 / 署名段）；可空白。
 * @property chapterTitle 章节标题（出处段）；可空白。
 * @property excerpt 摘正文；空白整张卡不生成。
 * @property progressText 进度脚注文案（章节序 / 百分比）；可空白，缺省不出现在脚注。
 */
data class ShareCardInput(
    val bookTitle: String,
    val author: String,
    val chapterTitle: String,
    val excerpt: String,
    val progressText: String,
)

/**
 * 水印开关 / 落点 / 位置 / 透明度配置。
 *
 * @property enabled 是否叠水印；关闭时帧内 [WatermarkPlacement] 为 null。
 * @property kind 水印落点档：角标小印 / 整幅斜纹 / 底部署名条（内核 [WatermarkKind] 三档封闭）。
 * @property anchor 角标锚点角；仅 [WatermarkKind.CornerStamp] 取用。
 * @property marginPx 安全边距（px）；越界钳制由内核 `WatermarkBox.clamp` 收口。
 * @property opacityOverride 自定义不透明度 0..1；null 取内核亮底档（0.12），越界由内核钳制。
 * @property stampText 署名 / 水印文案覆盖（三档通用）：角标 / 斜纹作水印印文；署名条档非空时替代出处脚注作署名；null 回落署名拼装（作者 · 出处）。
 */
data class ShareWatermarkConfig(
    val enabled: Boolean,
    val kind: WatermarkKind = WatermarkKind.CornerStamp,
    val anchor: WatermarkBox.Anchor = WatermarkBox.Anchor.BOTTOM_RIGHT,
    val marginPx: Int = 24,
    val opacityOverride: Float? = null,
    val stampText: String? = null,
)

/**
 * 水印落点的中性描述（渲染层翻译成 Canvas 落笔）。三档一一对应内核 watermark 能力：
 * 角标矩形 + 字号拟合 / 斜纹网格 + 旋转角 + 剔除格 / 署名条 + 遮挡守卫。
 */
sealed class WatermarkPlacement {

    /** 角标署名：贴角小印，盒位与拟合字号来自内核。 */
    data class Corner(
        val box: WatermarkBox,
        val fit: WatermarkFit,
        val opacity: Float,
        val text: String,
    ) : WatermarkPlacement()

    /** 整幅斜纹：满版网格 + 固定档旋转角；署名条相交格已整格剔除。 */
    data class Tiled(
        val lattice: TileLattice,
        val angle: RotationAngle,
        val kept: List<LatticeCell>,
        val count: TileCount,
        val trace: WatermarkTrace,
        val opacity: Float,
        val text: String,
        /** 格内折行序列（按格宽切好，行序自上而下）；空序列时渲染层回退单行原文。 */
        val lines: List<String> = emptyList(),
    ) : WatermarkPlacement()

    /** 底部署名条：条位经遮挡守卫下移收口；拟合字号守住可读下限。 */
    data class Signature(
        val band: SignatureBand,
        val fit: WatermarkFit,
        val guard: GuardVerdict,
        val opacity: Float,
        val text: String,
    ) : WatermarkPlacement()
}

/**
 * 一张待落卡的帧：版式丈量结果 + 中性指令序列 + 水印落点，全部来自内核契约。
 *
 * @property task 导出任务快照（建议文件名 / 目标像素 / 去重键），来自内核 `ExportPlanner`。
 * @property pageIndex 页序号（从 0 起）；长文摘分页时逐页一条。
 * @property pageCount 总页数；单卡为 1。
 * @property plate 三段版式丈量（书名 / 正文 / 出处带高与顶边 y）。
 * @property commands 有序中性绘制指令（矩形 / 线 / 文本）。
 * @property watermark 水印落点；关闭或无水印时为 null。
 * @property background 背景档（纸白 / 暗色 / 护眼 / 宣纸纹理）；缺省纸白，非法值由内核回落收口。
 */
data class ShareCardFrame(
    val task: ExportTask,
    val pageIndex: Int,
    val pageCount: Int,
    val plate: CardPlate,
    val commands: List<DrawCommand>,
    val watermark: WatermarkPlacement?,
    val background: ShareCardBackground = ShareCardBackground.PAPER,
)

/**
 * 单张导出产物回执：可分享 Uri + 路径文案 + 像素尺寸 + 压缩体积。
 *
 * @property fileName 落盘文件名（含扩展名）。
 * @property uri 可分享 Uri；MediaStore 为内容 Uri，低版本为文件 Uri；失败为 null。
 * @property pathText 路径文案（MediaStore 记相对目录，低版本记绝对路径），供回执与提示。
 * @property widthPx 位图宽（px）；@property heightPx 位图高（px）。
 * @property byteSize PNG 压缩后字节数。
 */
data class ExportedCard(
    val fileName: String,
    val uri: Uri?,
    val pathText: String,
    val widthPx: Int,
    val heightPx: Int,
    val byteSize: Long,
)

/**
 * 整批导出结果：成功条目 + 确定失败原因。
 *
 * @property items 成功落盘条目；部分失败时为已成功部分。
 * @property failureReason 失败原因文案；null 表示全部成功。空摘录 / 落盘异常均收口在此，
 * 不向 UI 抛异常。
 */
data class ShareCardExportResult(
    val items: List<ExportedCard>,
    val failureReason: String?,
)

/**
 * 一条来自真实划线 / 书签的书摘候选（多选清单条目；三期多选书摘用）。
 *
 * @property uid 回源键：来源 + 时间戳，供多选集合去重与回查 DAO 记录。
 * @property input 装配分享卡所需的五要素入参。
 * @property sourceLabel 来源标注：「划线」或「书签」，落卡出处段与清单分组展示。
 */
data class ShareExcerpt(
    val uid: String,
    val input: ShareCardInput,
    val sourceLabel: String,
)

/**
 * 批量导出选项（三期多选多卡 + 长图拼接）。
 *
 * @property stitchLongImage 多卡时是否再纵向拼接一张长图；单卡不拼。
 * @property gapPx 长图卡间留白（px）；不随卡面缩放。
 */
data class ShareCardBatchOptions(
    val stitchLongImage: Boolean = true,
    val gapPx: Int = 48,
)

/**
 * 长图拼接产物回执：与单卡 [ExportedCard] 同口径回显路径 / 尺寸 / 体积，另记卡数。
 *
 * @property cardCount 拼入长图的卡片张数。
 */
data class LongImageExport(
    val fileName: String,
    val uri: Uri?,
    val pathText: String,
    val widthPx: Int,
    val heightPx: Int,
    val byteSize: Long,
    val cardCount: Int,
)

/**
 * 批量导出结果：成功单卡条目 + 可选长图 + 确定失败原因。
 *
 * @property items 成功落盘的单卡条目；部分失败时为已成功部分。
 * @property longImage 长图拼接产物；未拼接 / 拼接失败为 null。
 * @property failureReason 失败原因文案；null 表示全部成功。空摘录 / 渲染异常 / 存储不足 / 落盘异常
 * 均收口在此，不向 UI 抛异常。
 */
data class ShareCardBatchResult(
    val items: List<ExportedCard>,
    val longImage: LongImageExport?,
    val failureReason: String?,
)
