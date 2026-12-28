package com.healer.hyperos.swipegesture.policy

import android.view.InputDevice
import android.view.MotionEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PointerInputPolicyTest {

    @Test
    fun allowsTouchscreenStylusMouseAndUnknownSources() {
        assertTrue(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_TOUCHSCREEN))
        assertTrue(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_STYLUS))
        assertTrue(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_BLUETOOTH_STYLUS))
        assertTrue(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_MOUSE))
        assertTrue(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_UNKNOWN))

        // Real Pad 8 Pro composite sources from dumpsys input:
        // Touch + Stylus digitizer and keyboard cover touchpad (MOUSE | TOUCHPAD).
        assertTrue(
            PointerInputPolicy.isAllowedSource(
                InputDevice.SOURCE_TOUCHSCREEN or InputDevice.SOURCE_STYLUS,
            ),
        )
        assertTrue(
            PointerInputPolicy.isAllowedSource(
                InputDevice.SOURCE_MOUSE or InputDevice.SOURCE_TOUCHPAD,
            ),
        )
    }

    @Test
    fun rejectsNonPointerAndUnmappedInputSources() {
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_KEYBOARD))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_DPAD))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_JOYSTICK))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_GAMEPAD))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_TRACKBALL))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_ROTARY_ENCODER))
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_MOUSE_RELATIVE))
        // Raw touchpad without screen-space MOUSE mapping should not be accepted.
        assertFalse(PointerInputPolicy.isAllowedSource(InputDevice.SOURCE_TOUCHPAD))
    }

    @Test
    fun downButtonStateAllowsTouchStylusAndPrimaryMouseButRejectsSecondaryButtons() {
        assertTrue(PointerInputPolicy.isAllowedDownButtonState(0))
        assertTrue(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_PRIMARY))
        assertTrue(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_STYLUS_PRIMARY))
        assertTrue(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_STYLUS_SECONDARY))

        assertFalse(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_SECONDARY))
        assertFalse(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_TERTIARY))
        assertFalse(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_BACK))
        assertFalse(PointerInputPolicy.isAllowedDownButtonState(MotionEvent.BUTTON_FORWARD))
        assertFalse(
            PointerInputPolicy.isAllowedDownButtonState(
                MotionEvent.BUTTON_PRIMARY or MotionEvent.BUTTON_SECONDARY,
            ),
        )
    }

    @Test
    fun rejectsTouchpadMultiFingerClassificationsAndPalmContacts() {
        assertTrue(PointerInputPolicy.isAllowedClassification(MotionEvent.CLASSIFICATION_NONE))
        assertTrue(PointerInputPolicy.isAllowedClassification(MotionEvent.CLASSIFICATION_AMBIGUOUS_GESTURE))
        assertTrue(PointerInputPolicy.isAllowedClassification(MotionEvent.CLASSIFICATION_DEEP_PRESS))

        assertFalse(PointerInputPolicy.isAllowedClassification(MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE))
        assertFalse(PointerInputPolicy.isAllowedClassification(PointerInputPolicy.CLASSIFICATION_MULTI_FINGER_SWIPE))
        assertFalse(PointerInputPolicy.isAllowedClassification(MotionEvent.CLASSIFICATION_PINCH))

        assertTrue(PointerInputPolicy.isAllowedToolType(MotionEvent.TOOL_TYPE_UNKNOWN))
        assertTrue(PointerInputPolicy.isAllowedToolType(MotionEvent.TOOL_TYPE_FINGER))
        assertTrue(PointerInputPolicy.isAllowedToolType(MotionEvent.TOOL_TYPE_STYLUS))
        assertTrue(PointerInputPolicy.isAllowedToolType(MotionEvent.TOOL_TYPE_MOUSE))
        assertTrue(PointerInputPolicy.isAllowedToolType(MotionEvent.TOOL_TYPE_ERASER))
        assertFalse(PointerInputPolicy.isAllowedToolType(PointerInputPolicy.TOOL_TYPE_PALM))

        val touchpadMouseSource = InputDevice.SOURCE_MOUSE or InputDevice.SOURCE_TOUCHPAD
        // Single-finger click-drag on touchpad is allowed.
        assertTrue(
            PointerInputPolicy.isAllowedDownEvent(
                source = touchpadMouseSource,
                buttonState = MotionEvent.BUTTON_PRIMARY,
                classification = MotionEvent.CLASSIFICATION_NONE,
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
            ),
        )
        // 2-finger scroll / 3-finger swipe / pinch from keyboard touchpad (buttonState=0) must be blocked.
        assertFalse(
            PointerInputPolicy.isAllowedDownEvent(
                source = touchpadMouseSource,
                buttonState = 0,
                classification = MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE,
                toolType = MotionEvent.TOOL_TYPE_FINGER,
            ),
        )
        assertFalse(
            PointerInputPolicy.isAllowedDownEvent(
                source = touchpadMouseSource,
                buttonState = 0,
                classification = PointerInputPolicy.CLASSIFICATION_MULTI_FINGER_SWIPE,
                toolType = MotionEvent.TOOL_TYPE_FINGER,
            ),
        )
        assertFalse(
            PointerInputPolicy.isAllowedDownEvent(
                source = touchpadMouseSource,
                buttonState = 0,
                classification = MotionEvent.CLASSIFICATION_PINCH,
                toolType = MotionEvent.TOOL_TYPE_FINGER,
            ),
        )
        // Resting palm on touchscreen while holding stylus must be blocked.
        assertFalse(
            PointerInputPolicy.isAllowedDownEvent(
                source = InputDevice.SOURCE_TOUCHSCREEN,
                buttonState = 0,
                classification = MotionEvent.CLASSIFICATION_NONE,
                toolType = PointerInputPolicy.TOOL_TYPE_PALM,
            ),
        )
    }

    @Test
    fun streamTrackerIsolatesOwningDeviceAndDownTime() {
        val tracker = PointerInputPolicy.StreamTracker()
        assertFalse(tracker.isTracking)
        assertFalse(tracker.matches(deviceId = 15, downTime = 1000L))

        // Active stylus swipe starts on device 15 at downTime 1000.
        tracker.begin(deviceId = 15, downTime = 1000L)
        assertTrue(tracker.isTracking)
        assertTrue(tracker.matches(deviceId = 15, downTime = 1000L))

        // Rejected mouse right-click UP (device 8, downTime 1200) or touchpad move (device 11) must not match.
        assertFalse(tracker.matches(deviceId = 8, downTime = 1200L))
        assertFalse(tracker.matches(deviceId = 11, downTime = 1000L))
        // Different downTime on same device must not match.
        assertFalse(tracker.matches(deviceId = 15, downTime = 1001L))

        // Clearing stops matching.
        tracker.clear()
        assertFalse(tracker.isTracking)
        assertFalse(tracker.matches(deviceId = 15, downTime = 1000L))

        // Synthetic shell input (deviceId = -1, downTime = 0L) is supported cleanly.
        tracker.begin(deviceId = -1, downTime = 0L)
        assertTrue(tracker.matches(deviceId = -1, downTime = 0L))
        assertFalse(tracker.matches(deviceId = 0, downTime = 0L))
    }
}
