/**
 * - `active`: highlighted, for something that is on
 * - `inactive`: dimmed, for something that is off
 * - `unavailable`: greyed out, and taps are ignored by Android
 */
export type TileState = 'active' | 'inactive' | 'unavailable';

export interface Tile {
  /** The `com.qstiles.ID` declared in `AndroidManifest.xml`. */
  id: string;
  state: TileState;
  label: string;
  subtitle: string | null;
  /** When the tile turns inactive by itself, or `null` if it does not. */
  activeUntil: number | null;
  /** Whether the user currently has this tile in their Quick Settings panel. */
  isAdded: boolean;
}

/** Omitted fields keep their current value. */
export interface TileUpdate {
  state?: TileState;
  /**
   * Makes the tile active until this time, in milliseconds since the epoch. The
   * tile then turns inactive and loses its subtitle and icon by itself, even if
   * the app is closed. A later change of `state` cancels this.
   */
  activeUntil?: number | null;
  /** Pass `null` to go back to the label from `AndroidManifest.xml`. */
  label?: string | null;
  /** Second line of the tile. Only shown on Android 10 (API 29) and above. */
  subtitle?: string | null;
  /**
   * Name of a drawable resource, without extension: `'ic_tile_on'` for
   * `res/drawable/ic_tile_on.xml`. Pass `null` to go back to the icon from
   * `AndroidManifest.xml`.
   */
  icon?: string | null;
}

export interface TileTapEvent {
  tileId: string;
  /** The state after the tap. Toggleable tiles have already flipped. */
  state: TileState;
  /** The state before the tap. Same as `state` unless the tile is toggleable. */
  previousState: TileState;
  /** Only ever `true` for tiles declared with `com.qstiles.ALLOW_WHEN_LOCKED`. */
  isLocked: boolean;
}

/** Return a promise to keep the app running until your work is done. */
export type TileTapHandler = (event: TileTapEvent) => void | Promise<unknown>;

/**
 * - `added`: the user accepted
 * - `already-added`: the tile was in the panel already, no prompt was shown
 * - `dismissed`: the user declined, or has declined so often that Android no
 *   longer shows the prompt
 * - `unsupported`: Android 12 or below, or not Android
 */
export type AddTileResult =
  'added' | 'already-added' | 'dismissed' | 'unsupported';

export interface TileSubscription {
  remove(): void;
}
