# react-native-qs-tiles

Add your React Native app to the Android notification panel as **Quick Settings tiles**: the buttons next to Wi‑Fi and Flashlight that users see when they pull down the shade.

- Handle taps in JavaScript, even when the app is closed
- Or open the app at a deep link
- As many tiles as you need, each with its own state, label, subtitle and icon
- Ask users to add your tile with the system prompt (Android 13+)
- Set everything up from your app config with the Expo config plugin
- Add matching **Control Center buttons** on iOS 18, for tiles that open a deep link (experimental)

## Requirements

- React Native 0.80 or above, with the New Architecture
- Android 7 (API 24) or above
- For Control Center buttons: Expo SDK 54 or above, and iOS 18 or above on the device

The JavaScript API controls Android tiles only. On iOS its functions do nothing, so you do not need platform checks.

## Installation

```sh
npm install react-native-qs-tiles
```

This package contains native code, so it does not work in Expo Go. Use a [development build](https://docs.expo.dev/develop/development-builds/introduction/).

## Quick start

**1. Declare the tile.** With Expo, add the [config plugin](#expo) to your app config and run `npx expo prebuild`:

```json
{
  "expo": {
    "plugins": [
      [
        "react-native-qs-tiles",
        {
          "tiles": [
            {
              "id": "vpn",
              "label": "VPN",
              "icon": "./assets/ic_tile_vpn.xml",
              "toggleable": true
            }
          ]
        }
      ]
    ]
  }
}
```

Without Expo, declare it in `android/app/src/main/AndroidManifest.xml`, inside `<application>`:

```xml
<service
  android:name="com.qstiles.QsTileService"
  android:exported="true"
  android:icon="@drawable/ic_tile_vpn"
  android:label="VPN"
  android:permission="android.permission.BIND_QUICK_SETTINGS_TILE">
  <intent-filter>
    <action android:name="android.service.quicksettings.action.QS_TILE" />
  </intent-filter>
  <meta-data android:name="com.qstiles.ID" android:value="vpn" />
  <meta-data android:name="android.service.quicksettings.TOGGLEABLE_TILE" android:value="true" />
</service>
```

The icon must be a white [vector drawable](https://developer.android.com/develop/ui/views/graphics/vector-drawable-resources) on a transparent background. Android tints it.

**2. Handle taps** at the top level of `index.js` (with Expo Router, see [below](#expo-router)):

```js
import { setTapHandler, updateTile } from 'react-native-qs-tiles';

setTapHandler('vpn', async ({ state }) => {
  if (state === 'active') {
    const server = await connect();
    await updateTile('vpn', { subtitle: server.city });
  } else {
    await disconnect();
    await updateTile('vpn', { subtitle: null });
  }
});
```

Do not call `setTapHandler` inside a component. When the app is closed, Android starts your JavaScript without rendering anything, so the handler would never be set.

**3. Offer the tile** to your users, for example from a button in your settings screen:

```js
import { requestAddTile } from 'react-native-qs-tiles';

const result = await requestAddTile('vpn');
```

Users can also add the tile themselves by editing their Quick Settings panel.

## Expo

| Plugin option | |
| --- | --- |
| `tiles` | **Required.** Your tiles, see below. |
| `extraIcons` | Paths to more vector drawables, to switch to with `updateTile(id, { icon })`. |
| `openAppOnLongPress` | A long press on a tile opens your app instead of the app info screen. |

| Tile option | |
| --- | --- |
| `id` | **Required.** The ID you use in JavaScript. Do not change it after a release: Android would remove the tile from your users' panels. |
| `label` | **Required.** |
| `icon` | **Required.** Path to a white [vector drawable](https://developer.android.com/develop/ui/views/graphics/vector-drawable-resources) (`.xml`) on a transparent background. Android tints it. To convert an SVG, use Android Studio: File > New > Vector Asset. |
| `toggleable` | The tile turns on and off. Each tap flips its state before your handler runs. |
| `openUrl` | Taps open this deep link in your app instead of running a tap handler. |
| `openApp` | Taps open your app instead of running a tap handler. |
| `allowWhenLocked` | Taps work on the lock screen. By default Android asks the user to unlock first, so that nobody else can use the tile. |
| `appendTimestamp` | Adds `ts=<milliseconds>` to `openUrl`. Use it if your router ignores a link to the screen that is already open. |
| `ios` | Also adds a [Control Center button](#control-center-on-ios). |

### Expo Router

Tap handlers must be set before your app renders. Create an `index.js` that loads them first:

```js
import './tiles'; // calls setTapHandler
import 'expo-router/entry';
```

Then set `"main": "index.js"` in `package.json`.

### Control Center on iOS

> **Experimental.** The generated Swift code builds with Xcode 26, but nobody has tested the button on a device yet. Please [open an issue](https://github.com/Issmuth/react-native-qs-tiles/issues) if it does not work for you.

iOS 18 and above let users add buttons of your app to Control Center, the lock screen and the Action button. A button can only open your app, so this works for tiles with `openUrl`:

```json
{
  "id": "scan",
  "label": "Scan",
  "icon": "./assets/ic_tile_scan.xml",
  "openUrl": "myapp://scan",
  "ios": { "systemImage": "qrcode.viewfinder" }
}
```

`systemImage` is the name of an [SF Symbol](https://developer.apple.com/sf-symbols/). You also need to:

1. Run `npx expo install @bacons/apple-targets`, which creates the app extension that iOS requires. If it adds itself to `plugins`, list it **after** `react-native-qs-tiles`.
2. Set `ios.bundleIdentifier` and `ios.appleTeamId` in your app config.
3. Use the custom `scheme` of your app in `openUrl`, not an `https` link.

The plugin writes the extension to `targets/qs-tiles` on every prebuild. Do not edit it.

**If your app already has a widget:** prebuild crashes in `@bacons/apple-targets` (seen with 4.0.7 and 5.0.0) when an app has two widget extensions, with `Cannot read properties of undefined (reading 'removeFromProject')`. Leave out `ios` in that case. Your Android tiles are not affected.

## Declaring tiles without Expo

These `<meta-data>` entries go inside the tile's `<service>`:

| Name | Value | |
| --- | --- | --- |
| `com.qstiles.ID` | string | **Required.** The ID you use in JavaScript. |
| `android.service.quicksettings.TOGGLEABLE_TILE` | boolean | The tile turns on and off. Each tap flips its state before your handler runs. |
| `com.qstiles.OPEN_URL` | string | Taps open this deep link in your app instead of running a tap handler. |
| `com.qstiles.APPEND_TIMESTAMP` | boolean | Adds `ts=<milliseconds>` to that link. Use it if your router ignores a link to the screen that is already open. |
| `com.qstiles.OPEN_APP` | boolean | Taps open your app instead of running a tap handler. |
| `com.qstiles.ALLOW_WHEN_LOCKED` | boolean | Taps work on the lock screen. By default Android asks the user to unlock first, so that nobody else can use the tile. |

### More than one tile

Android identifies a tile by its service class, so each tile needs its own. Add an empty class for every extra tile, for example in `android/app/src/main/java/com/yourapp/Tiles.kt`:

```kotlin
package com.yourapp

import com.qstiles.QsTileService

class ScanTileService : QsTileService()
```

Then declare it like the first one, with `android:name=".ScanTileService"` and its own `com.qstiles.ID`.

Do not rename these classes after you release them. Android would remove the tile from your users' panels.

### Icons

If you switch icons with `updateTile` and use resource shrinking, [keep the drawables](https://developer.android.com/topic/performance/app-optimization/customize-which-resources-to-keep). They are only referenced by name, so they look unused.

### Long press

A long press on a tile shows the app info screen. To open your app instead, add this to your main activity:

```xml
<intent-filter>
  <action android:name="android.service.quicksettings.action.QS_TILE_PREFERENCES" />
  <category android:name="android.intent.category.DEFAULT" />
</intent-filter>
```

## Deep links

A tile with a deep link needs an activity that [accepts the URL](https://reactnative.dev/docs/linking#enabling-deep-links). Expo sets this up when your app config has a `scheme`. Read the URL with React Native's `Linking` or your router, like any other deep link.

**Any app or website can open the same link.** Receiving it does not prove that the user tapped your tile, so do not pay, send or delete anything without asking the user first.

## API

### `setTapHandler(tileId, handler)`

Runs `handler` every time the user taps the tile. It receives:

| Field | |
| --- | --- |
| `tileId` | The ID of the tile. |
| `state` | `'active'` or `'inactive'`, after the tap. Toggleable tiles have already flipped. |
| `previousState` | The state before the tap. |
| `isLocked` | Whether the device is locked. Only ever `true` for tiles that allow taps on the lock screen. |

- Return a promise if your work is asynchronous. Further taps on the same tile are ignored until it settles, for at most 30 seconds.
- If the handler throws, a toggleable tile goes back to its previous state.
- Keep it short. Android may stop your app about 30 seconds after the user closes the panel. For longer work, start a foreground service or schedule a job from the handler.

### `updateTile(tileId, update)`

Changes how the tile looks. Omitted fields keep their value, and the look is remembered when the app closes.

| Field | |
| --- | --- |
| `state` | `'active'`, `'inactive'` or `'unavailable'`. Android ignores taps on unavailable tiles. |
| `activeUntil` | Makes the tile active until this time, in milliseconds since the epoch. It then turns inactive by itself, even if your app is closed, and goes back to no subtitle and the icon you declared. Changing `state` cancels this. |
| `label` | `null` goes back to the label you declared. |
| `subtitle` | The second line, on Android 10 and above. When `null`, recent versions of Android show "On" or "Off". |
| `icon` | The name of a drawable, such as `'ic_tile_on'`. `null` goes back to the icon you declared. |

For example, for a timer of 25 minutes:

```js
await updateTile('focus', { activeUntil: Date.now() + 25 * 60 * 1000 });
```

### `requestAddTile(tileId)`

Shows the system prompt to add the tile. The app must be in the foreground. Resolves to:

| Result | |
| --- | --- |
| `'added'` | The user accepted. |
| `'already-added'` | The tile was in the panel already. |
| `'dismissed'` | The user declined, or has declined so often that Android no longer asks. |
| `'unsupported'` | Android 12 or below, or iOS. |

### `getTile(tileId)`

Resolves to `{ id, state, label, subtitle, activeUntil, isAdded }`, or `null` on iOS.

### `moveTaskToBack()`

Sends your app to the background, which returns the user to what they were doing before a tile opened your app. Does nothing on iOS.

### `addTileListener(listener)`

Calls `listener` with the tile whenever any tile is tapped, updated, added or removed while your JavaScript is running. Use it to keep your screens in sync:

```js
useEffect(() => {
  const subscription = addTileListener((tile) => {
    if (tile.id === 'vpn') setIsOn(tile.state === 'active');
  });
  return () => subscription.remove();
}, []);
```

### `isSupported`

`false` on iOS.

## Good to know

- **The first tap after a while is slower.** If the app is closed, Android has to start it and load your JavaScript before the handler runs. Toggleable tiles still flip right away.
- **Test closed-app taps with a release build**, or keep Metro running. Debug builds load their JavaScript from Metro.
- **Avoid `android.service.quicksettings.ACTIVE_TILE`** on tiles with a tap handler. Android can disconnect such a tile as soon as it updates, which may stop your handler halfway.

## Credits

The iOS part relies on what [react-native-quick-settings-tile](https://www.npmjs.com/package/react-native-quick-settings-tile) documented about opening a URL from a Control Center button.

## Contributing

- [Development workflow](CONTRIBUTING.md#development-workflow)
- [Sending a pull request](CONTRIBUTING.md#sending-a-pull-request)
- [Code of conduct](CODE_OF_CONDUCT.md)

## License

MIT
