const { parseOptions } = require('../options');

const tile = { id: 'vpn', label: 'VPN', icon: './assets/ic_vpn.xml' };
const parse = (changes) => () =>
  parseOptions({ tiles: [{ ...tile, ...changes }] });

it('accepts valid options', () => {
  const options = {
    tiles: [
      { ...tile, toggleable: true, allowWhenLocked: true },
      {
        ...tile,
        id: 'scan-code_2',
        openUrl: 'myapp://scan',
        appendTimestamp: true,
        ios: { systemImage: 'qrcode.viewfinder' },
      },
    ],
    extraIcons: ['./assets/ic_vpn_on.xml'],
    openAppOnLongPress: true,
  };

  expect(parseOptions(options)).toBe(options);
});

it.each([
  ['no options', () => parseOptions(undefined), 'at least one tile'],
  ['no tiles', () => parseOptions({ tiles: [] }), 'at least one tile'],
  [
    'an unknown plugin option',
    () => parseOptions({ tiles: [tile], icons: [] }),
    'unknown option "icons"',
  ],
  ['a missing label', parse({ label: undefined }), '"vpn" needs "label"'],
  ['a missing icon', parse({ icon: undefined }), '"vpn" needs "icon"'],
  ['a missing ID', parse({ id: undefined }), 'tile 1 needs "id"'],
  ['a misspelled option', parse({ toggable: true }), '"toggable"'],
  ['a wrong type', parse({ toggleable: 'yes' }), 'must be of type boolean'],
  ['an ID that is no class name', parse({ id: '1st tile' }), 'start with a'],
  ['a PNG icon', parse({ icon: './icon.png' }), 'vector drawable'],
  ['a bad icon name', parse({ icon: './ic-vpn.xml' }), 'lowercase letters'],
  ['a relative URL', parse({ openUrl: '/scan' }), 'full URL'],
  ['a timestamp without URL', parse({ appendTimestamp: true }), 'needs'],
  [
    'a toggle that opens the app',
    parse({ toggleable: true, openUrl: 'myapp://scan' }),
    'cannot be toggleable',
  ],
  [
    'an iOS button without URL',
    parse({ ios: { systemImage: 'star' } }),
    'needs "openUrl"',
  ],
  [
    'an iOS button without image',
    parse({ openUrl: 'myapp://scan', ios: {} }),
    'needs "systemImage"',
  ],
  [
    'IDs that share a class name on macOS',
    () => parseOptions({ tiles: [tile, { ...tile, id: 'VPN' }] }),
    'too similar',
  ],
])('rejects %s', (_, run, message) => {
  expect(run).toThrow(message);
});
