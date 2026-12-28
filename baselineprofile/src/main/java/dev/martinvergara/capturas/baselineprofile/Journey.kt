package dev.martinvergara.capturas.baselineprofile

import android.graphics.Point
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

const val APP = "dev.martinvergara.capturas"

/** Media access without the dialog: with it, the app skips the welcome screen. */
fun MacrobenchmarkScope.allowPhotos() {
    listOf("READ_MEDIA_IMAGES", "POST_NOTIFICATIONS").forEach { device.executeShellCommand("pm grant $APP android.permission.$it") }
}

fun MacrobenchmarkScope.openGrid() {
    startActivityAndWait()
    check(device.wait(Until.hasObject(By.scrollable(true)), 10_000)) { "No grid on screen: are there screenshots on this device?" }
}

fun MacrobenchmarkScope.scrollGrid(times: Int = 3) {
    val x = device.displayWidth / 2
    val top = Point(x, device.displayHeight / 4)
    val bottom = Point(x, device.displayHeight * 2 / 3)
    repeat(times) {
        device.swipe(bottom.x, bottom.y, top.x, top.y, 12)
        device.waitForIdle()
    }
    device.swipe(top.x, top.y, bottom.x, bottom.y, 12)
    device.waitForIdle()
}
