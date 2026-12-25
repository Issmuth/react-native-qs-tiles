package com.qstiles

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.service.quicksettings.TileService
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import org.robolectric.Shadows.shadowOf

/** An app with a React Native host that tests can control. */
class TestApp : Application(), ReactApplication {
  override var reactHost: ReactHost? = null
}

class FirstTile : QsTileService()

class SecondTile : QsTileService()

/** Stands in for a `<service>` in `AndroidManifest.xml`. */
internal fun Application.declareTile(service: Class<*>, metaData: Bundle.() -> Unit) {
  val component = ComponentName(this, service)
  val packageManager = shadowOf(packageManager)

  packageManager.addOrUpdateService(
    ServiceInfo().apply {
      packageName = component.packageName
      name = component.className
      nonLocalizedLabel = service.simpleName
      icon = android.R.drawable.ic_menu_add
      exported = true
      applicationInfo = this@declareTile.applicationInfo
      this.metaData = Bundle().apply(metaData)
    }
  )
  packageManager.addIntentFilterForService(component, IntentFilter(TileService.ACTION_QS_TILE))
}
