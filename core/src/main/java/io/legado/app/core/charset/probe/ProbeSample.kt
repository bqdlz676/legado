package io.legado.app.core.charset.probe

/**
 * 探测样本截取：只取头部一段字节送打分器，避免整本长文进入探测路径。
 */
object ProbeSample {

    private const val DEFAULT_MAX = 4096 // 默认样本上限；探测只依赖头部字节，足够判定编码

    /**
     * 取头部样本。maxBytes<=0 视为调用方未设限，回退默认上限；请求长度超过实际长度时夹紧到实际长度。
     */
    fun head(bytes: ByteArray, maxBytes: Int = DEFAULT_MAX): ByteArray {
        if (bytes.isEmpty()) return bytes // 空数组原样返回，省一次拷贝

        val cap = if (maxBytes <= 0) DEFAULT_MAX else maxBytes // 非正上限回退默认，避免空样本导致探测失真
        val end = if (cap >= bytes.size) bytes.size else cap // 超长夹紧；短于上限则整段返回
        return bytes.copyOf(end)
    }
}
