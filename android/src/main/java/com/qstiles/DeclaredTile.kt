package com.qstiles

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.service.quicksettings.TileService

/** A tile the way the app declared it in its `AndroidManifest.xml`. */
internal class DeclaredTile(
  val id: String,
  val component: ComponentName,
  val label: String,
  val iconResource: Int,
  val isToggleable: Boolean,
  val isAllowedWhenLocked: Boolean,
  val opensApp: Boolean,
  val openUrl: String?,
  val appendsTimestamp: Boolean
) {
  companion object {
    const val META_ID = "com.qstiles.ID"
    const val META_ALLOW_WHEN_LOCKED = "com.qstiles.ALLOW_WHEN_LOCKED"
    const val META_OPEN_APP = "com.qstiles.OPEN_APP"
    const val META_OPEN_URL = "com.qstiles.OPEN_URL"
    const val META_APPEND_TIMESTAMP = "com.qstiles.APPEND_TIMESTAMP"

    /** Every tile in this app, except those that do not use this library. */
    fun all(context: Context): List<DeclaredTile> {
      val tileServices = Intent(TileService.ACTION_QS_TILE).setPackage(context.packageName)

      return context.packageManager
        .queryIntentServices(tileServices, PackageManager.GET_META_DATA)
        .mapNotNull { fromService(context, it.serviceInfo) }
    }

    private fun fromService(context: Context, service: ServiceInfo): DeclaredTile? {
      val metaData = service.metaData ?: return null
      val id = metaData.text(META_ID) ?: return null
      val openUrl = metaData.text(META_OPEN_URL)

      return DeclaredTile(
        id = id,
        component = ComponentName(service.packageName, service.name),
        label = service.loadLabel(context.packageManager).toString(),
        iconResource = service.iconResource,
        isToggleable = metaData.getBoolean(TileService.META_DATA_TOGGLEABLE_TILE),
        isAllowedWhenLocked = metaData.getBoolean(META_ALLOW_WHEN_LOCKED),
        opensApp = openUrl != null || metaData.getBoolean(META_OPEN_APP),
        openUrl = openUrl,
        appendsTimestamp = metaData.getBoolean(META_APPEND_TIMESTAMP)
      )
    }

    // Not getString(), because Android parses a value such as "1" as an integer.
    @Suppress("DEPRECATION")
    private fun Bundle.text(key: String): String? = get(key)?.toString()
  }
}
