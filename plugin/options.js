const fs = require('node:fs');
const path = require('node:path');

/**
 * @typedef {object} TileOptions
 * @property {string} id The ID to use in JavaScript. Changing it later removes
 *   the tile from the panels of your users.
 * @property {string} label
 * @property {string} icon Path to an Android vector drawable (`.xml`).
 * @property {boolean} [toggleable] Each tap flips the tile on or off.
 * @property {boolean} [allowWhenLocked] Taps work on the lock screen.
 * @property {boolean} [openApp] Taps open the app.
 * @property {string} [openUrl] Taps open the app at this deep link.
 * @property {boolean} [appendTimestamp] Adds `ts=<milliseconds>` to `openUrl`,
 *   so that every tap opens a different URL.
 * @property {{ systemImage: string }} [ios] Also adds a Control Center button
 *   on iOS 18 and above. Needs `openUrl`.
 *
 * @typedef {object} Options
 * @property {TileOptions[]} tiles
 * @property {string[]} [extraIcons] Paths to more vector drawables, to switch to
 *   with `updateTile(id, { icon })`.
 * @property {boolean} [openAppOnLongPress] A long press on a tile opens the app
 *   instead of the app info screen.
 */

const TILE_KEYS = {
  id: 'string',
  label: 'string',
  icon: 'string',
  toggleable: 'boolean',
  allowWhenLocked: 'boolean',
  openApp: 'boolean',
  openUrl: 'string',
  appendTimestamp: 'boolean',
  ios: 'object',
};
const REQUIRED_TILE_KEYS = ['id', 'label', 'icon'];
const OPTION_KEYS = ['tiles', 'extraIcons', 'openAppOnLongPress'];

function fail(message) {
  throw new Error(`react-native-qs-tiles: ${message}`);
}

function checkKeys(object, allowed, where) {
  for (const key of Object.keys(object)) {
    if (!allowed.includes(key)) {
      fail(`${where} has an unknown option "${key}".`);
    }
  }
}

/**
 * Fails on mistakes that would otherwise only show up as a tile that does
 * nothing, or as an error in generated code.
 *
 * @param {unknown} props
 * @returns {Options}
 */
function parseOptions(props) {
  if (!Array.isArray(props?.tiles) || props.tiles.length === 0) {
    fail('add at least one tile to the "tiles" option of the config plugin.');
  }
  checkKeys(props, OPTION_KEYS, 'the config plugin');
  props.tiles.forEach(checkTile);

  // Two class files that only differ in case would overwrite each other on macOS.
  const classNames = props.tiles.map((tile) =>
    toClassName(tile.id).toLowerCase()
  );
  const duplicate = classNames.findIndex(
    (name, index) => classNames.indexOf(name) !== index
  );
  if (duplicate !== -1) {
    fail(`the ID "${props.tiles[duplicate].id}" is too similar to another ID.`);
  }

  for (const icon of listIcons(props)) {
    if (!/^[a-z][a-z0-9_]*\.xml$/.test(getFileName(icon))) {
      fail(
        `the icon "${icon}" must be an Android vector drawable, with a name of ` +
          'lowercase letters, digits and underscores, such as "ic_tile.xml".'
      );
    }
  }
  return props;
}

function checkTile(tile, index) {
  const where = tile?.id ? `the tile "${tile.id}"` : `tile ${index + 1}`;

  for (const key of REQUIRED_TILE_KEYS) {
    if (!tile?.[key]) {
      fail(`${where} needs "${key}".`);
    }
  }
  checkKeys(tile, Object.keys(TILE_KEYS), where);
  for (const [key, value] of Object.entries(tile)) {
    if (typeof value !== TILE_KEYS[key]) {
      fail(`"${key}" of ${where} must be of type ${TILE_KEYS[key]}.`);
    }
  }

  if (!/^[a-zA-Z][a-zA-Z0-9_-]*$/.test(tile.id)) {
    fail(
      `the ID "${tile.id}" must start with a letter, followed by letters, ` +
        'digits, dashes and underscores.'
    );
  }
  if (tile.openUrl != null && !URL.canParse(tile.openUrl)) {
    fail(`"openUrl" of ${where} must be a full URL, such as "myapp://scan".`);
  }
  if (tile.appendTimestamp && !tile.openUrl) {
    fail(`"appendTimestamp" of ${where} needs "openUrl".`);
  }
  if (tile.toggleable && (tile.openUrl || tile.openApp)) {
    fail(
      `${where} cannot be toggleable and also open the app. Taps do either one.`
    );
  }
  if (tile.ios) {
    checkKeys(tile.ios, ['systemImage'], `"ios" of ${where}`);
    if (!/^[a-zA-Z0-9.]+$/.test(tile.ios.systemImage ?? '')) {
      fail(
        `"ios" of ${where} needs "systemImage": the name of an SF Symbol, ` +
          'such as "qrcode.viewfinder".'
      );
    }
    if (!tile.openUrl) {
      fail(
        `"ios" of ${where} needs "openUrl". Control Center buttons can only ` +
          'open the app.'
      );
    }
  }
}

/** `my-tile` → `MyTile` */
function toClassName(id) {
  return id
    .split(/[-_]+/)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join('');
}

/** @param {Options} options */
function listIcons({ tiles, extraIcons = [] }) {
  return [...new Set([...tiles.map((tile) => tile.icon), ...extraIcons])];
}

function getFileName(file) {
  return file.split(/[\\/]/).pop();
}

/** Leaves files that are up to date alone, so that nothing rebuilds for them. */
function writeFile(file, contents) {
  if (fs.existsSync(file) && fs.readFileSync(file, 'utf8') === contents) {
    return;
  }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, contents);
}

module.exports = {
  parseOptions,
  toClassName,
  listIcons,
  getFileName,
  writeFile,
  fail,
};
