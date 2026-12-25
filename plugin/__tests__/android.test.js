const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { updateManifest, updateStrings, writeFiles } = require('../android');

const toggle = {
  id: 'vpn',
  label: 'VPN',
  icon: './ic_vpn.xml',
  toggleable: true,
};
const link = {
  id: 'scan-code',
  label: 'Scan',
  icon: './ic_scan.xml',
  openUrl: 'myapp://scan',
};

const createManifest = () => ({
  manifest: {
    application: [
      {
        $: { 'android:name': '.MainApplication' },
        activity: [
          {
            '$': { 'android:name': '.MainActivity' },
            'intent-filter': [
              {
                action: [
                  { $: { 'android:name': 'android.intent.action.MAIN' } },
                ],
                category: [
                  { $: { 'android:name': 'android.intent.category.LAUNCHER' } },
                ],
              },
            ],
          },
        ],
        service: [{ $: { 'android:name': '.OtherService' } }],
      },
    ],
  },
});
const getServices = ({ manifest }) =>
  manifest.application[0].service.map((it) => it.$['android:name']);
const getFilters = ({ manifest }) =>
  manifest.application[0].activity[0]['intent-filter'];

it('declares a service for each tile', () => {
  const manifest = updateManifest(createManifest(), { tiles: [toggle, link] });

  expect(getServices(manifest)).toEqual([
    '.OtherService',
    'com.qstiles.generated.VpnTileService',
    'com.qstiles.generated.ScanCodeTileService',
  ]);
  expect(manifest.manifest.application[0].service[1]).toMatchObject({
    '$': {
      'android:exported': 'true',
      'android:icon': '@drawable/ic_vpn',
      'android:label': '@string/qstiles_label_vpn',
      'android:permission': 'android.permission.BIND_QUICK_SETTINGS_TILE',
    },
    'meta-data': [
      { $: { 'android:name': 'com.qstiles.ID', 'android:value': 'vpn' } },
      {
        $: {
          'android:name': 'android.service.quicksettings.TOGGLEABLE_TILE',
          'android:value': 'true',
        },
      },
    ],
  });
});

it('replaces what an earlier prebuild added', () => {
  const manifest = createManifest();
  const before = { tiles: [toggle, link], openAppOnLongPress: true };

  updateManifest(manifest, before);
  updateManifest(manifest, before);
  expect(getServices(manifest)).toHaveLength(3);
  expect(getFilters(manifest)).toHaveLength(2);

  updateManifest(manifest, { tiles: [link] });
  expect(getServices(manifest)).toEqual([
    '.OtherService',
    'com.qstiles.generated.ScanCodeTileService',
  ]);
  expect(getFilters(manifest)).toHaveLength(1);
});

it('only replaces its own strings', () => {
  const strings = {
    resources: {
      string: [
        { $: { name: 'app_name' }, _: 'App' },
        { $: { name: 'qstiles_label_old' }, _: 'Old' },
      ],
    },
  };

  updateStrings(strings, { tiles: [link] });

  expect(strings.resources.string.map((item) => [item.$.name, item._])).toEqual(
    [
      ['app_name', 'App'],
      ['qstiles_label_scan_code', 'Scan'],
    ]
  );
});

describe('writeFiles', () => {
  let root;
  const read = (file) =>
    fs.readFileSync(path.join(root, 'android/app/src/main', file), 'utf8');

  beforeEach(() => {
    root = fs.mkdtempSync(path.join(os.tmpdir(), 'qs-tiles-'));
    for (const name of ['ic_vpn', 'ic_scan', 'ic_on']) {
      fs.writeFileSync(path.join(root, `${name}.xml`), `<vector ${name}/>`);
    }
  });
  afterEach(() => fs.rmSync(root, { recursive: true }));

  it('writes classes, icons and keep rules', () => {
    writeFiles(root, path.join(root, 'android'), {
      tiles: [toggle, link],
      extraIcons: ['./ic_on.xml'],
    });

    const classes = read('java/com/qstiles/generated/Tiles.kt');
    expect(classes).toContain('class VpnTileService : QsTileService()');
    expect(classes).toContain('class ScanCodeTileService : QsTileService()');
    expect(read('res/drawable/ic_on.xml')).toBe('<vector ic_on/>');
    expect(read('res/raw/qstiles_keep.xml')).toContain(
      '"@drawable/ic_vpn,@drawable/ic_scan,@drawable/ic_on"'
    );
  });

  it.each([
    ['missing', null, 'does not exist'],
    ['an SVG', '<svg/>', 'not an Android vector drawable'],
  ])('rejects an icon that is %s', (_, contents, message) => {
    fs.rmSync(path.join(root, 'ic_vpn.xml'));
    if (contents) {
      fs.writeFileSync(path.join(root, 'ic_vpn.xml'), contents);
    }

    expect(() =>
      writeFiles(root, path.join(root, 'android'), { tiles: [toggle] })
    ).toThrow(message);
  });
});
