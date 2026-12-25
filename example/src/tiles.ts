import { setTapHandler, updateTile } from 'react-native-qs-tiles';

// Imported by index.js, so that it also runs when a tap starts the app in the
// background. Close the app and tap the tile to try it.
setTapHandler('focus', async ({ state }) => {
  await setFocus(state === 'active');
});

export async function setFocus(isOn: boolean) {
  const now = new Date();
  const minutes = String(now.getMinutes()).padStart(2, '0');

  await updateTile('focus', {
    state: isOn ? 'active' : 'inactive',
    subtitle: isOn ? `Since ${now.getHours()}:${minutes}` : null,
  });
}
