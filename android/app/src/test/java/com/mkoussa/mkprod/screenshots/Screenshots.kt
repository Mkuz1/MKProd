package com.mkoussa.mkprod.screenshots

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.ui.Dest
import com.mkoussa.mkprod.ui.MKProdApp
import com.mkoussa.mkprod.ui.MKTheme
import com.mkoussa.mkprod.ui.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Main screens rendered to PNG on the JVM. Run: gradle :app:testDebugUnitTest -Pscreenshots --tests '*Screenshots*' */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Screenshots(private val device: String) {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, cloud: com.mkoussa.mkprod.data.Cloud, tab: Tab = Tab.Home, stack: List<Dest> = emptyList()) {
        val work = Work(cloud)
        compose.setContent { MKTheme { MKProdApp(cloud, work, tab, stack) } }
        compose.waitForIdle()
        val dir = File(System.getProperty("mkprod.shots") ?: "build/screenshots").apply { mkdirs() }
        compose.onRoot().captureRoboImage(File(dir, "$device-$name.png").path)
    }

    @Test fun signIn() = shot("1-sign-in", SampleWorkspace.signedOut())
    @Test fun workspacePicker() = shot("2-workspace-picker", SampleWorkspace.cloud(open = false))
    @Test fun home() = shot("3-home", SampleWorkspace.cloud())
    @Test fun tasksList() = shot("4-tasks-list", SampleWorkspace.cloud(), Tab.Tasks, listOf(Dest.Space(SampleWorkspace.OPS), Dest.TaskList(SampleWorkspace.LAUNCH)))
    @Test fun taskDetail() = shot("5-task-detail", SampleWorkspace.cloud(), Tab.Tasks, listOf(Dest.Space(SampleWorkspace.OPS), Dest.TaskList(SampleWorkspace.LAUNCH), Dest.Task(SampleWorkspace.TASK)))
    @Test fun financeApprovals() = shot("6-finance-approvals", SampleWorkspace.cloud(), Tab.Finance)
    @Test fun more() = shot("7-more", SampleWorkspace.cloud(), Tab.More)
}

// Pixel 8: 412 × 915 dp at 420 dpi.
@Config(sdk = [35], qualifiers = "w412dp-h915dp-normal-long-notround-port-420dpi-keyshidden-nonav")
class PhoneScreenshots : Screenshots("phone")

// Pixel Tablet in landscape: 1280 × 800 dp at 320 dpi.
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-xlarge-long-notround-land-xhdpi-keyshidden-nonav")
class TabletScreenshots : Screenshots("tablet")
