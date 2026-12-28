package dev.martinvergara.capturas.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun startAndScroll() = rule.collect(packageName = APP, includeInStartupProfile = true) {
        allowPhotos()
        openGrid()
        scrollGrid()
    }
}
