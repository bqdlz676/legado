package io.legado.app.core.host.courtwallform

/**
 * 围合形制编排层。
 * 校验顺序写死为：先有限性、再符号、再几何可行性、最后配置上限。
 * 为什么是这个顺序：NaN 参与大小比较恒为 false，必须先拦；符号错误比几何错误更早暴露；
 * 几何可行性（净边长是否为正）依赖墙长与墙厚同时合法，所以排在二者之后。
 * 越界一律返回带错误码的确定结果，不抛异常，也不做静默翻转。
 */
class CourtwallFormHost {

    /**
     * 计算方形围屋形制。
     * 为什么校验与面积体积装配收口在这一个入口：有限性、符号、净边长可行性与楼数上限
     * 按固定顺序判定，外部不另拼轮廓公式，避免各调用方对吃空与超配边界各写一套口径。
     */
    fun evaluateSquare(input: FormInput): FormOutput {
        val length = input.length
        val thickness = input.thickness
        val towers = input.towers

        // 第一步：墙长有限性。NaN 与 ±Infinity 不参与几何比较，先拦下避免污染面积公式。
        if (!length.isFinite()) {
            return squareFail(FormCode.LENGTH_NON_FINITE, "墙长不是有限数值：$length")
        }
        // 第二步：墙长必须为正。长度为 0 或负值都围不出轮廓，统一归非正错误。
        if (length <= 0.0) {
            return squareFail(FormCode.LENGTH_NON_POSITIVE, "墙长必须大于 0，实际 $length")
        }
        // 第三步：墙厚有限性，理由同墙长。
        if (!thickness.isFinite()) {
            return squareFail(FormCode.THICKNESS_NON_FINITE, "墙厚不是有限数值：$thickness")
        }
        // 第四步：墙厚不可为负；负厚在物理上不存在，也不能折成正厚参与计算。
        if (thickness < 0.0) {
            return squareFail(FormCode.THICKNESS_NEGATIVE, "墙厚不可为负，实际 $thickness")
        }
        // 第五步：净边长 = 墙长 − 两道墙厚；<=0 说明墙厚吃掉了内部空间，形制不成立。
        val netSide = length - 2.0 * thickness
        if (netSide <= 0.0) {
            return squareFail(
                FormCode.THICKNESS_EATS_INTERIOR,
                "墙厚 $thickness 已吃掉内部空间，净边长 $netSide"
            )
        }
        // 第六步：角楼数非负；负楼数属于录入错误，不做取负翻转。
        if (towers < 0) {
            return squareFail(FormCode.TOWERS_NEGATIVE, "角楼数不可为负，实际 $towers")
        }
        // 第七步：角楼数超上限；围屋转角有限，超配不奖励，直接拒绝。
        if (towers > FormSpec.MAX_TOWERS) {
            return squareFail(
                FormCode.TOWERS_OVER_CAP,
                "角楼数 $towers 超过上限 ${FormSpec.MAX_TOWERS}"
            )
        }

        // 外轮廓按正方形计：单侧墙长即边长，外面积 = 边长平方。
        val outerArea = length * length
        // 内部净面积：四周各退一道墙厚，净边长平方。
        val netArea = netSide * netSide
        // 墙身体积：周长 4L × 墙厚 × 标准墙高；高度取常量口径，依据见 FormSpec。
        val wallVolume = 4.0 * length * thickness * FormSpec.STANDARD_WALL_HEIGHT
        // 覆盖角：生效楼数封顶四个转角，每座 90°，再封顶 360°。
        val effectiveTowers = towers.coerceAtMost(FormSpec.MAX_ACTIVE_TOWERS)
        val towerCoverageAngle = (effectiveTowers * FormSpec.DEG_PER_TOWER)
            .coerceAtMost(FormSpec.FULL_CIRCLE_DEG)

        return FormOutput(
            ok = true,
            code = FormCode.OK,
            message = "方形形制成立",
            outerArea = outerArea,
            netArea = netArea,
            wallVolume = wallVolume,
            towerCoverageAngle = towerCoverageAngle,
            towersUsed = towers,
        )
    }

    /** 计算矩形围屋形制：长边与短边分别校验，内部按两道墙厚同时内退。 */
    fun evaluateRect(input: RectFormInput): RectFormOutput {
        val length = input.length
        val width = input.width
        val thickness = input.thickness
        val towers = input.towers

        // 长边有限性校验，口径同方形墙长。
        if (!length.isFinite()) {
            return rectFail(FormCode.LENGTH_NON_FINITE, "长边不是有限数值：$length")
        }
        if (length <= 0.0) {
            return rectFail(FormCode.LENGTH_NON_POSITIVE, "长边必须大于 0，实际 $length")
        }
        // 短边有限性与符号校验；短边决定矩形是否扁到无法居住。
        if (!width.isFinite()) {
            return rectFail(FormCode.WIDTH_NON_FINITE, "短边不是有限数值：$width")
        }
        if (width <= 0.0) {
            return rectFail(FormCode.WIDTH_NON_POSITIVE, "短边必须大于 0，实际 $width")
        }
        if (!thickness.isFinite()) {
            return rectFail(FormCode.THICKNESS_NON_FINITE, "墙厚不是有限数值：$thickness")
        }
        if (thickness < 0.0) {
            return rectFail(FormCode.THICKNESS_NEGATIVE, "墙厚不可为负，实际 $thickness")
        }
        // 矩形净空：长、宽各退两道墙厚，任一方向净尺寸非正即判吃空。
        val netLength = length - 2.0 * thickness
        val netWidth = width - 2.0 * thickness
        if (netLength <= 0.0 || netWidth <= 0.0) {
            return rectFail(
                FormCode.THICKNESS_EATS_INTERIOR,
                "墙厚 $thickness 吃掉内部空间，净尺寸 $netLength × $netWidth"
            )
        }
        if (towers < 0) {
            return rectFail(FormCode.TOWERS_NEGATIVE, "角楼数不可为负，实际 $towers")
        }
        if (towers > FormSpec.MAX_TOWERS) {
            return rectFail(
                FormCode.TOWERS_OVER_CAP,
                "角楼数 $towers 超过上限 ${FormSpec.MAX_TOWERS}"
            )
        }

        // 外轮廓面积 = 长边 × 短边；周长 = 2 ×（长 + 宽）。
        val outerArea = length * width
        val netArea = netLength * netWidth
        val perimeter = 2.0 * (length + width)
        // 墙身体积沿用周长口径：周长 × 墙厚 × 标准墙高。
        val wallVolume = perimeter * thickness * FormSpec.STANDARD_WALL_HEIGHT
        val effectiveTowers = towers.coerceAtMost(FormSpec.MAX_ACTIVE_TOWERS)
        val towerCoverageAngle = (effectiveTowers * FormSpec.DEG_PER_TOWER)
            .coerceAtMost(FormSpec.FULL_CIRCLE_DEG)

        return RectFormOutput(
            ok = true,
            code = FormCode.OK,
            message = "矩形形制成立",
            outerArea = outerArea,
            netArea = netArea,
            perimeter = perimeter,
            wallVolume = wallVolume,
            towerCoverageAngle = towerCoverageAngle,
            towersUsed = towers,
        )
    }

    /** 方形失败结果构造：所有数值字段回 0，保证调用方拿到确定对象。 */
    private fun squareFail(code: Int, message: String): FormOutput = FormOutput(
        ok = false,
        code = code,
        message = message,
        outerArea = 0.0,
        netArea = 0.0,
        wallVolume = 0.0,
        towerCoverageAngle = 0.0,
        towersUsed = 0,
    )

    /** 矩形失败结果构造：口径同方形失败对象。 */
    private fun rectFail(code: Int, message: String): RectFormOutput = RectFormOutput(
        ok = false,
        code = code,
        message = message,
        outerArea = 0.0,
        netArea = 0.0,
        perimeter = 0.0,
        wallVolume = 0.0,
        towerCoverageAngle = 0.0,
        towersUsed = 0,
    )
}
