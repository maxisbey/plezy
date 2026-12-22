package com.edde746.plezy

import android.app.Activity
import android.os.Build
import android.os.OutcomeReceiver
import android.util.Log
import android.view.Display
import androidx.annotation.RequiresApi

/**
 * Takes the player's window out of desktop windowing on an external display.
 *
 * A window in desktop mode, even a maximized one, keeps its header bar and the taskbar while the
 * app is immersive, so the task itself has to become fullscreen. [Activity.requestFullscreenMode]
 * (API 34) does that, and restores the window afterwards.
 *
 * Android rejects the request unless this activity is the top one on the focused display, which may
 * be the phone while its screen is a touchpad. A rejected request is retried the next time the
 * activity becomes top-resumed. An approved one is not repeated during the same playback, so a user
 * who restores the window by hand keeps it that way.
 *
 * Approval arrives before the window changes mode, and Android rejects an exit until it has, so an
 * exit asked for in between waits for [onMultiWindowModeChanged].
 */
class DesktopFullscreenController(private val activity: Activity) {
  private enum class State { WINDOWED, ENTER_REQUESTED, ENTER_APPROVED, FULLSCREEN, EXIT_REQUESTED }

  private var state = State.WINDOWED
  private var wanted = false

  /** Fullscreen was granted during this playback. */
  private var granted = false

  fun setWanted(value: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    wanted = value
    if (!value) granted = false
    update()
  }

  fun onTopResumed() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    update()
  }

  fun onMultiWindowModeChanged(inMultiWindowMode: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    // Picture-in-picture counts as multi-window, but returns to fullscreen.
    if (activity.isInPictureInPictureMode) return
    if (!inMultiWindowMode && state == State.ENTER_APPROVED) {
      state = State.FULLSCREEN
      update()
    } else if (inMultiWindowMode && state == State.FULLSCREEN) {
      // Restored by the user.
      state = State.WINDOWED
    } else if (inMultiWindowMode && state == State.EXIT_REQUESTED) {
      state = State.WINDOWED
      // The next video may have started meanwhile.
      update()
    }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun update() {
    if (wanted && !granted && state == State.WINDOWED) {
      enter()
    } else if (!wanted && state == State.FULLSCREEN) {
      exit()
    }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun enter() {
    // Split screen on the phone itself is left alone.
    if (!isOnExternalDisplay() || !activity.isInMultiWindowMode || activity.isInPictureInPictureMode) return
    state = State.ENTER_REQUESTED
    request(Activity.FULLSCREEN_MODE_REQUEST_ENTER) { approved ->
      state = when {
        !approved -> State.WINDOWED
        activity.isInMultiWindowMode -> State.ENTER_APPROVED
        else -> State.FULLSCREEN
      }
      if (approved) {
        granted = wanted
        update()
      }
    }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun exit() {
    // After the display is unplugged the task lives on the phone, where it belongs fullscreen.
    if (!isOnExternalDisplay()) {
      state = State.WINDOWED
      return
    }
    state = State.EXIT_REQUESTED
    request(Activity.FULLSCREEN_MODE_REQUEST_EXIT) { approved ->
      if (!approved && state == State.EXIT_REQUESTED) state = State.WINDOWED
    }
  }

  @RequiresApi(Build.VERSION_CODES.R)
  private fun isOnExternalDisplay(): Boolean {
    val displayId = activity.display?.displayId ?: return false
    return displayId != Display.DEFAULT_DISPLAY
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun request(mode: Int, onDone: (Boolean) -> Unit) {
    activity.requestFullscreenMode(
      mode,
      // The callback may arrive on a binder thread.
      object : OutcomeReceiver<Void, Throwable> {
        override fun onResult(result: Void?) = activity.runOnUiThread { onDone(true) }

        override fun onError(error: Throwable) {
          Log.w("DesktopFullscreen", "Fullscreen request $mode rejected: ${error.message}")
          activity.runOnUiThread { onDone(false) }
        }
      }
    )
  }
}
