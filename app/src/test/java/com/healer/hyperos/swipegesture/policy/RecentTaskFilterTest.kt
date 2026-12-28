package com.healer.hyperos.swipegesture.policy

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentTaskFilterTest {

    private fun task(
        id: Int,
        pkg: String,
        windowingMode: Int = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN,
        miniFlag: Boolean = false,
        freeformFlag: Boolean = false,
        className: String = "$pkg.MainActivity",
        displayId: Int = 0,
        isVisible: Boolean = false,
    ) = RecentTaskFilter.TaskSnapshot(
        taskId = id,
        packageName = pkg,
        className = className,
        windowingMode = windowingMode,
        isMiniWindowFlag = miniFlag,
        isFreeformFlag = freeformFlag,
        displayId = displayId,
        isVisible = isVisible,
    )

    @Test
    fun excludesFloatingMiniWindowAndPipWithoutMisidentifyingForegroundApp() {
        val tasks = listOf(
            task(10, "com.tencent.mm", windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM),
            task(11, "tv.danmaku.bili", windowingMode = RecentTaskFilter.WINDOWING_MODE_PINNED),
            task(12, "com.android.chrome"), // actual fullscreen foreground app
            task(13, "com.miui.home"),
            task(14, "com.example.notes"),
            task(15, "com.example.reader"),
        )

        val candidates = RecentTaskFilter.selectCandidates(
            tasks = tasks,
            blacklist = emptySet(),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )

        assertEquals(listOf("com.example.notes", "com.example.reader"), candidates.map { it.packageName })
    }

    @Test
    fun filtersOtherDisplaysDuplicatesBlacklistSystemPackagesAndPcFreeform() {
        val tasks = listOf(
            task(1, "com.example.current", displayId = 0),
            task(2, "com.example.external", displayId = 2),
            task(3, "com.android.systemui", displayId = 0),
            task(4, "android", displayId = 0),
            task(5, "com.example.pc", windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM, displayId = 0),
            task(6, "com.example.mini", miniFlag = true, displayId = 0),
            task(7, "com.example.classfree", className = "com.example.FreeformActivity", displayId = 0),
            task(8, "com.example.blocked", displayId = 0),
            task(9, "com.example.app1", displayId = 0),
            task(10, "com.example.app1", displayId = 0), // duplicate package
            task(11, "com.example.app2", displayId = 0),
        )

        val candidates = RecentTaskFilter.selectCandidates(
            tasks = tasks,
            blacklist = setOf("com.example.blocked"),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )

        assertEquals(listOf(9, 11), candidates.map { it.taskId })
        assertEquals(listOf("com.example.app1", "com.example.app2"), candidates.map { it.packageName })
    }

    @Test
    fun returnsEmptyWhenOnlyFloatingAndForegroundExistOrMaxCountZero() {
        val tasks = listOf(
            task(1, "com.tencent.mm", windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM),
            task(2, "com.android.chrome"),
        )
        assertTrue(
            RecentTaskFilter.selectCandidates(
                tasks = tasks,
                blacklist = emptySet(),
                maxCount = 5,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
                targetDisplayId = 0,
            ).isEmpty(),
        )
        assertTrue(
            RecentTaskFilter.selectCandidates(
                tasks = listOf(task(1, "a"), task(2, "b")),
                blacklist = emptySet(),
                maxCount = 0,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
            ).isEmpty(),
        )
    }

    @Test
    fun splitScreenExcludesBothVisiblePanesWhileKeepingBackgroundTasks() {
        val tasks = listOf(
            task(1, "tv.danmaku.bili", windowingMode = RecentTaskFilter.WINDOWING_MODE_MULTI_WINDOW, isVisible = true),
            task(2, "com.example.notes", windowingMode = RecentTaskFilter.WINDOWING_MODE_MULTI_WINDOW, isVisible = true),
            task(3, "com.android.chrome", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = false),
            task(4, "com.example.oldsplit", windowingMode = RecentTaskFilter.WINDOWING_MODE_MULTI_WINDOW, isVisible = false),
            task(5, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = false),
        )

        val candidates = RecentTaskFilter.selectCandidates(
            tasks = tasks,
            blacklist = emptySet(),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )

        assertEquals(listOf("com.android.chrome", "com.example.oldsplit"), candidates.map { it.packageName })
    }

    @Test
    fun workbenchPcModeFallsBackToSwitchingBetweenPcFreeformAppsWhileExcludingPip() {
        val tasks = listOf(
            task(1, "tv.danmaku.bili", windowingMode = RecentTaskFilter.WINDOWING_MODE_PINNED, isVisible = true),
            task(2, "com.android.chrome", windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM, isVisible = true),
            task(3, "com.example.notes", windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM, isVisible = true),
            task(4, "com.example.reader", windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM, isVisible = false),
            task(5, "com.example.blocked", windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM, isVisible = false),
            task(6, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = true),
        )

        val candidates = RecentTaskFilter.selectCandidates(
            tasks = tasks,
            blacklist = setOf("com.example.blocked"),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )

        assertEquals(listOf("com.example.notes", "com.example.reader"), candidates.map { it.packageName })
    }

    @Test
    fun workbenchPcModeAllowsInFreeformModeFlagWhileNormalModeStillExcludesIt() {
        // Workbench/PC mode: all user tasks report inFreeformMode == true, while PiP and genuine
        // mini-window flags must still be excluded.
        val workbenchTasks = listOf(
            task(1, "tv.danmaku.bili", windowingMode = RecentTaskFilter.WINDOWING_MODE_PINNED, isVisible = true),
            task(
                2,
                "com.tencent.mm",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM,
                miniFlag = true,
                freeformFlag = true,
                isVisible = true,
            ),
            task(
                3,
                "com.android.chrome",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
                freeformFlag = true,
                isVisible = true,
            ),
            task(
                4,
                "com.example.notes",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
                freeformFlag = true,
                isVisible = true,
            ),
            task(
                5,
                "com.example.reader",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN,
                freeformFlag = true,
                isVisible = false,
            ),
            task(6, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = true),
        )

        val workbenchCandidates = RecentTaskFilter.selectCandidates(
            tasks = workbenchTasks,
            blacklist = emptySet(),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )
        assertEquals(listOf("com.example.notes", "com.example.reader"), workbenchCandidates.map { it.packageName })

        // Normal mode: a fullscreen user app is active, so a task flagged with inFreeformMode
        // (even if windowingMode fell back to FULLSCREEN) must be excluded and must not steal foreground.
        val normalTasks = listOf(
            task(
                10,
                "com.tencent.mm",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN,
                freeformFlag = true,
                isVisible = true,
            ),
            task(11, "com.android.chrome", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = true),
            task(
                12,
                "com.example.floating",
                windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN,
                freeformFlag = true,
                isVisible = false,
            ),
            task(13, "com.example.notes", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, isVisible = false),
        )

        val normalCandidates = RecentTaskFilter.selectCandidates(
            tasks = normalTasks,
            blacklist = emptySet(),
            maxCount = 5,
            launcherPackage = "com.miui.home",
            systemUiPackage = "com.android.systemui",
            targetDisplayId = 0,
        )
        assertEquals(listOf("com.example.notes"), normalCandidates.map { it.packageName })
    }

    @Test
    fun homeWithSingleFloatingMiniWindowStillReturnsEmpty() {
        val tasks = listOf(
            task(1, "com.tencent.mm", windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM),
            task(2, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
        )

        assertTrue(
            RecentTaskFilter.selectCandidates(
                tasks = tasks,
                blacklist = emptySet(),
                maxCount = 5,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
                targetDisplayId = 0,
            ).isEmpty(),
        )
    }

    @Test
    fun workbenchFallbackExcludesMiniWindowClassNameAndHandlesTurkishLocale() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val tasks = listOf(
                task(
                    1,
                    "com.example.mini",
                    windowingMode = RecentTaskFilter.WINDOWING_MODE_FREEFORM,
                    className = "com.example.MINIWINDOWActivity",
                    isVisible = true,
                ),
                task(
                    2,
                    "com.android.chrome",
                    windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
                    freeformFlag = true,
                    isVisible = true,
                ),
                task(
                    3,
                    "com.example.notes",
                    windowingMode = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
                    freeformFlag = true,
                    isVisible = true,
                ),
                task(4, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            )

            val candidates = RecentTaskFilter.selectCandidates(
                tasks = tasks,
                blacklist = emptySet(),
                maxCount = 5,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
                targetDisplayId = 0,
            )

            assertEquals(listOf("com.example.notes"), candidates.map { it.packageName })
            assertTrue(RecentTaskFilter.isMiniWindow(tasks[0]))
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun systemUiOrAndroidTopTaskDoesNotStealForegroundWhileLauncherHomeStillAllowsRecentApps() {
        val withSystemUiOnTop = listOf(
            task(1, "com.android.systemui", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            task(2, "android", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            task(3, "com.android.chrome", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            task(4, "com.example.notes", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
        )
        assertEquals(
            listOf("com.example.notes"),
            RecentTaskFilter.selectCandidates(
                tasks = withSystemUiOnTop,
                blacklist = emptySet(),
                maxCount = 5,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
                targetDisplayId = 0,
            ).map { it.packageName },
        )

        val onHomeScreen = listOf(
            task(1, "com.miui.home", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            task(2, "com.android.chrome", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
            task(3, "com.example.notes", windowingMode = RecentTaskFilter.WINDOWING_MODE_FULLSCREEN),
        )
        assertEquals(
            listOf("com.android.chrome", "com.example.notes"),
            RecentTaskFilter.selectCandidates(
                tasks = onHomeScreen,
                blacklist = emptySet(),
                maxCount = 5,
                launcherPackage = "com.miui.home",
                systemUiPackage = "com.android.systemui",
                targetDisplayId = 0,
            ).map { it.packageName },
        )
    }
}
