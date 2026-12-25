#!/bin/sh
# Creates an Expo app that uses this package the way users do: packed, installed
# from the tarball, and set up by the config plugin.
#
# Usage: scripts/create-expo-app.sh <new directory> <android|ios>
set -eu

if [ $# -ne 2 ]; then
  echo "Usage: $0 <new directory> <android|ios>" >&2
  exit 1
fi

root=$(cd "$(dirname "$0")/.." && pwd)
app=$1
platform=$2

(cd "$root" && yarn prepare)
npx --yes create-expo-app@latest "$app" --template blank --no-install
cd "$app"
npm pack "$root" --ignore-scripts
npm install ./react-native-qs-tiles-*.tgz @bacons/apple-targets
cp "$root"/example/android/app/src/main/res/drawable/ic_tile_*.xml assets/

node - <<'EOF'
const fs = require('node:fs');
const { expo } = JSON.parse(fs.readFileSync('app.json', 'utf8'));

expo.name = 'QsTilesExpo';
expo.scheme = 'qstilesexpo';
expo.android = { ...expo.android, package: 'com.example.qstilesexpo' };
expo.ios = { ...expo.ios, bundleIdentifier: 'com.example.qstilesexpo' };
expo.plugins = [
  [
    'react-native-qs-tiles',
    {
      tiles: [
        {
          id: 'focus',
          label: 'Focus',
          icon: './assets/ic_tile_focus.xml',
          toggleable: true,
        },
        {
          id: 'scan',
          label: 'Scan',
          icon: './assets/ic_tile_scan.xml',
          openUrl: 'qstilesexpo://scan',
          appendTimestamp: true,
          ios: { systemImage: 'qrcode.viewfinder' },
        },
      ],
      openAppOnLongPress: true,
    },
  ],
];
fs.writeFileSync('app.json', JSON.stringify({ expo }, null, 2));
EOF

npx expo prebuild --platform "$platform"
