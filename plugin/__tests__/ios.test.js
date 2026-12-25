const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { renderAppIntents, renderControls, withIosControls } = require('../ios');

const tile = {
  id: 'scan-code',
  label: 'Scan',
  icon: './ic_scan.xml',
  openUrl: 'myapp://scan',
  ios: { systemImage: 'qrcode' },
};

it('escapes text for Swift', () => {
  const swift = renderControls(
    [{ ...tile, label: 'A "b" \\(c)\nd' }],
    'com.example'
  );

  expect(swift).toContain(
    'Label("A \\"b\\" \\\\(c) d", systemImage: "qrcode")'
  );
});

it('adds every button to the bundle', () => {
  const swift = renderControls([tile, { ...tile, id: 'pay' }], 'com.example');

  expect(swift).toMatch(
    /var body: some Widget \{\s+QsTileScanCodeControl\(\)\s+QsTilePayControl\(\)\s+\}/
  );
  expect(swift).toContain('kind: "com.example.qstiles.scan-code"');
});

it.each([
  ['myapp://scan', 'myapp://scan?ts=NOW'],
  ['myapp://scan?a=1', 'myapp://scan?a=1&ts=NOW'],
  ['myapp://scan?a=1#top', 'myapp://scan?a=1&ts=NOW#top'],
])('adds a timestamp to %s', (openUrl, expected) => {
  const now = '\\(Int(Date().timeIntervalSince1970 * 1000))';

  expect(
    renderAppIntents([{ ...tile, openUrl, appendTimestamp: true }])
  ).toContain(`URL(string: "${expected.replace('NOW', now)}")`);
});

describe('withIosControls', () => {
  let projectRoot;
  let config;
  const target = () => path.join(projectRoot, 'targets', 'qs-tiles');

  beforeEach(() => {
    projectRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'qs-tiles-'));
    config = {
      name: 'app',
      slug: 'app',
      ios: { bundleIdentifier: 'com.example' },
      plugins: [['react-native-qs-tiles', {}], '@bacons/apple-targets'],
      _internal: { projectRoot },
    };
  });
  afterEach(() => fs.rmSync(projectRoot, { recursive: true }));

  it('leaves the target to the targets plugin when the app lists it', () => {
    withIosControls(config, { tiles: [tile] });

    expect(fs.readdirSync(target()).sort()).toEqual([
      'Controls.swift',
      'expo-target.config.js',
    ]);
  });

  it('asks for the targets plugin when it is missing', () => {
    config.plugins.pop();

    expect(() => withIosControls(config, { tiles: [tile] })).toThrow(
      'npx expo install @bacons/apple-targets'
    );
  });

  it('rejects an order in which the target would not be found', () => {
    config.plugins.reverse();

    expect(() => withIosControls(config, { tiles: [tile] })).toThrow(
      'list "react-native-qs-tiles" before'
    );
  });

  it('asks for a bundle identifier', () => {
    delete config.ios;

    expect(() => withIosControls(config, { tiles: [tile] })).toThrow(
      'ios.bundleIdentifier'
    );
  });

  it('removes its own target once no tile needs it', () => {
    withIosControls(config, { tiles: [tile] });
    withIosControls(config, { tiles: [{ ...tile, ios: undefined }] });

    expect(fs.existsSync(target())).toBe(false);
  });

  it('never removes a target it did not write', () => {
    fs.mkdirSync(target(), { recursive: true });
    fs.writeFileSync(path.join(target(), 'expo-target.config.js'), '// mine');

    withIosControls(config, { tiles: [{ ...tile, ios: undefined }] });

    expect(fs.existsSync(target())).toBe(true);
  });
});
