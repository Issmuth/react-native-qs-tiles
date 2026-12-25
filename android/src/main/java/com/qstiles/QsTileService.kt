package com.qstiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.util.Log
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.UiThreadUtil

/**
 * A Quick Settings tile controlled from JavaScript.
 *
 * Android identifies tiles by their service class, so every tile needs its own. An app with one tile
 * can declare this class directly. For more tiles, add an empty subclass for each:
 *
 * ```
 * class ScanTileService : QsTileService()
 * ```
 */
open class QsTileService : TileService() {
  private val tile: DeclaredTile by lazy {
    val component = ComponentName(this, javaClass)

    checkNotNull(DeclaredTile.all(this).find { it.component == component }) {
      "${javaClass.name} needs <meta-data android:name=\"${DeclaredTile.META_ID}\" " +
        "android:value=\"...\" /> and an intent filter for $ACTION_QS_TILE in AndroidManifest.xml."
    }
  }

  private val handler = Handler(Looper.getMainLooper())
  private val renderExpired = Runnable { render() }

  override fun onTileAdded() {
    super.onTileAdded()
    setAdded(true)
  }

  override fun onTileRemoved() {
    super.onTileRemoved()
    setAdded(false)
  }

  override fun onStartListening() {
    super.onStartListening()
    listening[tile.id] = this
    // Covers tiles that were added before the user cleared the app's data.
    setAdded(true)
    render()
  }

  override fun onStopListening() {
    stopRendering()
    super.onStopListening()
  }

  override fun onDestroy() {
    stopRendering()
    super.onDestroy()
  }

  override fun onClick() {
    super.onClick()

    if (isLocked && !tile.isAllowedWhenLocked) {
      unlockAndRun { onTap(isLocked = false) }
    } else {
      onTap(isLocked)
    }
  }

  private fun onTap(isLocked: Boolean) {
    if (tile.opensApp) {
      openApp()
      return
    }

    // One tap at a time. Otherwise turning something on and off again quickly would run both
    // handlers at once, and they could finish in either order.
    if (TapTask.isRunning(tile.id)) {
      return
    }

    val previousState = TileStore.read(this, tile).state
    val state = when {
      !tile.isToggleable -> previousState
      previousState == TileState.ACTIVE -> TileState.INACTIVE
      else -> TileState.ACTIVE
    }

    if (state != previousState) {
      TileStore.edit(this, tile) { state(state) }
      render()
    }

    val event = Arguments.createMap().apply {
      putString("tileId", tile.id)
      putString("state", state.jsName)
      putString("previousState", previousState.jsName)
      putBoolean("isLocked", isLocked)
    }
    TapTask.start(application, tile.id, event)
  }

  @SuppressLint("StartActivityAndCollapseDeprecated")
  private fun openApp() {
    val intent = findActivity() ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startActivityAndCollapse(
        PendingIntent.getActivity(
          this,
          0,
          intent,
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
      )
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }

  private fun findActivity(): Intent? {
    val deepLink = tile.openUrl?.let {
      Intent(Intent.ACTION_VIEW, if (tile.appendsTimestamp) withTimestamp(it) else Uri.parse(it))
        .setPackage(packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    if (deepLink != null && deepLink.resolveActivity(packageManager) == null) {
      Log.e(TAG, "No activity in this app handles ${tile.openUrl}. Opening the app without it.")
    } else if (deepLink != null) {
      return deepLink
    }

    return packageManager.getLaunchIntentForPackage(packageName)
  }

  private fun withTimestamp(url: String): Uri =
    Uri.parse(url)
      .buildUpon()
      .appendQueryParameter("ts", System.currentTimeMillis().toString())
      .build()

  private fun setAdded(isAdded: Boolean) {
    if (TileStore.read(this, tile).isAdded != isAdded) {
      TileStore.edit(this, tile) { isAdded(isAdded) }
    }
  }

  private fun render() {
    val qsTile = qsTile ?: return
    val snapshot = TileStore.read(this, tile)

    qsTile.state = snapshot.state.androidState
    qsTile.label = snapshot.label
    qsTile.icon = Icon.createWithResource(this, snapshot.iconResource)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      qsTile.subtitle = snapshot.subtitle
    }
    qsTile.updateTile()

    // Turns the tile off on time if the user is looking at it. If not, it is redrawn anyway the
    // next time the panel opens.
    handler.removeCallbacks(renderExpired)
    if (snapshot.activeUntil != null) {
      handler.postDelayed(renderExpired, snapshot.activeUntil - System.currentTimeMillis())
    }
  }

  private fun stopRendering() {
    handler.removeCallbacks(renderExpired)
    if (listening[tile.id] === this) {
      listening.remove(tile.id)
    }
  }

  companion object {
    private const val TAG = "QsTiles"

    // The services that may update their tile right now, by tile ID. Main thread only.
    private val listening = mutableMapOf<String, QsTileService>()

    /** Redraws a tile after its stored look changed. */
    internal fun refresh(context: Context, tile: DeclaredTile) {
      UiThreadUtil.runOnUiThread {
        val service = listening[tile.id]

        if (service != null) {
          service.render()
        } else {
          // Needed for tiles with ACTIVE_TILE metadata, and ignored for others: Android asks those
          // for their look every time the panel opens.
          requestListeningState(context, tile.component)
        }
      }
    }
  }
}
