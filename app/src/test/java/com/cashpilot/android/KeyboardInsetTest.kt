package com.cashpilot.android

import android.content.ComponentName
import android.content.pm.PackageManager
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
import com.cashpilot.android.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * BoardApp pads every screen by the keyboard's inset. On Android 8 to 10 the
 * system sends that inset, and its removal, only to a window in adjustResize.
 * In any other mode a closed keyboard can leave its space empty on the next
 * screen. Robolectric has no keyboard, so this checks the mode itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class KeyboardInsetTest {

    @Suppress("DEPRECATION") // The replacement is for code that handles insets; the mode still decides on Android 10.
    @Test
    fun theWindowIsToldWhenTheKeyboardCloses() {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), PackageManager.GET_META_DATA)
        assertEquals(SOFT_INPUT_ADJUST_RESIZE, info.softInputMode and SOFT_INPUT_MASK_ADJUST)
    }
}
