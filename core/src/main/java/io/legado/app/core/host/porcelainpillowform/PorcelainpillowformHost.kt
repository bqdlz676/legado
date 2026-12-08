package io.legado.app.core.host.porcelainpillowform

/**
 * 枕体形制推算宿主。
 * 职责：先做有限值与上下界校验，越界返回错误码而不抛异常；
 * 校验通过后按承枕面、需釉量、枕腔容积、胎釉质量四步推算，并给出枕形判定。
 *
 * 收口取舍：有限性检查先于上下界；三维度闭区间 (0, max]，上界等号原样接受、非正或超上限才越界；任一维度越界整体不成立，不出半有效状态；长宽比与承托面分档阈值按等号归属，贴线归较窄 / 较高一档；宽已校验为正再做除法禁除零；非法条目推算量回零、错误码与说明留痕，不抛异常。
 */
class PorcelainpillowformHost {

    /**
     * 推算枕体形制。
     * @param length 枕长（厘米）
     * @param width 枕宽（厘米）
     * @param height 枕高（厘米）
     * @return 固定结果对象；非法入参时推算量为 0.0，错误码见 Model 常量。
     */
    fun evaluate(length: Double, width: Double, height: Double): PillowFormResult {
        // 先判非有限值：NaN 与正负无穷参与乘除会扩散成 NaN，必须在第一步拦下。
        if (!length.isFinite()) {
            return PillowFormResult.invalid(ERR_LENGTH_NONFINITE, "枕长非有限值")
        }
        if (!width.isFinite()) {
            return PillowFormResult.invalid(ERR_WIDTH_NONFINITE, "枕宽非有限值")
        }
        if (!height.isFinite()) {
            return PillowFormResult.invalid(ERR_HEIGHT_NONFINITE, "枕高非有限值")
        }

        // 再判上下界：尺寸必须大于 0 且不超上限；任一维度越界即整体不成立，避免半有效状态。
        if (length <= 0.0 || length > PILLOW_LENGTH_MAX) {
            return PillowFormResult.invalid(ERR_LENGTH_OUT_OF_RANGE, "枕长越界")
        }
        if (width <= 0.0 || width > PILLOW_WIDTH_MAX) {
            return PillowFormResult.invalid(ERR_WIDTH_OUT_OF_RANGE, "枕宽越界")
        }
        if (height <= 0.0 || height > PILLOW_HEIGHT_MAX) {
            return PillowFormResult.invalid(ERR_HEIGHT_OUT_OF_RANGE, "枕高越界")
        }

        // 承枕面面积：枕面近似长方形，长乘宽即人枕卧时直接承托的面。
        val area = length * width

        // 弧度折减：枕面微弧，名义面积乘折减系数得实际承托面，避免高估可用枕面。
        val effectiveArea = area * FACE_CURVE_FACTOR

        // 长宽比：长除以宽；宽已校验为正，不存在除零。
        val aspectRatio = length / width

        // 枕形判定：按长宽比落方枕、长枕、扁枕三档，边界值归入较窄一档。
        val shapeLabel = classifyShape(aspectRatio)

        // 大小档判定：按有效承托面落大枕、中枕、小枕三档。
        val sizeLabel = classifySize(effectiveArea)

        // 外表面积：六面盒体近似，顶面与底面各一份，两个长边侧面与两个端面各一份。
        val surface = 2.0 * (length * width + length * height + width * height)

        // 需釉体积：表面积乘釉层厚度，再乘损耗系数；厚度为常量故不存在除零。
        val glazeNeeded = surface * GLAZE_LAYER_THICKNESS_CM * GLAZE_WASTAGE_FACTOR

        // 釉料质量：釉体积乘釉料密度，供备料与称重环节直接取用。
        val glazeWeight = glazeNeeded * GLAZE_DENSITY

        // 枕腔容积：外廓体积乘空腔占比；瓷枕中空以散热与减重，占比由壁厚与弧度折出。
        val cavityVolume = length * width * height * CAVITY_RATIO

        // 胎体实体体积：外廓体积扣除空腔，剩余为胎壁实体；壁厚仅作密度折算的背景参数。
        val bodyVolume = length * width * height - cavityVolume

        // 胎体质量：实体体积乘胎体密度。
        val bodyWeight = bodyVolume * BODY_DENSITY

        // 枕体估算总重：胎体质量加釉料质量，未含烧成收缩的二次修正。
        val totalWeight = bodyWeight + glazeWeight

        // 侧表面积：两个长边侧面加两个端面侧面，不含顶底两面。
        val sideArea = 2.0 * (length * height + width * height)

        // 底面积：枕底与床面接触的一面，长乘宽。
        val bottomArea = length * width

        // 素坯放量体积：成品外廓体积乘放量系数，预留烧成收缩。
        val greenBodyVolume = length * width * height * GREEN_BODY_EXPANSION

        // 用料体积：胎体实体加釉体积，供备料环节估算泥料与釉料总量。
        val materialVolume = bodyVolume + glazeNeeded

        return PillowFormResult.ok(
            area = area,
            effectiveArea = effectiveArea,
            aspectRatio = aspectRatio,
            glazeNeeded = glazeNeeded,
            glazeWeight = glazeWeight,
            cavityVolume = cavityVolume,
            bodyVolume = bodyVolume,
            bodyWeight = bodyWeight,
            totalWeight = totalWeight,
            shapeLabel = shapeLabel,
            sideArea = sideArea,
            bottomArea = bottomArea,
            greenBodyVolume = greenBodyVolume,
            materialVolume = materialVolume,
            sizeLabel = sizeLabel
        )
    }

    /** 重载：直接收 [PillowFormInput]，便于批量入参时逐件调用。 */
    fun evaluate(input: PillowFormInput): PillowFormResult =
        evaluate(input.length, input.width, input.height)

    /**
     * 枕形判定：长宽比小于方枕上限为方枕，小于长枕上限为长枕，其余为扁枕。
     * 理由：方枕接近正方形，长枕纵向略长，扁枕横向舒展；边界值归较窄一档，避免同名两属。
     */
    private fun classifyShape(aspectRatio: Double): String = when {
        aspectRatio <= ASPECT_SQUARE_MAX -> SHAPE_SQUARE
        aspectRatio <= ASPECT_LONG_MAX -> SHAPE_LONG
        else -> SHAPE_FLAT
    }

    /**
     * 大小档判定：承托面达到大枕下限为大枕，达到中枕下限为中枕，其余为小枕。
     * 理由：承托面决定卧枕舒展度，按面积分档比按体积分档更贴合使用场景。
     */
    private fun classifySize(effectiveArea: Double): String = when {
        effectiveArea >= SIZE_LARGE_AREA -> SIZE_LARGE
        effectiveArea >= SIZE_MEDIUM_AREA -> SIZE_MEDIUM
        else -> SIZE_SMALL
    }
}
