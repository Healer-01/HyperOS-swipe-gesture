package com.healer.hyperos.swipegesture.policy

import android.annotation.SuppressLint
import android.view.InputDevice
import android.view.MotionEvent

/**
 * Pure input-source & button filter for edge swipe gestures across phones and tablets.
 *
 * Allows direct touch, active/Bluetooth styluses, and mouse/touchpad pointers (primary drag),
 * while rejecting non-pointer devices, raw unmapped touchpads, and secondary/back mouse clicks.
 */
object PointerInputPolicy {

    /** Hidden AOSP `MotionEvent.CLASSIFICATION_MULTI_FINGER_SWIPE` (3/4-finger touchpad swipe). */
    const val CLASSIFICATION_MULTI_FINGER_SWIPE: Int = 4

    /** Hidden AOSP `MotionEvent.TOOL_TYPE_PALM` (resting palm contact). */
    const val TOOL_TYPE_PALM: Int = 5

    private const val REJECTED_MOUSE_BUTTONS: Int =
        MotionEvent.BUTTON_SECONDARY or
            MotionEvent.BUTTON_TERTIARY or
            MotionEvent.BUTTON_BACK or
            MotionEvent.BUTTON_FORWARD

    /**
     * Tracks the owning `(deviceId, downTime)` pointer stream for an active edge gesture so
     * unrelated input devices (e.g. a bumped mouse/touchpad or a rejected right-click's `UP`)
     * can never corrupt, cancel, or prematurely commit an in-flight swipe gesture.
     */
    class StreamTracker {
        private var activeDeviceId: Int = Int.MIN_VALUE
        private var activeDownTime: Long = Long.MIN_VALUE

        var isTracking: Boolean = false
            private set

        fun begin(deviceId: Int, downTime: Long) {
            activeDeviceId = deviceId
            activeDownTime = downTime
            isTracking = true
        }

        fun matches(deviceId: Int, downTime: Long): Boolean =
            isTracking && activeDeviceId == deviceId && activeDownTime == downTime

        fun clear() {
            activeDeviceId = Int.MIN_VALUE
            activeDownTime = Long.MIN_VALUE
            isTracking = false
        }
    }

    /**
     * Returns true when [source] represents an allowed screen-space pointer device:
     * - [InputDevice.SOURCE_TOUCHSCREEN]
     * - [InputDevice.SOURCE_STYLUS] (including [InputDevice.SOURCE_BLUETOOTH_STYLUS])
     * - [InputDevice.SOURCE_MOUSE] (including keyboard trackpads mapped as `SOURCE_MOUSE | SOURCE_TOUCHPAD`)
     * - [InputDevice.SOURCE_UNKNOWN] (fallback for synthetic/legacy system events)
     */
    fun isAllowedSource(source: Int): Boolean {
        if (source == InputDevice.SOURCE_UNKNOWN) return true
        return matchesSource(source, InputDevice.SOURCE_TOUCHSCREEN) ||
            matchesSource(source, InputDevice.SOURCE_STYLUS) ||
            matchesSource(source, InputDevice.SOURCE_MOUSE)
    }

    /**
     * Validates button state on `ACTION_DOWN`.
     *
     * Rejects right-click, middle-click, and mouse side navigation buttons so pointer gestures
     * never hijack context menus or browser back/forward buttons near the screen edge.
     * Note: call ONLY on `ACTION_DOWN` (on `ACTION_UP`, `buttonState` is normally `0`).
     */
    fun isAllowedDownButtonState(buttonState: Int): Boolean =
        (buttonState and REJECTED_MOUSE_BUTTONS) == 0

    /**
     * Rejects multi-finger keyboard touchpad gestures (2-finger scroll, 3/4-finger swipe, pinch)
     * that Android's `TouchpadInputMapper` dispatches as synthetic `SOURCE_MOUSE` `DOWN`/`MOVE`
     * streams with `buttonState == 0`.
     */
    @SuppressLint("InlinedApi")
    fun isAllowedClassification(classification: Int): Boolean =
        classification != MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE &&
            classification != CLASSIFICATION_MULTI_FINGER_SWIPE &&
            classification != MotionEvent.CLASSIFICATION_PINCH

    /** Rejects resting palm contacts while allowing finger, stylus, eraser, mouse, and unknown tools. */
    fun isAllowedToolType(toolType: Int): Boolean = toolType != TOOL_TYPE_PALM

    /** Combined gate for `ACTION_DOWN` before arming edge-swipe tracking. */
    fun isAllowedDownEvent(
        source: Int,
        buttonState: Int,
        classification: Int = MotionEvent.CLASSIFICATION_NONE,
        toolType: Int = MotionEvent.TOOL_TYPE_UNKNOWN,
    ): Boolean = isAllowedSource(source) &&
        isAllowedDownButtonState(buttonState) &&
        isAllowedClassification(classification) &&
        isAllowedToolType(toolType)

    private fun matchesSource(actual: Int, required: Int): Boolean =
        (actual and required) == required
}
