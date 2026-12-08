package io.legado.app.core.keymap.defaults

import io.legado.app.core.keymap.map.ShortcutBinding

/**
 * 绑定兜底：空表回出厂默认，绝不把空白态交给上层；非空表原样透传。
 */
object BindingFallback {

    // 兜底：仅在列表为空时补默认；null 不进入本层契约，上层自行保证非空引用
    fun ensure(bindings: List<ShortcutBinding>): List<ShortcutBinding> =
        if (bindings.isEmpty()) DefaultBindings.of() else bindings
}
