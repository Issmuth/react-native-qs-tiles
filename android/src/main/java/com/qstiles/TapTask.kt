package com.qstiles

import android.app.Application
import android.os.SystemClock
import com.facebook.react.ReactApplication
import com.facebook.react.ReactInstanceEventListener
import com.facebook.react.bridge.ReactContext
import com.facebook.react.bridge.UiThreadUtil
import com.facebook.react.bridge.WritableMap
import com.facebook.react.jstasks.HeadlessJsTaskConfig
import com.facebook.react.jstasks.HeadlessJsTaskContext
import com.facebook.react.jstasks.HeadlessJsTaskEventListener

/**
 * Runs the JavaScript tap handler of a tile, starting React Native first if the app is closed.
 *
 * This runs inside the tile service instead of a separate `HeadlessJsTaskService`, because Android
 * does not let apps start services from the background. It does keep the process running for as long
 * as the panel is open, and for 30 seconds after.
 *
 * Only use this from the main thread.
 */
internal object TapTask {
  // Keep in sync with index.ts
  private const val TASK_KEY = "QsTilesTap"
  const val TIMEOUT_MS = 30_000L

  private val startTimes = mutableMapOf<String, Long>()

  /** A task that never ends, for example because the bundle failed to load, stops counting. */
  fun isRunning(tileId: String): Boolean {
    val startTime = startTimes[tileId] ?: return false
    return SystemClock.elapsedRealtime() - startTime < TIMEOUT_MS
  }

  fun start(application: Application, tileId: String, event: WritableMap) {
    val reactHost = checkNotNull((application as? ReactApplication)?.reactHost) {
      "react-native-qs-tiles needs the New Architecture, and an Application class that " +
        "implements ReactApplication."
    }
    val startTime = SystemClock.elapsedRealtime()
    startTimes[tileId] = startTime

    val reactContext = reactHost.currentReactContext
    if (reactContext != null) {
      run(reactContext, tileId, startTime, event)
      return
    }

    reactHost.addReactInstanceEventListener(
      object : ReactInstanceEventListener {
        override fun onReactContextInitialized(context: ReactContext) {
          reactHost.removeReactInstanceEventListener(this)
          UiThreadUtil.runOnUiThread { run(context, tileId, startTime, event) }
        }
      }
    )
    reactHost.start()
  }

  private fun run(context: ReactContext, tileId: String, startTime: Long, event: WritableMap) {
    val tasks = HeadlessJsTaskContext.getInstance(context)

    val listener = object : HeadlessJsTaskEventListener {
      var ownTaskId: Int? = null

      override fun onHeadlessJsTaskStart(taskId: Int) = Unit

      override fun onHeadlessJsTaskFinish(taskId: Int) {
        if (taskId == ownTaskId) {
          tasks.removeTaskEventListener(this)
          startTimes.remove(tileId, startTime)
        }
      }
    }

    tasks.addTaskEventListener(listener)
    listener.ownTaskId = tasks.startTask(
      HeadlessJsTaskConfig(TASK_KEY, event, TIMEOUT_MS, /* isAllowedInForeground = */ true)
    )
  }
}
