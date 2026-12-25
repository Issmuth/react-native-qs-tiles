import { AppRegistry } from 'react-native';
import NativeQsTiles from './NativeQsTiles';
import type {
  AddTileResult,
  Tile,
  TileSubscription,
  TileTapEvent,
  TileTapHandler,
  TileUpdate,
} from './types';

export type * from './types';

// Keep in sync with TapTask.kt
const TAP_TASK = 'QsTilesTap';

const tapHandlers = new Map<string, TileTapHandler>();
let isTapTaskRegistered = false;

/**
 * Whether this API controls tiles on this platform: `true` on Android only.
 * Control Center buttons on iOS open your app, and have no API.
 */
export const isSupported = NativeQsTiles != null;

/**
 * Runs `handler` every time the user taps the tile, even when the app is
 * closed.
 *
 * Call this at the top level of `index.js`. When the app is closed Android
 * starts your JavaScript without rendering any component, so a handler set
 * inside a component would never be registered.
 *
 * If the handler throws, a toggleable tile goes back to its previous state.
 */
export function setTapHandler(tileId: string, handler: TileTapHandler): void {
  if (!isSupported) {
    return;
  }

  tapHandlers.set(tileId, handler);

  if (!isTapTaskRegistered) {
    isTapTaskRegistered = true;
    AppRegistry.registerHeadlessTask(TAP_TASK, () => handleTap);
  }
}

/** Changes how a tile looks. The change is kept until the next update. */
export async function updateTile(
  tileId: string,
  update: TileUpdate
): Promise<void> {
  await NativeQsTiles?.updateTile(tileId, update);
}

/** Resolves to `null` on platforms without Quick Settings tiles. */
export async function getTile(tileId: string): Promise<Tile | null> {
  return NativeQsTiles ? ((await NativeQsTiles.getTile(tileId)) as Tile) : null;
}

/**
 * Shows the system prompt to add the tile to the user's Quick Settings panel.
 * The app must be in the foreground.
 */
export async function requestAddTile(tileId: string): Promise<AddTileResult> {
  return NativeQsTiles
    ? ((await NativeQsTiles.requestAddTile(tileId)) as AddTileResult)
    : 'unsupported';
}

/**
 * Sends your app to the background, which returns the user to what they were
 * doing before a tile opened your app. Does nothing except on Android.
 */
export function moveTaskToBack(): void {
  NativeQsTiles?.moveTaskToBack();
}

/**
 * Calls `listener` whenever any tile is tapped, updated, added or removed while
 * your JavaScript is running. Use it to keep your screens in sync.
 */
export function addTileListener(
  listener: (tile: Tile) => void
): TileSubscription {
  return (
    NativeQsTiles?.onTileChange((tile) => listener(tile as Tile)) ?? {
      remove() {},
    }
  );
}

// This must never reject: React Native only ends a headless task early when its
// promise resolves, and the tile ignores taps until the task has ended.
async function handleTap(event: TileTapEvent): Promise<void> {
  const { tileId, state, previousState } = event;
  const handler = tapHandlers.get(tileId);

  if (!handler) {
    console.warn(
      `react-native-qs-tiles: no tap handler for tile "${tileId}". ` +
        'Call setTapHandler() at the top level of index.js.'
    );
    return;
  }

  try {
    await handler(event);
  } catch (error) {
    console.error(
      `react-native-qs-tiles: the tap handler for tile "${tileId}" failed.`,
      error
    );

    if (state !== previousState) {
      await updateTile(tileId, { state: previousState }).catch(() => {});
    }
  }
}
