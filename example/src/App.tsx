import { useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Linking,
  StyleSheet,
  Switch,
  Text,
  View,
} from 'react-native';
import {
  addTileListener,
  getTile,
  requestAddTile,
  type Tile,
} from 'react-native-qs-tiles';
import { setFocus } from './tiles';

export default function App() {
  const focus = useTile('focus');
  const scan = useTile('scan');
  const url = useLastUrl();

  return (
    <View style={styles.container}>
      <View style={styles.row}>
        <Text style={styles.label}>
          {focus?.label} {focus?.subtitle}
        </Text>
        <Switch
          value={focus?.state === 'active'}
          onValueChange={(isOn) => setFocus(isOn).catch(showError)}
        />
      </View>
      <AddButton tile={focus} />
      <AddButton tile={scan} />
      <Text>Opened with: {url ?? 'nothing'}</Text>
    </View>
  );
}

function AddButton({ tile }: { tile: Tile | null }) {
  if (!tile) {
    return null;
  }

  return (
    <Button
      title={
        tile.isAdded
          ? `"${tile.label}" is in your panel`
          : `Add "${tile.label}" to your panel`
      }
      disabled={tile.isAdded}
      onPress={() =>
        requestAddTile(tile.id)
          .then((result) => Alert.alert('Result', result))
          .catch(showError)
      }
    />
  );
}

function useTile(tileId: string) {
  const [tile, setTile] = useState<Tile | null>(null);

  useEffect(() => {
    getTile(tileId).then(setTile).catch(showError);

    const subscription = addTileListener((changed) => {
      if (changed.id === tileId) {
        setTile(changed);
      }
    });
    return () => subscription.remove();
  }, [tileId]);

  return tile;
}

function useLastUrl() {
  const [url, setUrl] = useState<string | null>(null);

  useEffect(() => {
    Linking.getInitialURL()
      .then((initialUrl) => setUrl(initialUrl ?? null))
      .catch(showError);

    const subscription = Linking.addEventListener('url', (event) =>
      setUrl(event.url)
    );
    return () => subscription.remove();
  }, []);

  return url;
}

function showError(error: Error) {
  Alert.alert('Error', error.message);
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    justifyContent: 'center',
    gap: 16,
    padding: 24,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  label: {
    fontSize: 18,
  },
});
