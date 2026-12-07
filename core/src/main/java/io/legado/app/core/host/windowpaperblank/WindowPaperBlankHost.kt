package io.legado.app.core.host.windowpaperblank

// 宿主件：类别判定、清洗归一与注记文案都收敛在这里。
// 任何脏输入都返回确定 Verdict，不返回 null、不抛异常；纯 JVM。

/**
 * 空态兜底宿主。
 * 宿主保留当前兜底结果；复位动作回到空态。判定与归一为纯函数，同一输入复算幂等。
 */
class WindowPaperBlankHost {

    // 当前状态，初始为空态
    private var state: WindowPaperBlankState = WindowPaperBlankState.Idle

    /** 读取当前状态快照（不可变）。 */
    fun state(): WindowPaperBlankState = state

    /**
     * 动作入口：Probe 触发兜底判定，Reset 回空态。
     * 分支两条语句以上加花括号。
     */
    fun act(action: WindowPaperBlankAction): WindowPaperBlankState {
        return when (action) {
            is WindowPaperBlankAction.Probe -> {
                state = WindowPaperBlankState.Handled(probe(action.input))
                state
            }
            WindowPaperBlankAction.Reset -> {
                state = WindowPaperBlankState.Idle
                state
            }
        }
    }

    /**
     * 对外探测入口：判定类别后归一为安全值，包装成 Verdict。
     * 适用条件：任何来源输入都经过本方法；内部不做可空返回。
     */
    fun probe(input: WindowPaperBlankInput): WindowPaperBlankVerdict {
        val kind = classify(input)
        return normalize(input, kind)
    }

    /**
     * 类别判定（按优先级从高到低短路）。
     * 优先级理由：
     * 1. 脏值最先拦：NaN 参与大小比较恒为 false，不先排除会漏判；
     * 2. 零格数先于负格数：0 是空格格，负数是负格数，成因不同；
     * 3. 零宽先于极巨/极微：0 既不大于上限也不小于下限，单列一类；
     * 4. 极巨先于极微：同一维不可能同时越两端，顺序不影响结果。
     */
    fun classify(input: WindowPaperBlankInput): WindowPaperBlankKind {
        if (isDirty(input.widthCm) || isDirty(input.heightCm)) {
            return WindowPaperBlankKind.ALL_NAN
        }
        if (input.cols == 0 || input.rows == 0) {
            return WindowPaperBlankKind.EMPTY_GRID
        }
        if (input.cols < 0 || input.rows < 0) {
            return WindowPaperBlankKind.NEGATIVE_COLS
        }
        if (input.widthCm == 0.0 || input.heightCm == 0.0) {
            return WindowPaperBlankKind.ZERO_WIDTH
        }
        if (input.widthCm > WindowPaperBlankConstants.MAX_CM ||
            input.heightCm > WindowPaperBlankConstants.MAX_CM ||
            input.cols > WindowPaperBlankConstants.MAX_COUNT ||
            input.rows > WindowPaperBlankConstants.MAX_COUNT
        ) {
            return WindowPaperBlankKind.HUGE
        }
        if (input.widthCm < WindowPaperBlankConstants.MIN_CM ||
            input.heightCm < WindowPaperBlankConstants.MIN_CM
        ) {
            return WindowPaperBlankKind.TINY
        }
        return WindowPaperBlankKind.CLEAN
    }

    /**
     * 按类别归一为安全值。
     * 各口径：
     * - ALL_NAN：宽高取默认尺寸，格数取默认格数；
     * - EMPTY_GRID：零格数抬到 1，尺寸保留；
     * - NEGATIVE_COLS：负格数抬到 1（不翻转符号，避免尺寸歧义），尺寸保留；
     * - ZERO_WIDTH：零尺寸抬到尺寸下限，格数保留；
     * - HUGE：尺寸截断到上下限之间，格数截断到 [1, 上限]；
     * - TINY：过小尺寸抬到下限，格数保留；
     * - CLEAN：直通，再过一遍安全区间兜底。
     */
    internal fun normalize(
        input: WindowPaperBlankInput,
        kind: WindowPaperBlankKind
    ): WindowPaperBlankVerdict {
        val width = when (kind) {
            WindowPaperBlankKind.ALL_NAN -> WindowPaperBlankConstants.DEFAULT_CM
            WindowPaperBlankKind.ZERO_WIDTH -> WindowPaperBlankConstants.MIN_CM
            WindowPaperBlankKind.HUGE -> clampDim(input.widthCm)
            WindowPaperBlankKind.TINY -> WindowPaperBlankConstants.MIN_CM
            else -> clampDim(input.widthCm)
        }
        val height = when (kind) {
            WindowPaperBlankKind.ALL_NAN -> WindowPaperBlankConstants.DEFAULT_CM
            WindowPaperBlankKind.ZERO_WIDTH -> WindowPaperBlankConstants.MIN_CM
            WindowPaperBlankKind.HUGE -> clampDim(input.heightCm)
            WindowPaperBlankKind.TINY -> WindowPaperBlankConstants.MIN_CM
            else -> clampDim(input.heightCm)
        }
        val cols = when (kind) {
            WindowPaperBlankKind.ALL_NAN -> WindowPaperBlankConstants.DEFAULT_COUNT
            WindowPaperBlankKind.EMPTY_GRID -> WindowPaperBlankConstants.MIN_COUNT
            WindowPaperBlankKind.NEGATIVE_COLS -> WindowPaperBlankConstants.MIN_COUNT
            else -> clampCount(input.cols)
        }
        val rows = when (kind) {
            WindowPaperBlankKind.ALL_NAN -> WindowPaperBlankConstants.DEFAULT_COUNT
            WindowPaperBlankKind.EMPTY_GRID -> WindowPaperBlankConstants.MIN_COUNT
            WindowPaperBlankKind.NEGATIVE_COLS -> WindowPaperBlankConstants.MIN_COUNT
            else -> clampCount(input.rows)
        }
        return WindowPaperBlankVerdict(
            kind = kind,
            normalizedWidthCm = width,
            normalizedHeightCm = height,
            normalizedCols = cols,
            normalizedRows = rows,
            handled = true,
            messageCode = kind.code
        )
    }

    /** 尺寸归一：脏值回默认值，合法值截断到 [下限, 上限]。 */
    private fun clampDim(value: Double): Double {
        if (isDirty(value)) return WindowPaperBlankConstants.DEFAULT_CM
        return value.coerceIn(WindowPaperBlankConstants.MIN_CM, WindowPaperBlankConstants.MAX_CM)
    }

    /** 格数归一：截断到 [1, 上限]；负值与零在此统一抬到 1。 */
    private fun clampCount(value: Int): Int {
        return value.coerceIn(WindowPaperBlankConstants.MIN_COUNT, WindowPaperBlankConstants.MAX_COUNT)
    }

    /** 判断浮点值是否为脏值：NaN 或正负无穷。 */
    private fun isDirty(value: Double): Boolean {
        return value.isNaN() || value.isInfinite()
    }

    /**
     * 生成中文注记：类别名加清洗后尺寸，供界面直接展示。
     * 文案与判定同源，避免界面各写一套导致兜底措辞漂移。
     */
    fun describe(verdict: WindowPaperBlankVerdict): String {
        return "${verdict.kind.label}：清洗为 ${verdict.normalizedWidthCm}×${verdict.normalizedHeightCm}cm，" +
            "格数 ${verdict.normalizedCols}×${verdict.normalizedRows}"
    }

    /** 输入是否合法直通：供调用方在探测前快速判断，不构造结果对象。 */
    fun isClean(input: WindowPaperBlankInput): Boolean {
        return classify(input) == WindowPaperBlankKind.CLEAN
    }

    /** 按消息码反查类别；找不到返回 null，不抛异常。 */
    fun kindByCode(code: String): WindowPaperBlankKind? {
        return WindowPaperBlankKind.values().firstOrNull { it.code == code }
    }

    /** 全部类别表：供界面渲染兜底类型图例，顺序与枚举声明一致。 */
    fun allKinds(): List<WindowPaperBlankKind> {
        return WindowPaperBlankKind.values().toList()
    }

    /**
     * 收集输入同时命中的全部边界条件（不短路）。
     * 为什么需要全量口径：表单要一次标红所有问题项；主判定仍按优先级取首类，
     * 本方法只用于提示罗列，不改变归一结果。
     */
    fun allIssues(input: WindowPaperBlankInput): List<WindowPaperBlankKind> {
        val issues = mutableListOf<WindowPaperBlankKind>()
        if (isDirty(input.widthCm) || isDirty(input.heightCm)) {
            issues.add(WindowPaperBlankKind.ALL_NAN)
        }
        if (input.cols == 0 || input.rows == 0) {
            issues.add(WindowPaperBlankKind.EMPTY_GRID)
        }
        if (input.cols < 0 || input.rows < 0) {
            issues.add(WindowPaperBlankKind.NEGATIVE_COLS)
        }
        if (input.widthCm == 0.0 || input.heightCm == 0.0) {
            issues.add(WindowPaperBlankKind.ZERO_WIDTH)
        }
        if (input.widthCm > WindowPaperBlankConstants.MAX_CM ||
            input.heightCm > WindowPaperBlankConstants.MAX_CM ||
            input.cols > WindowPaperBlankConstants.MAX_COUNT ||
            input.rows > WindowPaperBlankConstants.MAX_COUNT
        ) {
            issues.add(WindowPaperBlankKind.HUGE)
        }
        if (!isDirty(input.widthCm) && !isDirty(input.heightCm) &&
            (input.widthCm < WindowPaperBlankConstants.MIN_CM ||
                input.heightCm < WindowPaperBlankConstants.MIN_CM)
        ) {
            issues.add(WindowPaperBlankKind.TINY)
        }
        return issues
    }

    /** 类别短名：供列表行内紧凑展示，不附带清洗尺寸。 */
    fun shortLabel(kind: WindowPaperBlankKind): String = kind.label
}
