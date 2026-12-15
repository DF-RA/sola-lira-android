package io.github.df_ra.solalira.ui.main

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import io.github.df_ra.solalira.MainActivity
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.playback.PlaybackService
import java.io.File
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Base of the tests that drive the real app with the music of the device. Each test starts with
 * the app as if freshly installed, so they do not depend on the order they run in.
 *
 * Nothing here sleeps for a fixed time: every step waits for what it expects to see. The device
 * needs the test music; `tools/ui-tests.sh` prepares it.
 */
@OptIn(ExperimentalTestApi::class)
abstract class AppTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val arguments = InstrumentationRegistry.getArguments()

  /** Before the activity starts: permission granted and no data left by another test. */
  @get:Rule(order = 0)
  val cleanStart =
    object : ExternalResource() {
      override fun before() {
        val context = instrumentation.targetContext
        val permission =
          if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
          else Manifest.permission.READ_EXTERNAL_STORAGE
        // A shell command: UiAutomation.grantRuntimePermission does not exist on Android 8. Reading
        // the output to the end waits for the command to finish.
        val output = instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} $permission")
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        // The service saves the queue and the speed, so it goes before the files it writes.
        context.stopService(Intent(context, PlaybackService::class.java))
        instrumentation.waitForIdleSync()
        context.deleteDatabase("playlists.db")
        listOf("queue", "equalizer", "settings", "playback").forEach {
          context.getSharedPreferences(it, 0).edit().clear().commit()
        }
      }
    }

  @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

  /** The screen at the moment a test fails, before the activity closes. */
  @get:Rule(order = 2)
  val failurePicture =
    object : TestWatcher() {
      override fun failed(e: Throwable, description: Description) {
        // Best effort: a failure here must not hide the one being reported.
        runCatching { save(picture(), "failed_${description.methodName}") }
      }
    }

  protected fun text(id: Int, vararg args: Any): String = rule.activity.getString(id, *args)

  protected fun waitFor(matcher: SemanticsMatcher) = rule.waitUntilAtLeastOneExists(matcher, TIMEOUT_MS)

  protected fun waitGone(matcher: SemanticsMatcher) = rule.waitUntilDoesNotExist(matcher, TIMEOUT_MS)

  protected fun tap(matcher: SemanticsMatcher) {
    waitFor(matcher)
    rule.onNode(matcher).performClick()
  }

  /** A section of the bottom bar. */
  protected fun section(label: Int) = hasText(text(label)) and isSelectable()

  protected fun inMenu(label: String) = hasText(label) and hasAnyAncestor(isPopup())

  protected fun inDialog(label: String) = hasText(label) and hasAnyAncestor(isDialog())

  protected fun dialogField() = hasSetTextAction() and hasAnyAncestor(isDialog())

  protected val list = hasScrollToNodeAction()

  /** A row of the list on screen, not the same title in the player at the bottom. */
  protected fun row(title: String) = hasText(title) and hasAnyAncestor(list)

  protected fun waitForLibrary() = waitFor(row(SONG))

  /** From another section: by default the tap that enters the music also opens its views menu. */
  protected fun returnToSongs() {
    tap(section(R.string.tab_songs))
    tapMenu(text(R.string.tab_songs))
    waitForLibrary()
  }

  protected fun scrollToRow(title: String) {
    waitFor(list)
    rule.onNode(list).performScrollToNode(hasText(title))
  }

  /** Opens the three-dot menu of a row and taps one of its options. */
  protected fun rowMenu(title: String, option: Int) {
    openRowMenu(title)
    tapMenu(text(option))
  }

  protected fun openRowMenu(title: String) {
    scrollToRow(title)
    tap(hasContentDescription(text(R.string.more_options)) and hasAnyAncestor(row(title)))
    waitFor(hasAnyAncestor(isPopup()))
  }

  protected fun openAppMenu() {
    tap(hasContentDescription(text(R.string.more_options)) and !hasAnyAncestor(list))
    waitFor(hasAnyAncestor(isPopup()))
  }

  protected fun appMenu(option: String) {
    openAppMenu()
    tapMenu(option)
  }

  /** On short screens the menu scrolls: the option is brought into view first. */
  protected fun tapMenu(option: String) {
    waitFor(inMenu(option))
    rule.onNode(inMenu(option)).performScrollTo().performClick()
    waitGone(hasAnyAncestor(isPopup()))
  }

  protected fun play(title: String) {
    scrollToRow(title)
    tap(row(title))
    waitFor(hasContentDescription(text(R.string.pause)))
  }

  /** Opens the full screen of the current song from the player at the bottom. */
  protected fun openNowPlaying(title: String) {
    tap(hasText(title) and !hasAnyAncestor(list))
    waitFor(hasText(text(R.string.now_playing)))
  }

  protected val takesScreenshots = arguments.getString("screenshots") == "true"

  /** Language the run expects ("en", "es"); null when it was not asked for one. */
  protected val expectedLanguage: String? = arguments.getString("language")

  /**
   * Saves what the screen shows, once two pictures in a row are the same: the wait depends on the
   * screen, not on a time chosen beforehand. `tools/ui-tests.sh` collects the files.
   */
  protected fun screenshot(name: String) {
    if (!takesScreenshots) return
    rule.waitForIdle()
    val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
    var last = picture()
    while (true) {
      SystemClock.sleep(FRAME_MS)
      val next = picture()
      if (next.sameAs(last)) break
      check(SystemClock.uptimeMillis() < deadline) { "The screen never settled: $name" }
      last = next
    }
    save(last, name)
  }

  private fun save(picture: Bitmap, name: String) {
    val folder = File(instrumentation.targetContext.filesDir, "screenshots").apply { mkdirs() }
    File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  /** On Android 8 takeScreenshot sometimes answers null; the system's own command still works then. */
  private fun picture(): Bitmap =
    instrumentation.uiAutomation.takeScreenshot()
      ?: ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("screencap -p"))
        .use { checkNotNull(BitmapFactory.decodeStream(it)) { "No screenshot" } }

  protected companion object {
    /** From the test music: the folder "Lethargie.LP" and one of its songs, first in the list. */
    const val FOLDER = "Lethargie.LP"
    const val SONG = "Abendgebet"
    const val TIMEOUT_MS = 10_000L
    /** Time between the two pictures that are compared: enough for a few frames. */
    private const val FRAME_MS = 60L
  }
}
