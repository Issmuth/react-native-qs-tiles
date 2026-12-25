package com.qstiles

import android.content.Context
import android.content.SharedPreferences
import android.service.quicksettings.Tile
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.WritableMap
import java.util.concurrent.CopyOnWriteArraySet

internal enum class TileState(val jsName: String, val androidState: Int) {
  ACTIVE("active", Tile.STATE_ACTIVE),
  INACTIVE("inactive", Tile.STATE_INACTIVE),
  UNAVAILABLE("unavailable", Tile.STATE_UNAVAILABLE);

  companion object {
    fun fromJsName(jsName: String?): TileState? = entries.find { it.jsName == jsName }
  }
}

internal class TileSnapshot(
  val id: String,
  val state: TileState,
  val label: String,
  val subtitle: String?,
  val iconResource: Int,
  /** When the tile turns inactive by itself, in milliseconds since the epoch. */
  val activeUntil: Long?,
  val isAdded: Boolean
) {
  fun toMap(): WritableMap = Arguments.createMap().apply {
    putString("id", id)
    putString("state", state.jsName)
    putString("label", label)
    putString("subtitle", subtitle)
    if (activeUntil != null) {
      putDouble("activeUntil", activeUntil.toDouble())
    } else {
      putNull("activeUntil")
    }
    putBoolean("isAdded", isAdded)
  }
}

/**
 * Remembers what each tile looks like.
 *
 * Android asks for a tile whenever the panel opens, usually while the app is closed, so this has to
 * outlive the process.
 */
internal object TileStore {
  private const val STATE = "state"
  private const val LABEL = "label"
  private const val SUBTITLE = "subtitle"
  private const val ICON = "icon"
  private const val ACTIVE_UNTIL = "activeUntil"
  private const val IS_ADDED = "isAdded"

  private val listeners = CopyOnWriteArraySet<(TileSnapshot) -> Unit>()

  fun addListener(listener: (TileSnapshot) -> Unit) {
    listeners.add(listener)
  }

  fun removeListener(listener: (TileSnapshot) -> Unit) {
    listeners.remove(listener)
  }

  fun read(context: Context, tile: DeclaredTile): TileSnapshot {
    val preferences = preferences(context)
    val isExpired = isExpired(preferences, tile)
    val state = TileState.fromJsName(preferences.getString(tile.key(STATE), null))
      ?: TileState.INACTIVE
    // The subtitle and icon described the active state, for example "Until 14:30".
    val subtitle = if (isExpired) null else preferences.getString(tile.key(SUBTITLE), null)
    val icon = if (isExpired) null else preferences.getString(tile.key(ICON), null)

    return TileSnapshot(
      id = tile.id,
      state = if (isExpired) TileState.INACTIVE else state,
      label = preferences.getString(tile.key(LABEL), null) ?: tile.label,
      subtitle = subtitle,
      // An app update can remove the drawable, so this may no longer resolve.
      iconResource = icon?.let { findDrawable(context, it) } ?: tile.iconResource,
      activeUntil = if (isExpired) null else activeUntil(preferences, tile),
      isAdded = preferences.getBoolean(tile.key(IS_ADDED), false)
    )
  }

  fun edit(context: Context, tile: DeclaredTile, block: Editor.() -> Unit) {
    val preferences = preferences(context)
    val editor = preferences.edit()
    // Otherwise the old subtitle and icon would come back once the tile is active again.
    if (isExpired(preferences, tile)) {
      Editor(tile, editor).apply {
        state(TileState.INACTIVE)
        subtitle(null)
        icon(null)
      }
    }
    Editor(tile, editor).block()
    editor.apply()

    val snapshot = read(context, tile)
    listeners.forEach { it(snapshot) }
  }

  /** Returns null when the app has no drawable with this name. */
  fun findDrawable(context: Context, name: String): Int? =
    context.resources
      .getIdentifier(name, "drawable", context.packageName)
      .takeIf { it != 0 }

  class Editor(private val tile: DeclaredTile, private val editor: SharedPreferences.Editor) {
    /** A new state lasts until it is changed, unless [activeUntil] is set after it. */
    fun state(state: TileState) {
      editor.putString(tile.key(STATE), state.jsName)
      editor.remove(tile.key(ACTIVE_UNTIL))
    }

    fun activeUntil(time: Long?) {
      if (time != null) {
        editor.putLong(tile.key(ACTIVE_UNTIL), time)
      } else {
        editor.remove(tile.key(ACTIVE_UNTIL))
      }
    }

    fun label(label: String?) {
      editor.putString(tile.key(LABEL), label)
    }

    fun subtitle(subtitle: String?) {
      editor.putString(tile.key(SUBTITLE), subtitle)
    }

    fun icon(name: String?) {
      editor.putString(tile.key(ICON), name)
    }

    fun isAdded(isAdded: Boolean) {
      editor.putBoolean(tile.key(IS_ADDED), isAdded)
    }
  }

  private fun activeUntil(preferences: SharedPreferences, tile: DeclaredTile): Long? =
    if (preferences.contains(tile.key(ACTIVE_UNTIL))) {
      preferences.getLong(tile.key(ACTIVE_UNTIL), 0)
    } else {
      null
    }

  private fun isExpired(preferences: SharedPreferences, tile: DeclaredTile): Boolean {
    val activeUntil = activeUntil(preferences, tile) ?: return false
    return System.currentTimeMillis() >= activeUntil
  }

  private fun DeclaredTile.key(field: String) = "$id/$field"

  private fun preferences(context: Context) =
    context.getSharedPreferences("com.qstiles", Context.MODE_PRIVATE)
}
