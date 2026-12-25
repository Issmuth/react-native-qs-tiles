package com.qstiles

import android.service.quicksettings.Tile
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.BridgeReactContext
import com.facebook.react.bridge.JavaOnlyMap
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.WritableMap
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, sdk = [35])
@Suppress("DEPRECATION") // BridgeReactContext is the only ReactApplicationContext to construct.
class QsTilesModuleTest {
  private val app get() = RuntimeEnvironment.getApplication() as TestApp
  private lateinit var module: QsTilesModule
  private lateinit var arguments: MockedStatic<Arguments>

  @Before
  fun setUp() {
    // The real implementation needs native libraries.
    arguments = mockStatic(Arguments::class.java)
    arguments.`when`<WritableMap> { Arguments.createMap() }.thenAnswer { JavaOnlyMap() }

    app.declareTile(FirstTile::class.java) { putString(DeclaredTile.META_ID, "first") }
    module = QsTilesModule(BridgeReactContext(app))
  }

  @After
  fun tearDown() = arguments.close()

  @Test
  fun `starts with the look from the manifest`() {
    assertEquals(
      mapOf(
        "id" to "first",
        "state" to "inactive",
        "label" to "FirstTile",
        "subtitle" to null,
        "activeUntil" to null,
        "isAdded" to false
      ),
      getTile()
    )
  }

  @Test
  fun `keeps omitted fields and resets null ones`() {
    update("state" to "active", "label" to "VPN", "subtitle" to "Paris")
    update("subtitle" to "London")
    assertEquals("active", getTile()["state"])
    assertEquals("VPN", getTile()["label"])
    assertEquals("London", getTile()["subtitle"])

    update("label" to null, "subtitle" to null)
    assertEquals("active", getTile()["state"])
    assertEquals("FirstTile", getTile()["label"])
    assertEquals(null, getTile()["subtitle"])
  }

  @Test
  fun `redraws the tile right away when the panel is open`() {
    val service = Robolectric.setupService(FirstTile::class.java)
    service.onStartListening()

    update("state" to "active", "label" to "VPN", "subtitle" to "Paris")

    assertEquals(Tile.STATE_ACTIVE, service.qsTile.state)
    assertEquals("VPN", service.qsTile.label)
    assertEquals("Paris", service.qsTile.subtitle)
    service.onStopListening()
  }

  @Test
  fun `draws earlier updates when the panel opens`() {
    update("state" to "unavailable")

    val service = Robolectric.setupService(FirstTile::class.java)
    service.onStartListening()

    assertEquals(Tile.STATE_UNAVAILABLE, service.qsTile.state)
    service.onStopListening()
  }

  @Test
  fun `turns a tile off by itself, also while the panel is open`() {
    val service = Robolectric.setupService(FirstTile::class.java)
    service.onStartListening()
    val end = System.currentTimeMillis() + 1_000

    // Any drawable will do. This one comes with AppCompat, which React Native depends on.
    val icon = "abc_ic_search_api_material"
    val originalIcon = service.qsTile.icon.resId

    update("activeUntil" to end, "subtitle" to "Until 14:30", "icon" to icon)
    assertEquals(Tile.STATE_ACTIVE, service.qsTile.state)
    assertNotEquals(originalIcon, service.qsTile.icon.resId)
    assertEquals(end.toDouble(), getTile()["activeUntil"])

    // Robolectric only simulates the clock of the looper, not the one that expiry goes by.
    Thread.sleep(1_100)
    ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    assertEquals(Tile.STATE_INACTIVE, service.qsTile.state)
    assertEquals(null, service.qsTile.subtitle)
    assertEquals(originalIcon, service.qsTile.icon.resId)
    assertEquals("inactive", getTile()["state"])
    assertEquals(null, getTile()["activeUntil"])
    service.onStopListening()

    // The subtitle and icon belonged to the period that ended.
    update("state" to "active")
    service.onStartListening()
    assertEquals(null, service.qsTile.subtitle)
    assertEquals(originalIcon, service.qsTile.icon.resId)
  }

  @Test
  fun `a new state cancels an earlier end time`() {
    update("activeUntil" to System.currentTimeMillis() + 60_000)
    update("state" to "active")

    assertEquals("active", getTile()["state"])
    assertEquals(null, getTile()["activeUntil"])
  }

  @Test
  fun `other changes keep the end time`() {
    val end = System.currentTimeMillis() + 60_000
    update("activeUntil" to end)
    update("label" to "VPN")

    assertEquals(end.toDouble(), getTile()["activeUntil"])
  }

  @Test
  fun `rejects mistakes without changing the tile`() {
    val before = getTile()

    val unknownTile = call { module.updateTile("frist", JavaOnlyMap(), it) }
    assertEquals("UNKNOWN_TILE", unknownTile.code)
    assertTrue(unknownTile.message, unknownTile.message!!.contains("\"first\""))
    assertEquals("INVALID_STATE", update("state" to "on", "label" to "VPN").code)
    assertEquals(
      "INVALID_STATE",
      update("state" to "inactive", "activeUntil" to System.currentTimeMillis() + 60_000).code
    )
    assertEquals("ICON_NOT_FOUND", update("icon" to "missing", "label" to "VPN").code)

    assertEquals(before, getTile())
  }

  @Test
  @Config(sdk = [32])
  fun `reports that the add tile prompt is unsupported before Android 13`() {
    assertEquals("unsupported", call { module.requestAddTile("first", it) }.value)
  }

  private fun update(vararg fields: Pair<String, Any?>): Settled {
    val map = JavaOnlyMap()
    fields.forEach { (key, value) ->
      when (value) {
        null -> map.putNull(key)
        is Long -> map.putDouble(key, value.toDouble())
        else -> map.putString(key, value as String)
      }
    }
    return call { module.updateTile("first", map, it) }.also { ShadowLooper.idleMainLooper() }
  }

  private fun getTile(): Map<String, Any?> =
    (call { module.getTile("first", it) }.value as JavaOnlyMap).toHashMap()

  private class Settled(val value: Any?, val code: String?, val message: String?)

  /** Runs a module method that settles its promise right away. */
  private fun call(block: (Promise) -> Unit): Settled {
    var settled: Settled? = null
    val promise = Proxy.newProxyInstance(
      javaClass.classLoader,
      arrayOf(Promise::class.java)
    ) { _, method, args ->
      settled = if (method.name == "resolve") {
        Settled(args[0], null, null)
      } else {
        Settled(null, args[0] as String?, args[1] as String?)
      }
      null
    } as Promise

    block(promise)
    return settled!!
  }
}
