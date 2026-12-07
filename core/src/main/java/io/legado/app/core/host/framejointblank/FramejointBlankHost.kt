package io.legado.app.core.host.framejointblank

/**
 * 兜底分发主机：六种异常输入各走固定工厂，返回确定对象。
 * 口径约定：所有 safe* 字段必须为有限值；任何分支都不返回 null、不抛异常。
 */
class FramejointBlankHost {

    /** 空匾面：无有效尺寸，安全值全部回零，提示下游按空态排版。 */
    fun emptyPlaque(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = 0.0,
            rawHeight = 0.0,
            rawCount = 0,
            safeLength = 0.0,
            safeHeight = 0.0,
            safeCount = 0,
            caseTag = BlankCase.EMPTY_PLAQUE,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_EMPTY,
            note = "空匾面：无任何有效尺寸，按空态占位处理"
        )
    }

    /** 零匾长：长度为零无法布字，高度与字数取默认安全值。 */
    fun zeroLength(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = 0.0,
            rawHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            rawCount = FramejointBlankSpec.DEFAULT_COUNT,
            safeLength = 0.0,
            safeHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.ZERO_LENGTH,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_ZERO_LENGTH,
            note = "匾长为零：保留零长占位，其余尺寸取默认值"
        )
    }

    /** 负匾高：高度钳到下限，长度与字数取默认安全值。 */
    fun negativeHeight(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = FramejointBlankSpec.DEFAULT_LENGTH,
            rawHeight = -5.0,
            rawCount = FramejointBlankSpec.DEFAULT_COUNT,
            safeLength = FramejointBlankSpec.DEFAULT_LENGTH,
            safeHeight = FramejointBlankSpec.MIN_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.NEG_HEIGHT,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_NEG_HEIGHT,
            note = "匾高为负：高度钳到成匾下限，其余取默认值"
        )
    }

    /** 参数全 NaN：三项均非有限，安全值全部回退到默认口径。 */
    fun allNaN(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = Double.NaN,
            rawHeight = Double.NaN,
            rawCount = -1,
            safeLength = FramejointBlankSpec.DEFAULT_LENGTH,
            safeHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.ALL_NAN,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_NAN,
            note = "参数全为非有限值：安全值回退到默认匾口径"
        )
    }

    /** 极巨：长度超上限，钳到上限，避免下游面积计算溢出。 */
    fun oversize(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = Double.POSITIVE_INFINITY,
            rawHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            rawCount = FramejointBlankSpec.DEFAULT_COUNT,
            safeLength = FramejointBlankSpec.MAX_LENGTH,
            safeHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.OVERSIZE,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_OVERSIZE,
            note = "尺寸超上限：长度钳到上限，其余取默认值"
        )
    }

    /** 极微：尺寸低于下限，钳到下限，保证料足成匾。 */
    fun undersize(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = 0.2,
            rawHeight = 0.2,
            rawCount = FramejointBlankSpec.DEFAULT_COUNT,
            safeLength = FramejointBlankSpec.MIN_LENGTH,
            safeHeight = FramejointBlankSpec.MIN_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.UNDERSIZE,
            errorCode = FramejointBlankSpec.CODE_FALLBACK_UNDERSIZE,
            note = "尺寸低于下限：长宽钳到成匾下限，字数取默认值"
        )
    }

    /**
     * 统一入口：按原始参数路由到对应兜底分支或正常态。
     * 判定顺序先于几何比较：非有限值最优先，避免 NaN 参与大小比较产生误判。
     */
    fun resolve(length: Double, height: Double, count: Int): FramejointBlankModel {
        // 非有限值优先归全 NaN 分支：NaN 与无穷值无法进入任何几何比较。
        if (!length.isFinite() || !height.isFinite()) {
            return allNaN()
        }
        // 零长单独成支：长度为零时布字内幅为零，属空态相邻情形。
        if (length == 0.0) {
            return zeroLength()
        }
        // 负高单独成支：竖向尺寸为负，物理上不可能成匾。
        if (height < 0.0) {
            return negativeHeight()
        }
        // 极巨单独成支：超上限先于下限判断，避免被下限分支截胡。
        if (length > FramejointBlankSpec.MAX_LENGTH) {
            return oversize()
        }
        // 极微单独成支：长宽任一低于下限即钳制。
        if (length < FramejointBlankSpec.MIN_LENGTH || height < FramejointBlankSpec.MIN_HEIGHT) {
            return undersize()
        }
        // 字数非正也按极微兜底处理：无字面可布，安全字数回默认值。
        if (count <= 0) {
            return undersize()
        }
        // 全部通过：原样留存，安全值即原始值。
        return FramejointBlankModel(
            rawLength = length,
            rawHeight = height,
            rawCount = count,
            safeLength = length,
            safeHeight = height,
            safeCount = count,
            caseTag = BlankCase.NORMAL,
            errorCode = FramejointBlankSpec.CODE_OK,
            note = "输入通过校验，按正常匾面处理"
        )
    }

    /** 长度钳制口径：超上限归上限，低于下限归下限，非有限值回默认长。 */
    fun clampLength(raw: Double): Double {
        if (!raw.isFinite()) return FramejointBlankSpec.DEFAULT_LENGTH
        if (raw > FramejointBlankSpec.MAX_LENGTH) return FramejointBlankSpec.MAX_LENGTH
        if (raw < FramejointBlankSpec.MIN_LENGTH) return FramejointBlankSpec.MIN_LENGTH
        return raw
    }

    /** 高度钳制口径：负值与极微归下限，非有限值回默认高。 */
    fun clampHeight(raw: Double): Double {
        if (!raw.isFinite()) return FramejointBlankSpec.DEFAULT_HEIGHT
        if (raw < FramejointBlankSpec.MIN_HEIGHT) return FramejointBlankSpec.MIN_HEIGHT
        return raw
    }

    /** 按兜底情形取说明文字：与各工厂注释同源，便于展示层统一取词。 */
    fun fallbackNote(tag: BlankCase): String {
        return when (tag) {
            BlankCase.EMPTY_PLAQUE -> "空匾面占位"
            BlankCase.ZERO_LENGTH -> "零长匾占位"
            BlankCase.NEG_HEIGHT -> "负高已钳低限"
            BlankCase.ALL_NAN -> "非有限值回退默认"
            BlankCase.OVERSIZE -> "超巨已钳上限"
            BlankCase.UNDERSIZE -> "极微已钳下限"
            BlankCase.NORMAL -> "正常形制"
        }
    }

    /** 是否兜底条目：错误码非零即触发过兜底，供统计侧分流。 */
    fun isFallback(model: FramejointBlankModel): Boolean {
        return model.errorCode != FramejointBlankSpec.CODE_OK
    }

    /** 钳制幅度：安全长与原始长之差的绝对值，衡量兜底改动大小。 */
    fun deviation(model: FramejointBlankModel): Double {
        val raw = if (model.rawLength.isFinite()) model.rawLength else FramejointBlankSpec.DEFAULT_LENGTH
        return kotlin.math.abs(model.safeLength - raw)
    }

    /** 默认口径对象：所有兜底分支共用的基准安全值，便于统一回退。 */
    fun defaultModel(): FramejointBlankModel {
        return FramejointBlankModel(
            rawLength = FramejointBlankSpec.DEFAULT_LENGTH,
            rawHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            rawCount = FramejointBlankSpec.DEFAULT_COUNT,
            safeLength = FramejointBlankSpec.DEFAULT_LENGTH,
            safeHeight = FramejointBlankSpec.DEFAULT_HEIGHT,
            safeCount = FramejointBlankSpec.DEFAULT_COUNT,
            caseTag = BlankCase.NORMAL,
            errorCode = FramejointBlankSpec.CODE_OK,
            note = "默认安全口径"
        )
    }

    /** 是否正常条目：与兜底判定互补，供分流统计复用。 */
    fun isNormal(model: FramejointBlankModel): Boolean {
        return model.errorCode == FramejointBlankSpec.CODE_OK
    }

    /** 安全值摘要：把兜底后尺寸压成一行说明，供日志与占位文案使用。 */
    fun safeSummary(model: FramejointBlankModel): String {
        return "长 ${model.safeLength} 高 ${model.safeHeight} 字 ${model.safeCount}"
    }

    /** 校验安全值是否全部有限：兜底对象交付下游前的最后一道自检。 */
    fun safeValuesFinite(model: FramejointBlankModel): Boolean {
        return model.safeLength.isFinite() &&
            model.safeHeight.isFinite() &&
            model.safeCount >= 0
    }
}
