package io.legado.app.core.host.maskfaceform

// 面具形态测算主机：负责入参校验与三项比值计算。
// 设计原则：任何非法入参都返回带错误码的确定对象，方法签名上不抛异常；
// 调用方拿到结果后用 isValid 分流，坏数据不会污染排序主链路。

/** 测算主机。无状态，方法可被多线程重复调用，结果只依赖入参。 */
class MaskfaceFormHost {

    /** 主入口：先做有限值检查，再按尺寸、眼孔、关节、杆长顺序逐项判错。
     *  顺序有意固定：有限值不过则后续比值无意义，提前返回 NOT_FINITE；
     *  其余校验从整体尺寸到局部构件排列，便于日志按层级定位问题。 */
    fun evaluate(spec: MaskfaceFormSpec): MaskfaceFormResult {
        if (!allFinite(spec)) {
            return failure(MaskfaceFormCode.NOT_FINITE)
        }
        val sizeCode = checkSize(spec.height, spec.width)
        if (sizeCode != MaskfaceFormCode.OK) {
            return failure(sizeCode)
        }
        if (spec.eyeSpacing < 0.0 || spec.eyeSpacing > spec.width) {
            return failure(MaskfaceFormCode.BAD_EYE_SPACING)
        }
        if (spec.jointCount < 0) {
            return failure(MaskfaceFormCode.BAD_JOINT)
        }
        if (spec.rodLength < 0.0) {
            return failure(MaskfaceFormCode.BAD_ROD)
        }

        // 覆盖比：眼孔距占面宽的比例，越大说明镂空眼孔在脸谱上越开阔。
        val coverageRatio = spec.eyeSpacing / spec.width
        // 眼孔位比：眼孔距占面高的比例，用于判断眼孔在脸面上的高低位置。
        val eyeRatio = spec.eyeSpacing / spec.height
        // 自由度：关节数先截断到档位上限；截断而不是报错，因为多出的关节
        // 在演出中不可控，记为上限比记零更接近真实可动幅度。
        val freedom = spec.jointCount.coerceIn(0, MaskfaceFormAnchor.MAX_FREEDOM)
        // 杆长配比：主杆长与面高之比，用于判断杖头傀儡的操纵杆是否等称。
        val rodRatio = spec.rodLength / spec.height
        val note = MaskfaceFormAnchor.noteOf(spec.eyeSpacing, spec.width)

        return MaskfaceFormResult(
            coverageRatio = coverageRatio,
            eyeRatio = eyeRatio,
            freedom = freedom,
            rodRatio = rodRatio,
            errorCode = MaskfaceFormCode.OK,
            note = note
        )
    }

    /** 批量测算：逐条调用 evaluate，保持入参顺序；坏条目照常进入结果列表，
     *  由上层按 isValid 筛选。为什么不在这里过滤：Stats 需要统计坏条目占比。 */
    fun evaluateAll(specs: List<MaskfaceFormSpec>): List<MaskfaceFormResult> {
        val out = ArrayList<MaskfaceFormResult>(specs.size)
        for (spec in specs) {
            out.add(evaluate(spec))
        }
        return out
    }

    /** 审计入口：逐条校验并返回分项标记，不截断比值。
     *  适用条件：录入纠错页需要定位是哪一项不合格，而不只看总错误码。 */
    fun audit(spec: MaskfaceFormSpec): MaskfaceFormAudit {
        val finiteOk = allFinite(spec)
        val sizeOk = finiteOk && checkSize(spec.height, spec.width) == MaskfaceFormCode.OK
        val eyeOk = sizeOk && spec.eyeSpacing >= 0.0 && spec.eyeSpacing <= spec.width
        val jointOk = spec.jointCount >= 0
        val rodOk = finiteOk && spec.rodLength >= 0.0
        return MaskfaceFormAudit(
            finiteOk = finiteOk,
            sizeOk = sizeOk,
            eyeOk = eyeOk,
            jointOk = jointOk,
            rodOk = rodOk
        )
    }

    /** 覆盖比标签：委托给 Model 分档表，Host 不另写阈值。 */
    fun coverageLabel(result: MaskfaceFormResult): String {
        return MaskfaceFormLevel.coverageLabel(result.coverageRatio)
    }

    /** 杆长配比标签：委托给 Model 分档表。 */
    fun rodLabel(result: MaskfaceFormResult): String {
        return MaskfaceFormLevel.rodLabel(result.rodRatio)
    }

    /** 有效 / 无效拆分：供排期链路直接取有效条目，不必再读 isValid。 */
    fun splitValid(results: List<MaskfaceFormResult>): Pair<List<MaskfaceFormResult>, List<MaskfaceFormResult>> {
        val valid = ArrayList<MaskfaceFormResult>()
        val invalid = ArrayList<MaskfaceFormResult>()
        for (result in results) {
            if (result.isValid) {
                valid.add(result)
            } else {
                invalid.add(result)
            }
        }
        return valid to invalid
    }

    /** 有限值检查：NaN 与正负无穷都视为不可计算。
     *  为什么单独成方法：六个包各自有有限值口径，集中在这里避免散写。 */
    private fun allFinite(spec: MaskfaceFormSpec): Boolean {
        return spec.height.isFinite()
            && spec.width.isFinite()
            && spec.eyeSpacing.isFinite()
            && spec.rodLength.isFinite()
    }

    /** 尺寸校验：先判非正，再判极巨，最后判极微。
     *  极微档要求数值为正：零值已被非正分支拦下，不会误判成极微。 */
    private fun checkSize(height: Double, width: Double): Int {
        if (height <= 0.0 || width <= 0.0) {
            return MaskfaceFormCode.INVALID_SIZE
        }
        if (height > MaskfaceFormAnchor.VAST || width > MaskfaceFormAnchor.VAST) {
            return MaskfaceFormCode.TOO_VAST
        }
        if (height < MaskfaceFormAnchor.TINY || width < MaskfaceFormAnchor.TINY) {
            return MaskfaceFormCode.TOO_TINY
        }
        return MaskfaceFormCode.OK
    }

    /** 构造失败结果：比值字段填零，注记留空，保证返回对象结构完整。
     *  为什么比值填零而不是 NaN：上层做平均时零值可参与统计，NaN 会传染整列。 */
    private fun failure(code: Int): MaskfaceFormResult {
        return MaskfaceFormResult(
            coverageRatio = 0.0,
            eyeRatio = 0.0,
            freedom = 0,
            rodRatio = 0.0,
            errorCode = code,
            note = ""
        )
    }
}
