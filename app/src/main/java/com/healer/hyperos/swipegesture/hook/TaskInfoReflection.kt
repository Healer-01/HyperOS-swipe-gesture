package com.healer.hyperos.swipegesture.hook

import com.healer.hyperos.swipegesture.policy.RecentTaskFilter
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Reflection helpers for extracting hidden Android / HyperOS `TaskInfo` metadata safely
 * across AOSP and vendor ROM variations.
 */
internal object TaskInfoReflection {

    /**
     * Reads a task's windowing mode (`WINDOWING_MODE_*`).
     *
     * Resolution order:
     * 1. `TaskInfo.getWindowingMode()` (standard AOSP method since Android 10).
     * 2. `task.configuration` (field or `getConfiguration()`) -> `windowConfiguration`
     *    (standard AOSP `Configuration.windowConfiguration` field, or `getWindowConfiguration()`)
     *    -> `getWindowingMode()` (or `mWindowingMode` field).
     * 3. Legacy `task.windowingMode` field.
     * 4. Fallback to [RecentTaskFilter.WINDOWING_MODE_FULLSCREEN].
     */
    fun readWindowingMode(task: Any): Int {
        runCatching {
            val mode = invokeZeroArgMethod(task, "getWindowingMode") as? Int
            if (mode != null) return mode
        }
        runCatching {
            val config = findField(task.javaClass, "configuration")?.get(task)
                ?: invokeZeroArgMethod(task, "getConfiguration")
                ?: return@runCatching
            val winConfig = findField(config.javaClass, "windowConfiguration")?.get(config)
                ?: invokeZeroArgMethod(config, "getWindowConfiguration")
                ?: return@runCatching
            val mode = (invokeZeroArgMethod(winConfig, "getWindowingMode") as? Int)
                ?: (findField(winConfig.javaClass, "mWindowingMode")?.get(winConfig) as? Int)
            if (mode != null) return mode
        }
        runCatching {
            val mode = findField(task.javaClass, "windowingMode")?.get(task) as? Int
            if (mode != null) return mode
        }
        return RecentTaskFilter.WINDOWING_MODE_FULLSCREEN
    }

    fun readIntField(target: Any, name: String, fallback: Int): Int = runCatching {
        (findField(target.javaClass, name)?.get(target) as? Int) ?: fallback
    }.getOrDefault(fallback)

    /**
     * Reads a boolean flag from either a field (including superclass fields) or a zero-arg
     * boolean method of the same name.
     */
    fun readBooleanFlag(target: Any, name: String): Boolean {
        runCatching {
            val field = findField(target.javaClass, name)
            if (field != null) {
                return (field.get(target) as? Boolean) ?: false
            }
        }
        runCatching {
            val value = invokeZeroArgMethod(target, name) as? Boolean
            if (value != null) return value
        }
        return false
    }

    fun findField(type: Class<*>, name: String): Field? {
        var current: Class<*>? = type
        while (current != null) {
            try {
                return current.getDeclaredField(name).apply { isAccessible = true }
            } catch (_: NoSuchFieldException) {
                current = current.superclass
            }
        }
        return null
    }

    private fun invokeZeroArgMethod(target: Any, name: String): Any? {
        val method = findZeroArgMethod(target.javaClass, name) ?: return null
        return method.invoke(target)
    }

    private fun findZeroArgMethod(type: Class<*>, name: String): Method? {
        var current: Class<*>? = type
        while (current != null) {
            try {
                return current.getDeclaredMethod(name).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                current = current.superclass
            }
        }
        return null
    }
}
