package io.github.df_ra.solalira.playback

import android.app.PendingIntent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.df_ra.solalira.ui.main.AppTest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the notification of the player does when it is tapped, whichever way the app was opened. */
class OpenAppIntentTest : AppTest() {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext

  /** The copies of the app's activity that exist, in any task. */
  private fun copies(): Int =
    shell("dumpsys activity activities").lines().count { it.contains("Hist") && it.contains(ACTIVITY) }

  /** True if the app's activity is the one the user is looking at. */
  private fun isInFront(): Boolean =
    shell("dumpsys activity activities").lines().any { it.contains("ResumedActivity") && it.contains(ACTIVITY) }

  @Test
  fun tappingTheNotification_afterOpeningFromTheLauncher_bringsTheAppBack_withoutASecondCopy() {
    closeTheAppOfTheTest()
    shell("monkey -p ${context.packageName} -c android.intent.category.LAUNCHER 1")

    assertTappingTheNotificationBringsTheAppBack()
  }

  @Test
  fun tappingTheNotification_afterOpeningWithThePackageInTheIntent_bringsTheAppBack_withoutASecondCopy() {
    closeTheAppOfTheTest()
    // As the installer's "Open" button does.
    context.startActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)))

    assertTappingTheNotificationBringsTheAppBack()
  }

  @Test
  fun tappingTheNotification_withTheAppClosed_opensIt() {
    closeTheAppOfTheTest()

    sendAndWait(openAppIntent(context))

    awaitCondition { copies() == 1 && isInFront() }
  }

  /** The app is open; the user goes home, taps the notification, and finds the app again as it was. */
  private fun assertTappingTheNotificationBringsTheAppBack() {
    awaitCondition { copies() == 1 && isInFront() }
    shell("input keyevent KEYCODE_HOME")
    awaitCondition { !isInFront() }

    sendAndWait(openAppIntent(context))

    awaitCondition { isInFront() }
    assertEquals(1, copies())
  }

  /** The test starts with the app open in the task of the test: it closes, so only the copies the test starts exist. */
  private fun closeTheAppOfTheTest() {
    waitForLibrary()
    val activity = rule.activity
    rule.runOnUiThread { activity.finish() }
    awaitCondition { activity.isDestroyed && copies() == 0 }
  }

  /** Sends it like the system does when the notification is tapped, and returns when the system is done with it. */
  private fun sendAndWait(intent: PendingIntent) {
    val sent = CountDownLatch(1)
    intent.send(context, 0, null, { _, _, _, _, _ -> sent.countDown() }, null)
    assertTrue("The system did not answer", sent.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))
  }

  /** The copy the test started must not stay open for the next test. */
  @After
  fun closeEveryCopy() {
    instrumentation.runOnMainSync {
      Stage.entries
        .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
        .forEach { it.finish() }
    }
  }

  private companion object {
    const val ACTIVITY = "io.github.df_ra.solalira/.MainActivity"
  }
}
