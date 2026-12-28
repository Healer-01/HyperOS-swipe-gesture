package com.healer.hyperos.swipegesture.hook

import com.healer.hyperos.swipegesture.policy.RecentTaskFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskInfoReflectionTest {

    // Mirrors AOSP android.app.WindowConfiguration (getWindowingMode() + private mWindowingMode).
    private class FakeWindowConfigWithMethod(private val mode: Int) {
        @Suppress("unused")
        fun getWindowingMode(): Int = mode
    }

    private class FakeWindowConfigFieldOnly(
        @Suppress("unused")
        private val mWindowingMode: Int,
    )

    // Mirrors AOSP android.content.res.Configuration: exposes `windowConfiguration` FIELD,
    // NOT a `getWindowConfiguration()` method.
    private class FakeAospConfiguration(
        @Suppress("unused")
        val windowConfiguration: Any,
    )

    private open class FakeBaseTaskInfo(
        @Suppress("unused")
        val configuration: Any,
        @Suppress("unused")
        val displayId: Int = 0,
        @Suppress("unused")
        val inFreeformMode: Boolean = false,
    )

    private class FakeRunningTaskInfoWithGetter(
        configuration: Any,
        private val modeFromGetter: Int,
        displayId: Int = 0,
        inFreeformMode: Boolean = false,
        @Suppress("unused")
        val mIsMiniWindow: Boolean = false,
    ) : FakeBaseTaskInfo(configuration, displayId, inFreeformMode) {
        @Suppress("unused")
        fun getWindowingMode(): Int = modeFromGetter
    }

    private class FakeRunningTaskInfoFieldOnly(
        configuration: Any,
        displayId: Int = 0,
    ) : FakeBaseTaskInfo(configuration, displayId)

    private class FakeLegacyTask(
        @Suppress("unused")
        val windowingMode: Int,
        @Suppress("unused")
        val boxedFlag: Boolean? = true,
    ) {
        @Suppress("unused")
        fun inFreeformMode(): Boolean = true
    }

    @Test
    fun readsWindowingModeFromTaskInfoGetterAndSuperclassConfigurationField() {
        // 1. Canonical AOSP TaskInfo.getWindowingMode()
        val pcTask = FakeRunningTaskInfoWithGetter(
            configuration = FakeAospConfiguration(FakeWindowConfigWithMethod(RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM)),
            modeFromGetter = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
        )
        assertEquals(RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM, TaskInfoReflection.readWindowingMode(pcTask))

        // 2. AOSP Configuration.windowConfiguration FIELD (no getWindowConfiguration() method)
        // — previously this path threw NoSuchMethodException and fell back to FULLSCREEN (1)!
        val splitTask = FakeRunningTaskInfoFieldOnly(
            configuration = FakeAospConfiguration(FakeWindowConfigWithMethod(RecentTaskFilter.WINDOWING_MODE_MULTI_WINDOW)),
        )
        assertEquals(RecentTaskFilter.WINDOWING_MODE_MULTI_WINDOW, TaskInfoReflection.readWindowingMode(splitTask))

        val pipTask = FakeRunningTaskInfoFieldOnly(
            configuration = FakeAospConfiguration(FakeWindowConfigFieldOnly(RecentTaskFilter.WINDOWING_MODE_PINNED)),
        )
        assertEquals(RecentTaskFilter.WINDOWING_MODE_PINNED, TaskInfoReflection.readWindowingMode(pipTask))

        // 3. Legacy windowingMode field
        val legacyTask = FakeLegacyTask(RecentTaskFilter.WINDOWING_MODE_FREEFORM)
        assertEquals(RecentTaskFilter.WINDOWING_MODE_FREEFORM, TaskInfoReflection.readWindowingMode(legacyTask))

        // 4. Unknown object safely falls back to WINDOWING_MODE_FULLSCREEN
        assertEquals(RecentTaskFilter.WINDOWING_MODE_FULLSCREEN, TaskInfoReflection.readWindowingMode(Any()))
    }

    @Test
    fun readsBooleanFlagsFromFieldsBoxedFieldsSuperclassesAndZeroArgMethods() {
        val task = FakeRunningTaskInfoWithGetter(
            configuration = FakeAospConfiguration(FakeWindowConfigWithMethod(RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM)),
            modeFromGetter = RecentTaskFilter.WINDOWING_MODE_PC_FREEFORM,
            displayId = 2,
            inFreeformMode = true,
            mIsMiniWindow = true,
        )

        assertTrue(TaskInfoReflection.readBooleanFlag(task, "inFreeformMode"))
        assertTrue(TaskInfoReflection.readBooleanFlag(task, "mIsMiniWindow"))
        assertFalse(TaskInfoReflection.readBooleanFlag(task, "isMiniWindow"))
        assertEquals(2, TaskInfoReflection.readIntField(task, "displayId", -1))
        assertEquals(-1, TaskInfoReflection.readIntField(task, "nonExistentInt", -1))

        val methodAndBoxedTask = FakeLegacyTask(RecentTaskFilter.WINDOWING_MODE_FREEFORM, boxedFlag = true)
        assertTrue(TaskInfoReflection.readBooleanFlag(methodAndBoxedTask, "inFreeformMode"))
        assertTrue(TaskInfoReflection.readBooleanFlag(methodAndBoxedTask, "boxedFlag"))
        assertFalse(TaskInfoReflection.readBooleanFlag(methodAndBoxedTask, "missingFlag"))
    }
}
