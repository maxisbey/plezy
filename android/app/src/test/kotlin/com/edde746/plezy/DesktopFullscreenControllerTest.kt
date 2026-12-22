package com.edde746.plezy

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.OutcomeReceiver
import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DesktopFullscreenControllerTest {
  class FakeActivity : Activity() {
    var windowed = true
    var pip = false
    var onDisplay: Display? = null
    val requests = mutableListOf<Int>()
    private var callback: OutcomeReceiver<Void, Throwable>? = null

    override fun isInMultiWindowMode() = windowed
    override fun isInPictureInPictureMode() = pip
    override fun getDisplay(): Display? = onDisplay
    override fun requestFullscreenMode(request: Int, approvalCallback: OutcomeReceiver<Void, Throwable>?) {
      requests += request
      callback = approvalCallback
    }

    fun approve() = callback!!.onResult(null)
    fun reject() = callback!!.onError(IllegalStateException("not focused"))
  }

  private val activity = Robolectric.buildActivity(FakeActivity::class.java).get()
  private val displays = activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
  private val controller = DesktopFullscreenController(activity)

  init {
    activity.onDisplay = displays.getDisplay(ShadowDisplayManager.addDisplay("w1920dp-h1080dp"))
  }

  private fun changeMode(windowed: Boolean) {
    activity.windowed = windowed
    controller.onMultiWindowModeChanged(windowed)
  }

  private fun enterFullscreen() {
    controller.setWanted(true)
    activity.approve()
    changeMode(windowed = false)
  }

  @Test
  fun playerEntersFullscreenAndRestoresTheWindow() {
    enterFullscreen()
    controller.setWanted(false)
    assertEquals(listOf(ENTER, EXIT), activity.requests)
  }

  @Test
  fun phoneScreenIsLeftAlone() {
    activity.onDisplay = displays.getDisplay(Display.DEFAULT_DISPLAY)
    controller.setWanted(true)
    assertEquals(emptyList<Int>(), activity.requests)
  }

  @Test
  fun rejectedRequestIsRetriedOnceTopResumed() {
    controller.setWanted(true)
    activity.reject()
    controller.onTopResumed()
    assertEquals(listOf(ENTER, ENTER), activity.requests)
  }

  @Test
  fun exitWaitsUntilTheWindowIsFullscreen() {
    controller.setWanted(true)
    activity.approve()
    controller.setWanted(false)
    assertEquals(listOf(ENTER), activity.requests)
    changeMode(windowed = false)
    assertEquals(listOf(ENTER, EXIT), activity.requests)
  }

  @Test
  fun windowRestoredByHandStaysAWindowUntilTheNextPlayback() {
    enterFullscreen()
    changeMode(windowed = true)
    controller.onTopResumed()
    controller.setWanted(false)
    assertEquals(listOf(ENTER), activity.requests)
    controller.setWanted(true)
    assertEquals(listOf(ENTER, ENTER), activity.requests)
  }

  @Test
  fun videoStartedDuringExitEntersAgain() {
    enterFullscreen()
    controller.setWanted(false)
    activity.approve()
    controller.setWanted(true)
    changeMode(windowed = true)
    assertEquals(listOf(ENTER, EXIT, ENTER), activity.requests)
  }

  @Test
  fun pictureInPictureKeepsTheWindowRestorable() {
    enterFullscreen()
    activity.pip = true
    changeMode(windowed = true)
    activity.pip = false
    changeMode(windowed = false)
    controller.setWanted(false)
    assertEquals(listOf(ENTER, EXIT), activity.requests)
  }

  @Test
  fun unpluggedDisplayDoesNotRequestAWindowOnThePhone() {
    enterFullscreen()
    activity.onDisplay = displays.getDisplay(Display.DEFAULT_DISPLAY)
    controller.setWanted(false)
    assertEquals(listOf(ENTER), activity.requests)
  }

  private companion object {
    const val ENTER = Activity.FULLSCREEN_MODE_REQUEST_ENTER
    const val EXIT = Activity.FULLSCREEN_MODE_REQUEST_EXIT
  }
}
