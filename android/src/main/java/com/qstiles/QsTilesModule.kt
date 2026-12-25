package com.qstiles

import android.app.StatusBarManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableMap

class QsTilesModule(reactContext: ReactApplicationContext) :
  NativeQsTilesSpec(reactContext) {

  private val onChange: (TileSnapshot) -> Unit = { snapshot ->
    // React Native sets this shortly after initialize(), and a tile can change in between.
    if (mEventEmitterCallback != null) {
      emitOnTileChange(snapshot.toMap())
    }
  }

  override fun initialize() {
    super.initialize()
    TileStore.addListener(onChange)
  }

  override fun invalidate() {
    TileStore.removeListener(onChange)
    super.invalidate()
  }

  override fun getTile(tileId: String, promise: Promise) {
    val tile = findTile(tileId, promise) ?: return

    promise.resolve(TileStore.read(reactApplicationContext, tile).toMap())
  }

  override fun updateTile(tileId: String, update: ReadableMap, promise: Promise) {
    val context = reactApplicationContext
    val tile = findTile(tileId, promise) ?: return

    val stateName = update.optionalString("state")
    var state = TileState.fromJsName(stateName)
    if (stateName != null && state == null) {
      promise.reject(
        "INVALID_STATE",
        "\"$stateName\" is not a tile state. Use ${TileState.entries.joinToString { it.jsName }}."
      )
      return
    }

    val activeUntil = update.optionalTime("activeUntil")
    if (activeUntil != null) {
      if (state != null && state != TileState.ACTIVE) {
        promise.reject(
          "INVALID_STATE",
          "activeUntil makes the tile active, so it cannot be combined with \"$stateName\"."
        )
        return
      }
      state = TileState.ACTIVE
    }

    val icon = update.optionalString("icon")
    if (icon != null && TileStore.findDrawable(context, icon) == null) {
      promise.reject(
        "ICON_NOT_FOUND",
        "This app has no drawable named \"$icon\". Add it to res/drawable. If this only happens " +
          "in release builds, resource shrinking removed it: list it in tools:keep."
      )
      return
    }

    TileStore.edit(context, tile) {
      if (state != null) state(state)
      if (update.hasKey("activeUntil")) activeUntil(activeUntil)
      if (update.hasKey("label")) label(update.optionalString("label"))
      if (update.hasKey("subtitle")) subtitle(update.optionalString("subtitle"))
      if (update.hasKey("icon")) icon(icon)
    }
    QsTileService.refresh(context, tile)
    promise.resolve(null)
  }

  override fun moveTaskToBack() {
    val activity = reactApplicationContext.currentActivity ?: return
    activity.runOnUiThread { activity.moveTaskToBack(true) }
  }

  override fun requestAddTile(tileId: String, promise: Promise) {
    val tile = findTile(tileId, promise) ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      showAddTilePrompt(tile, promise)
    } else {
      promise.resolve("unsupported")
    }
  }

  @RequiresApi(Build.VERSION_CODES.TIRAMISU)
  private fun showAddTilePrompt(tile: DeclaredTile, promise: Promise) {
    val context = reactApplicationContext

    context.getSystemService(StatusBarManager::class.java).requestAddTileService(
      tile.component,
      tile.label,
      Icon.createWithResource(context, tile.iconResource),
      context.mainExecutor
    ) { result ->
      when (result) {
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> promise.resolve("added")
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
          promise.resolve("already-added")
        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> promise.resolve("dismissed")
        StatusBarManager.TILE_ADD_REQUEST_ERROR_APP_NOT_IN_FOREGROUND -> promise.reject(
          "NOT_IN_FOREGROUND",
          "The app must be in the foreground to show the add tile prompt."
        )
        StatusBarManager.TILE_ADD_REQUEST_ERROR_REQUEST_IN_PROGRESS -> promise.reject(
          "REQUEST_IN_PROGRESS",
          "The add tile prompt is already showing."
        )
        else -> promise.reject(
          "ADD_TILE_FAILED",
          "Android refused to show the add tile prompt (StatusBarManager error $result)."
        )
      }
    }
  }

  private fun findTile(tileId: String, promise: Promise): DeclaredTile? {
    val tiles = DeclaredTile.all(reactApplicationContext)
    val tile = tiles.find { it.id == tileId }

    if (tile == null) {
      val known = tiles.joinToString { "\"${it.id}\"" }.ifEmpty { "none" }
      promise.reject(
        "UNKNOWN_TILE",
        "AndroidManifest.xml has no tile with the ID \"$tileId\". Tiles found: $known."
      )
    }
    return tile
  }

  private fun ReadableMap.optionalString(key: String): String? =
    if (hasKey(key) && !isNull(key)) getString(key) else null

  private fun ReadableMap.optionalTime(key: String): Long? =
    if (hasKey(key) && !isNull(key)) getDouble(key).toLong() else null

  companion object {
    const val NAME = NativeQsTilesSpec.NAME
  }
}
