package com.qstiles

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.facebook.react.ReactHost
import com.facebook.react.ReactInstanceEventListener
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.JavaOnlyMap
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContext
import com.facebook.react.bridge.WritableMap
import com.facebook.react.common.LifecycleState
import com.facebook.react.jstasks.HeadlessJsTaskContext
import com.facebook.react.modules.appregistry.AppRegistry
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, sdk = [35])
class QsTileServiceTest {
  private val app get() = RuntimeEnvironment.getApplication() as TestApp
  private val reactHost = mock(ReactHost::class.java)
  private val reactContext = mock(ReactApplicationContext::class.java)
  private val startedTasks = mutableListOf<StartedTask>()
  private lateinit var arguments: MockedStatic<Arguments>

  private class StartedTask(val id: Int, val key: String, val event: Map<String, Any?>)

  @Before
  fun setUp() {
    // The real implementation needs native libraries.
    arguments = mockStatic(Arguments::class.java)
    arguments.`when`<WritableMap> { Arguments.createMap() }.thenAnswer { JavaOnlyMap() }

    // Static, so a failing test would otherwise leak busy tiles into the next one.
    ReflectionHelpers.getField<MutableMap<*, *>>(TapTask, "startTimes").clear()

    app.reactHost = reactHost
    `when`(reactContext.lifecycleState).thenReturn(LifecycleState.BEFORE_CREATE)
    `when`(reactContext.hasActiveReactInstance()).thenReturn(true)
    `when`(reactContext.getJSModule(AppRegistry::class.java)).thenReturn(
      mock(AppRegistry::class.java) { call ->
        if (call.method.name == "startHeadlessTask") {
          val event = (call.arguments[2] as JavaOnlyMap).toHashMap()
          startedTasks += StartedTask(call.getArgument(0), call.getArgument(1), event)
        }
        null
      }
    )
    `when`(reactHost.currentReactContext).thenReturn(reactContext)
  }

  @After
  fun tearDown() = arguments.close()

  @Test
  fun `tap on a toggleable tile flips it and runs the handler`() {
    declareToggle()
    val service = open(FirstTile::class.java)
    assertEquals(Tile.STATE_INACTIVE, service.qsTile.state)

    service.onClick()

    assertEquals(Tile.STATE_ACTIVE, service.qsTile.state)
    assertEquals("QsTilesTap", startedTasks.single().key)
    assertEquals(
      mapOf(
        "tileId" to "first",
        "state" to "active",
        "previousState" to "inactive",
        "isLocked" to false
      ),
      startedTasks.single().event
    )
  }

  @Test
  fun `tap on other tiles keeps the state`() {
    app.declareTile(FirstTile::class.java) { putString(DeclaredTile.META_ID, "first") }
    val service = open(FirstTile::class.java)

    service.onClick()

    assertEquals(Tile.STATE_INACTIVE, service.qsTile.state)
    assertEquals("inactive", startedTasks.single().event["state"])
  }

  @Test
  fun `ignores taps until the handler is done`() {
    declareToggle()
    val service = open(FirstTile::class.java)

    service.onClick()
    service.onClick()
    assertEquals(1, startedTasks.size)
    assertEquals(Tile.STATE_ACTIVE, service.qsTile.state)

    finish(startedTasks.single())
    service.onClick()
    assertEquals(2, startedTasks.size)
    assertEquals(Tile.STATE_INACTIVE, service.qsTile.state)
  }

  @Test
  fun `accepts taps again when a handler never ends`() {
    declareToggle()
    val service = open(FirstTile::class.java)

    service.onClick()
    ShadowLooper.idleMainLooper(TapTask.TIMEOUT_MS + 1, TimeUnit.MILLISECONDS)
    service.onClick()

    assertEquals(2, startedTasks.size)
  }

  @Test
  fun `a busy tile does not block other tiles`() {
    declareToggle()
    app.declareTile(SecondTile::class.java) { putString(DeclaredTile.META_ID, "second") }

    open(FirstTile::class.java).onClick()
    open(SecondTile::class.java).onClick()

    assertEquals(listOf("first", "second"), startedTasks.map { it.event["tileId"] })
  }

  @Test
  fun `tap starts React Native when the app is closed`() {
    `when`(reactHost.currentReactContext).thenReturn(null)
    declareToggle()

    open(FirstTile::class.java).onClick()
    assertEquals(0, startedTasks.size)
    verify(reactHost).start()

    val listener = mockingDetails(reactHost).invocations
      .single { it.method.name == "addReactInstanceEventListener" }
      .getArgument<ReactInstanceEventListener>(0)
    listener.onReactContextInitialized(reactContext)
    ShadowLooper.idleMainLooper()

    assertEquals("active", startedTasks.single().event["state"])
    verify(reactHost).removeReactInstanceEventListener(listener)
  }

  @Test
  fun `tap on a locked device asks to unlock first`() {
    declareToggle()
    val service = open(FirstTile::class.java)
    shadowOf(service).setLocked(true)

    service.onClick()
    // Robolectric then runs unlockAndRun() callbacks, as if the user unlocked the device.
    ShadowLooper.idleMainLooper()

    assertEquals(false, startedTasks.single().event["isLocked"])
  }

  @Test
  fun `tap on a locked device goes through when the tile allows it`() {
    app.declareTile(FirstTile::class.java) {
      putString(DeclaredTile.META_ID, "first")
      putBoolean(DeclaredTile.META_ALLOW_WHEN_LOCKED, true)
    }
    val service = open(FirstTile::class.java)
    shadowOf(service).setLocked(true)

    service.onClick()

    assertEquals(true, startedTasks.single().event["isLocked"])
  }

  @Test
  fun `tap opens the URL of the tile`() {
    declareActivity(Intent.ACTION_VIEW, scheme = "myapp")
    app.declareTile(FirstTile::class.java) {
      putString(DeclaredTile.META_ID, "first")
      putString(DeclaredTile.META_OPEN_URL, "myapp://scan")
    }

    open(FirstTile::class.java).onClick()

    assertEquals("myapp://scan", shadowOf(app).nextStartedActivity.dataString)
    assertEquals(0, startedTasks.size)
  }

  @Test
  @Config(sdk = [33])
  fun `tap opens the URL of the tile before Android 14`() = `tap opens the URL of the tile`()

  @Test
  fun `tap adds a timestamp to the URL when asked`() {
    declareActivity(Intent.ACTION_VIEW, scheme = "myapp")
    app.declareTile(FirstTile::class.java) {
      putString(DeclaredTile.META_ID, "first")
      putString(DeclaredTile.META_OPEN_URL, "myapp://scan?from=tile")
      putBoolean(DeclaredTile.META_APPEND_TIMESTAMP, true)
    }

    open(FirstTile::class.java).onClick()

    val url = shadowOf(app).nextStartedActivity.dataString!!
    assertTrue(url, url.matches(Regex("myapp://scan\\?from=tile&ts=\\d+")))
  }

  @Test
  fun `tap opens the app when no activity handles the URL`() {
    declareActivity(Intent.ACTION_MAIN, category = Intent.CATEGORY_LAUNCHER)
    app.declareTile(FirstTile::class.java) {
      putString(DeclaredTile.META_ID, "first")
      putString(DeclaredTile.META_OPEN_URL, "typo://scan")
    }

    open(FirstTile::class.java).onClick()

    val intent = shadowOf(app).nextStartedActivity
    assertEquals(Intent.ACTION_MAIN, intent.action)
    assertNull(intent.data)
  }

  @Test
  fun `remembers whether the tile is in the panel`() {
    declareToggle()
    val tile = DeclaredTile.all(app).single()
    val service = Robolectric.setupService(FirstTile::class.java)
    assertEquals(false, TileStore.read(app, tile).isAdded)

    service.onTileAdded()
    assertEquals(true, TileStore.read(app, tile).isAdded)

    service.onTileRemoved()
    assertEquals(false, TileStore.read(app, tile).isAdded)
  }

  @Test
  fun `accepts IDs that look like numbers`() {
    app.declareTile(FirstTile::class.java) { putInt(DeclaredTile.META_ID, 1) }

    assertEquals("1", DeclaredTile.all(app).single().id)
  }

  @Test
  fun `skips tiles that do not use this library`() {
    app.declareTile(TileService::class.java) {}

    assertEquals(0, DeclaredTile.all(app).size)
  }

  private fun declareToggle() {
    app.declareTile(FirstTile::class.java) {
      putString(DeclaredTile.META_ID, "first")
      putBoolean(TileService.META_DATA_TOGGLEABLE_TILE, true)
    }
  }

  private fun declareActivity(action: String, category: String? = null, scheme: String? = null) {
    val component = ComponentName(app, "MainActivity")
    shadowOf(app.packageManager).addOrUpdateActivity(
      ActivityInfo().apply {
        packageName = component.packageName
        name = component.className
        applicationInfo = app.applicationInfo
      }
    )
    shadowOf(app.packageManager).addIntentFilterForActivity(
      component,
      IntentFilter(action).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        category?.let { addCategory(it) }
        scheme?.let { addDataScheme(it) }
      }
    )
  }

  private fun <T : QsTileService> open(service: Class<T>): T =
    Robolectric.setupService(service).apply {
      launchPendingIntentsOf(this)
      onStartListening()
    }

  private fun finish(task: StartedTask) {
    HeadlessJsTaskContext.getInstance(reactContext as ReactContext).finishTask(task.id)
    ShadowLooper.idleMainLooper()
  }

  /** Robolectric does not support `startActivityAndCollapse(PendingIntent)`, so act as SystemUI. */
  private fun launchPendingIntentsOf(service: TileService) {
    val systemUi = Class.forName("android.service.quicksettings.IQSService")
    val connection = Proxy.newProxyInstance(systemUi.classLoader, arrayOf(systemUi)) { _, method, args ->
      if (method.name == "startActivity") {
        (args[1] as PendingIntent).send()
      }
      null
    }
    ReflectionHelpers.setField(TileService::class.java, service, "mService", connection)
  }
}
