package io.legado.app.core.host.meanderblank

/**
 * 回纹边饰·空态归集主机。
 *
 * 归集三种空态：边宽为零、单元边长为零、线宽非法（非正）；
 * 各空态返回对应文案键与调整建议，负数输入判失败。
 *
 * 约定：
 * 1. 负数先拦截为失败；再按边宽、边长、线宽顺序判空态。
 * 2. 文案键为静态字符串，不触碰资源层；建议只描述整数参数方向。
 * 3. 纯 JVM，无平台依赖与协程。
 */
class MeanderBlankHost {

    /** 依据模型输入归集空态，返回四态之一。 */
    fun resolve(model: MeanderBlankModel): MeanderBlankState {
        if (model.borderWidth < 0L) {
            return MeanderBlankState.Failed(
                "边宽不能为负：borderWidth=${model.borderWidth}"
            )
        }
        if (model.unitSide < 0) {
            return MeanderBlankState.Failed(
                "单元边长不能为负：unitSide=${model.unitSide}"
            )
        }
        if (model.lineWidth < 0) {
            return MeanderBlankState.Failed(
                "线宽不能为负：lineWidth=${model.lineWidth}"
            )
        }

        if (model.borderWidth == 0L) {
            val stats = MeanderBlankStats(
                textKey = "meander.blank.zeroWidth",
                suggestion = "将边宽加大至正整数后再排布回纹",
                valid = false
            )
            return MeanderBlankState.Empty(stats, "边宽为零，边饰区域为空")
        }
        if (model.unitSide == 0) {
            val stats = MeanderBlankStats(
                textKey = "meander.blank.zeroUnit",
                suggestion = "将单元边长设定为正整数后再拆分单元",
                valid = false
            )
            return MeanderBlankState.Empty(stats, "单元边长为零，单元无法成立")
        }
        if (model.lineWidth <= 0) {
            val stats = MeanderBlankStats(
                textKey = "meander.blank.illegalLine",
                suggestion = "将线宽调整为正整数，当前线宽非法",
                valid = false
            )
            return MeanderBlankState.Empty(stats, "线宽非法：lineWidth=${model.lineWidth}")
        }

        val stats = MeanderBlankStats(
            textKey = "meander.line.ready",
            suggestion = "",
            valid = true
        )
        return MeanderBlankState.Ready(stats)
    }
}
