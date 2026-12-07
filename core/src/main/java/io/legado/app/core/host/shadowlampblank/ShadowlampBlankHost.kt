package io.legado.app.core.host.shadowlampblank

// 空态识别主机：把六种病态输入归到对应兜底档，输出结构完整的确定对象。
// 硬性要求：任何分支都不返回 null，也不向调用方抛异常。

/** 空态主机。无状态，同入参重复解析必得同结果（幂等）。 */
class ShadowlampBlankHost {

    /** 主入口：按 NaN → 空面具 → 零关节 → 负杆长 → 极巨 → 极微的顺序识别。
     *  顺序有意固定：NaN 比较恒为 false，必须最先单独判；
     *  空面具先于尺寸极值判断，避免零尺寸被极微分支抢走。 */
    fun resolve(input: BlankInput): BlankOut {
        if (allNan(input)) {
            return fallback(BlankKind.ALL_NAN)
        }
        if (input.height <= 0.0 && input.width <= 0.0) {
            return fallback(BlankKind.EMPTY_MASK)
        }
        if (input.jointCount == 0) {
            return fallback(BlankKind.ZERO_JOINT)
        }
        if (input.rodLength < 0.0) {
            return fallback(BlankKind.NEG_ROD)
        }
        if (input.height > ShadowlampBlankAnchor.VAST || input.width > ShadowlampBlankAnchor.VAST) {
            return fallback(BlankKind.VAST)
        }
        if (isTiny(input.height) || isTiny(input.width)) {
            return fallback(BlankKind.TINY)
        }
        return resolveNormal(input)
    }

    /** 空面具兜底：高宽皆空的入参，回填默认头偶尺寸。 */
    fun emptyMask(): BlankOut = fallback(BlankKind.EMPTY_MASK)

    /** 零关节兜底：无可动关节的入参，自由度记零。 */
    fun zeroJoint(): BlankOut = fallback(BlankKind.ZERO_JOINT)

    /** 负杆长兜底：杆长非法的入参，配比回填等称默认值。 */
    fun negativeRod(): BlankOut = fallback(BlankKind.NEG_ROD)

    /** 全 NaN 兜底：四个浮点参数全部缺失的入参。 */
    fun allNan(): BlankOut = fallback(BlankKind.ALL_NAN)

    /** 极巨兜底：尺寸超过实物量级上限的入参。 */
    fun vast(): BlankOut = fallback(BlankKind.VAST)

    /** 极微兜底：尺寸低于可测量下限的入参。 */
    fun tiny(): BlankOut = fallback(BlankKind.TINY)

    /** 审计入口：按四个维度分别判断是否有值，供录入页定位缺失项。 */
    fun audit(input: BlankInput): BlankInputAudit {
        val sizePresent = input.height.isFinite() && input.width.isFinite()
        val eyePresent = input.eyeSpacing.isFinite()
        val jointPresent = input.jointCount >= 0
        val rodPresent = input.rodLength.isFinite() && input.rodLength >= 0.0
        return BlankInputAudit(
            sizePresent = sizePresent,
            eyePresent = eyePresent,
            jointPresent = jointPresent,
            rodPresent = rodPresent
        )
    }

    /** 类别中文名：委托 Model 描述表。 */
    fun label(kind: String): String = BlankKindDescriptor.label(kind)

    /** 补救提示：委托 Model 描述表。 */
    fun remedy(kind: String): String = BlankKindDescriptor.remedy(kind)

    /** 默认输入样例：供上层在完全无入参时取一份可解析的占位输入。 */
    fun defaultInput(): BlankInput {
        return BlankInput(
            height = ShadowlampBlankAnchor.DEFAULT_HEIGHT,
            width = ShadowlampBlankAnchor.DEFAULT_WIDTH,
            eyeSpacing = ShadowlampBlankAnchor.DEFAULT_EYE,
            jointCount = ShadowlampBlankAnchor.DEFAULT_FREEDOM,
            rodLength = ShadowlampBlankAnchor.DEFAULT_ROD_RATIO * ShadowlampBlankAnchor.DEFAULT_HEIGHT
        )
    }

    /** 正常分支：自由度取关节数，杆长配比＝杆长 / 面高。
     *  走到这里时高宽已过空态与极值检查，分母为正可安全相除。 */
    private fun resolveNormal(input: BlankInput): BlankOut {
        val rodRatio = if (input.height > 0.0) input.rodLength / input.height else 0.0
        return BlankOut(
            kind = BlankKind.NORMAL,
            height = input.height,
            width = input.width,
            eyeSpacing = input.eyeSpacing,
            freedom = input.jointCount,
            rodRatio = rodRatio,
            fallbackApplied = false,
            errorCode = ShadowlampBlankCode.OK
        )
    }

    /** 全 NaN 判定：四个浮点参数都为 NaN 才算全缺；
     *  单个 NaN 仍可能落入其他病态档，由后续分支识别。 */
    private fun allNan(input: BlankInput): Boolean {
        return input.height.isNaN()
            && input.width.isNaN()
            && input.eyeSpacing.isNaN()
            && input.rodLength.isNaN()
    }

    /** 极微判定：数值为正且低于下限；零值已被空面具分支拦下。 */
    private fun isTiny(value: Double): Boolean {
        return value > 0.0 && value < ShadowlampBlankAnchor.TINY
    }

    /** 兜底对象构造：六类病态共用一套默认值，保证字段非空非 NaN。
     *  为什么默认杆长配比取 1.0：等称是最中性的操纵比例，不会暗示偏长偏短。 */
    private fun fallback(kind: String): BlankOut {
        return BlankOut(
            kind = kind,
            height = ShadowlampBlankAnchor.DEFAULT_HEIGHT,
            width = ShadowlampBlankAnchor.DEFAULT_WIDTH,
            eyeSpacing = ShadowlampBlankAnchor.DEFAULT_EYE,
            freedom = ShadowlampBlankAnchor.DEFAULT_FREEDOM,
            rodRatio = ShadowlampBlankAnchor.DEFAULT_ROD_RATIO,
            fallbackApplied = true,
            errorCode = ShadowlampBlankCode.FALLBACK
        )
    }
}
