package com.healer.hyperos.swipegesture.policy

import com.healer.hyperos.swipegesture.ipc.CandidateApp
import java.util.Locale

/**
 * Pure filtering pipeline for recent running tasks across phone and tablet windowing modes.
 *
 * Handles floating mini-windows, picture-in-picture windows, launcher, SystemUI, user blacklist,
 * external displays, and duplicate package entries deterministically.
 */
object RecentTaskFilter {

    const val WINDOWING_MODE_FULLSCREEN = 1
    const val WINDOWING_MODE_PINNED = 2
    const val WINDOWING_MODE_FREEFORM = 5
    const val WINDOWING_MODE_MULTI_WINDOW = 6
    const val WINDOWING_MODE_PC_FREEFORM = 100

    data class TaskSnapshot(
        val taskId: Int,
        val packageName: String,
        val className: String = "",
        val windowingMode: Int = WINDOWING_MODE_FULLSCREEN,
        val isMiniWindowFlag: Boolean = false,
        val isFreeformFlag: Boolean = false,
        val displayId: Int = -1,
        val isVisible: Boolean = false,
    )

    fun isPinned(task: TaskSnapshot): Boolean =
        task.windowingMode == WINDOWING_MODE_PINNED

    fun isMiniWindow(task: TaskSnapshot): Boolean =
        task.isMiniWindowFlag || task.className.lowercase(Locale.ROOT).contains("miniwindow")

    fun isFloatingOrPinned(task: TaskSnapshot): Boolean {
        if (task.windowingMode == WINDOWING_MODE_PINNED ||
            task.windowingMode == WINDOWING_MODE_FREEFORM ||
            task.windowingMode == WINDOWING_MODE_PC_FREEFORM
        ) {
            return true
        }
        if (isMiniWindow(task) || task.isFreeformFlag) return true

        val lowerClass = task.className.lowercase(Locale.ROOT)
        return lowerClass.contains("freeform")
    }

    fun selectCandidates(
        tasks: List<TaskSnapshot>,
        blacklist: Set<String>,
        maxCount: Int,
        launcherPackage: String,
        systemUiPackage: String,
        targetDisplayId: Int = -1,
    ): List<CandidateApp> {
        if (maxCount <= 0 || tasks.size < 2) return emptyList()

        val displayTasks = if (targetDisplayId >= 0) {
            tasks.filter { it.displayId < 0 || it.displayId == targetDisplayId }
        } else {
            tasks
        }
        if (displayTasks.size < 2) return emptyList()

        // In normal phone/tablet mode at least one non-floating user app exists (fullscreen or
        // split-screen), so floating mini-windows and PiP are strictly excluded.
        // In tablet Workbench/PC mode all user apps run in FREEFORM / PC_FREEFORM windows; fall
        // back to switching between non-pinned freeform windows so the gesture stays functional.
        val hasNonFloatingUserApp = displayTasks.any { task ->
            !isFloatingOrPinned(task) &&
                !isSystemOrLauncher(task.packageName, launcherPackage, systemUiPackage)
        }
        val workbenchFreeformFallback = !hasNonFloatingUserApp

        // If a floating mini-window or PiP sits above the real foreground app, use the first
        // eligible task as the foreground reference so the currently visible app is not falsely
        // offered as the "previous app".
        val foregroundPkg = if (workbenchFreeformFallback) {
            displayTasks
                .firstOrNull {
                    !isNonLauncherSystem(it.packageName, systemUiPackage) &&
                        !isPinned(it) &&
                        !isMiniWindow(it)
                }
                ?.packageName
                ?: displayTasks.firstOrNull()?.packageName
        } else {
            displayTasks
                .firstOrNull {
                    !isNonLauncherSystem(it.packageName, systemUiPackage) &&
                        !isFloatingOrPinned(it)
                }
                ?.packageName
                ?: displayTasks.firstOrNull()?.packageName
        }

        // In tablet split-screen, both side-by-side panes are simultaneously visible on screen;
        // exclude visible MULTI_WINDOW siblings so switching targets background apps.
        val visibleSplitPackages = if (workbenchFreeformFallback) {
            emptySet()
        } else {
            displayTasks
                .asSequence()
                .filter { it.windowingMode == WINDOWING_MODE_MULTI_WINDOW && it.isVisible }
                .map { it.packageName }
                .filter { it.isNotBlank() }
                .toSet()
        }

        val result = ArrayList<CandidateApp>(maxCount)
        val seenPackages = HashSet<String>(maxCount * 2)

        for (task in displayTasks) {
            if (result.size >= maxCount) break
            val pkg = task.packageName
            if (isSystemOrLauncher(pkg, launcherPackage, systemUiPackage)) continue
            if (workbenchFreeformFallback) {
                if (isPinned(task) || isMiniWindow(task)) continue
            } else {
                if (isFloatingOrPinned(task)) continue
                if (pkg in visibleSplitPackages) continue
            }
            if (pkg == foregroundPkg) continue
            if (pkg in blacklist) continue
            if (!seenPackages.add(pkg)) continue

            result.add(CandidateApp(taskId = task.taskId, packageName = pkg, label = ""))
        }
        return result
    }

    private fun isNonLauncherSystem(
        pkg: String,
        systemUiPackage: String,
    ): Boolean = pkg.isBlank() || pkg == systemUiPackage || pkg == "android"

    private fun isSystemOrLauncher(
        pkg: String,
        launcherPackage: String,
        systemUiPackage: String,
    ): Boolean = pkg == launcherPackage || isNonLauncherSystem(pkg, systemUiPackage)
}
