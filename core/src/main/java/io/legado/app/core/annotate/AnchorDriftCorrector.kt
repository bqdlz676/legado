package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnchorDriftState.DriftState.Aligned
import io.legado.app.core.annotate.AnchorDriftState.DriftAnchor
import io.legado.app.core.annotate.AnchorDriftState.DriftRange
import io.legado.app.core.annotate.AnchorDriftState.DriftState
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.DriftOverThreshold
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.NoOverlap
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.OffsetNegative
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.OffsetOutOfBounds
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.RangeInverted
import io.legado.app.core.annotate.AnchorDriftState.RejectReason.TextEmpty
import io.legado.app.core.annotate.AnchorDriftState.DriftState.Rejected
import kotlin.math.abs

/**
 * 批注锚点漂移判定器：给定旧锚点偏移 / 区间与修订后新正文，出漂移量、阈值闸与修正区间的
 * 纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参；模型与阈值见 [AnchorDriftState]。
 * 本件只做单篇文本体内的位置比对与漂移算术；跨章重锚归 [AnchorRelocator]，编辑事件坐标
 * 平移归 [AnchorShiftCorrector]，有效性相似度处置归 [AnnotationValidity]，交互与回显归接线层。
 *
 * 〔判定顺序〕新正文空 → 偏移为负 → 旧区间倒挂 → 偏移越界 → 与新文本无交集 → 片段首现定位 →
 * 修正区间倒挂守卫 → 漂移超阈闸 → 阈内对齐。任一闸不过即返回对应 [Rejected]，不继续后续比对；
 * 同一输入两次调用结果一致（确定性），片段多次出现取首现位置。
 */
object AnchorDriftCorrector {

    /**
     * 漂移判定入口：先过六类边界闸，再在新正文中定位片段首现位置，算漂移量并过阈值闸。
     *
     * @param anchor 旧批注锚点（原值在拒绝消息中留档）
     * @param newBody 修订后新正文（单篇）；空串落 [RejectReason.TextEmpty]
     */
    fun evaluate(anchor: DriftAnchor, newBody: String): DriftState {
        if (newBody.isEmpty()) {
            return Rejected(TextEmpty, "新正文为空，无位置可比对旧锚点偏移")
        }
        if (anchor.oldStart < 0 || anchor.oldEnd < 0) {
            return Rejected(
                OffsetNegative,
                "旧锚点坐标含负值：起点 ${anchor.oldStart}、止点 ${anchor.oldEnd}，记录不可用",
            )
        }
        if (anchor.oldStart > anchor.oldEnd) {
            return Rejected(
                RangeInverted,
                "旧区间倒挂：起点 ${anchor.oldStart} > 止点 ${anchor.oldEnd}，记录不可用",
            )
        }
        if (anchor.oldStart > newBody.length) {
            return Rejected(
                OffsetOutOfBounds,
                "旧区间起点 ${anchor.oldStart} 越出新正文长度 ${newBody.length}",
            )
        }
        if (anchor.oldStart >= newBody.length) {
            return Rejected(
                NoOverlap,
                "旧区间起点 ${anchor.oldStart} 已在新正文长度 ${newBody.length} 处或之后，与新文本无交集",
            )
        }
        if (anchor.excerpt.isEmpty()) {
            return Rejected(NoOverlap, "锚点片段为空，新正文中无可对齐的身份线索")
        }

        val newStart = newBody.indexOf(anchor.excerpt)
        if (newStart < 0) {
            return Rejected(
                NoOverlap,
                "片段「${anchor.excerpt}」在新正文中无对应位置，旧区间与新文本无交集",
            )
        }
        // 旧区间宽度应与被覆盖片段长度一致；片段仍能命中正文但宽度对不上，属越界脏记录。
        if (anchor.oldEnd - anchor.oldStart != anchor.excerpt.length) {
            return Rejected(
                OffsetOutOfBounds,
                "旧区间 [${anchor.oldStart}, ${anchor.oldEnd}) 宽度 ${anchor.oldEnd - anchor.oldStart} 与片段长度 ${anchor.excerpt.length} 不符，记录不可用",
            )
        }

        val newEnd = newStart + anchor.excerpt.length
        if (newStart > newEnd) {
            return Rejected(RangeInverted, "修正后区间倒挂：新起点 $newStart > 新止点 $newEnd")
        }

        val drift = newStart - anchor.oldStart
        if (abs(drift) > AnchorDriftState.DRIFT_TOLERANCE) {
            return Rejected(
                DriftOverThreshold,
                "漂移量 $drift 字绝对值超过容差 ${AnchorDriftState.DRIFT_TOLERANCE}，自动修正不可信，需重新定位",
            )
        }
        return Aligned(
            drift = drift,
            corrected = DriftRange(start = newStart, end = newEnd, excerpt = anchor.excerpt),
        )
    }
}
