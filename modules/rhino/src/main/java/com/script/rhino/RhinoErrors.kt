package com.script.rhino

class RhinoInterruptError(override val cause: Throwable) : Error()

class RhinoRecursionError(): Error("Maximum recursion depth exceeded.")

/**
 * R15：脚本墙钟预算耗尽。解释器指令观察器周期性检查截止时刻，死循环 / 超长计算在此中断，
 * 由引擎入口包装为 [com.script.ScriptException] 上交宿主，避免拖住执行线程。
 */
class RhinoScriptTimeoutError(val budgetMillis: Long) :
    Error("Script execution exceeded ${budgetMillis}ms budget")
