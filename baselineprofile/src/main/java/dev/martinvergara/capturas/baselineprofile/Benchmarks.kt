package dev.martinvergara.capturas.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Start and scroll, without and with the profile. */
@RunWith(AndroidJUnit4::class)
class Benchmarks {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun startWithoutProfile() = start(CompilationMode.None())
    @Test fun startWithProfile() = start(CompilationMode.Partial(BaselineProfileMode.Require))
    @Test fun scrollWithoutProfile() = scroll(CompilationMode.None())
    @Test fun scrollWithProfile() = scroll(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun start(mode: CompilationMode) = rule.measureRepeated(
        packageName = APP, metrics = listOf(StartupTimingMetric()), compilationMode = mode,
        startupMode = StartupMode.COLD, iterations = 8, setupBlock = { allowPhotos(); pressHome() },
    ) { openGrid() }

    private fun scroll(mode: CompilationMode) = rule.measureRepeated(
        packageName = APP, metrics = listOf(FrameTimingMetric()), compilationMode = mode,
        startupMode = StartupMode.WARM, iterations = 5, setupBlock = { allowPhotos(); pressHome(); openGrid() },
    ) { scrollGrid() }
}
