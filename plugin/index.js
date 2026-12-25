const { createRunOncePlugin } = require('expo/config-plugins');
const pkg = require('../package.json');
const { withAndroidTiles } = require('./android');
const { withIosControls } = require('./ios');
const { parseOptions } = require('./options');

/**
 * Expo config plugin. See "Expo" in the README for the options.
 *
 * @type {import('expo/config-plugins').ConfigPlugin<import('./options').Options>}
 */
const withQsTiles = (config, props) => {
  const options = parseOptions(props);

  config = withAndroidTiles(config, options);
  config = withIosControls(config, options);
  return config;
};

module.exports = createRunOncePlugin(withQsTiles, pkg.name, pkg.version);
