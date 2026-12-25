import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import type { TileTapEvent, TileTapHandler } from '../types';

const mockNative = {
  getTile: jest.fn<(id: string) => Promise<unknown>>(),
  updateTile: jest.fn<(id: string, update: object) => Promise<void>>(),
  requestAddTile: jest.fn<(id: string) => Promise<string>>(),
  moveTaskToBack: jest.fn<() => void>(),
  onTileChange: jest.fn<(listener: (tile: unknown) => void) => object>(),
};

function load({ supported = true } = {}) {
  jest.resetModules();
  jest.doMock('../NativeQsTiles', () => ({
    __esModule: true,
    default: supported ? mockNative : null,
  }));

  const { AppRegistry } =
    require('react-native') as typeof import('react-native');
  const registerHeadlessTask = jest
    .spyOn(AppRegistry, 'registerHeadlessTask')
    .mockImplementation(() => {});
  const tiles = require('../index') as typeof import('../index');

  // Does what native does on a tap.
  const tap = (event: Partial<TileTapEvent> = {}) => {
    const [taskKey, provider] = registerHeadlessTask.mock.calls[0]!;
    expect(taskKey).toBe('QsTilesTap');
    return provider()({
      tileId: 'vpn',
      state: 'active',
      previousState: 'inactive',
      isLocked: false,
      ...event,
    });
  };

  return { tiles, tap, registerHeadlessTask };
}

beforeEach(() => {
  jest.restoreAllMocks();
  Object.values(mockNative).forEach((fn) => fn.mockReset());
  mockNative.updateTile.mockResolvedValue(undefined);
});

describe('tap handlers', () => {
  it('runs only the handler of the tapped tile, and waits for it', async () => {
    const { tiles, tap, registerHeadlessTask } = load();
    let finishVpn = () => {};
    const vpn = jest.fn(
      () => new Promise<void>((resolve) => (finishVpn = resolve))
    );
    const scan = jest.fn<TileTapHandler>();
    tiles.setTapHandler('vpn', vpn);
    tiles.setTapHandler('scan', scan);

    let ended = false;
    const task = tap({ tileId: 'vpn' }).then(() => (ended = true));
    await new Promise((resolve) => setImmediate(resolve));

    expect(registerHeadlessTask).toHaveBeenCalledTimes(1);
    expect(scan).not.toHaveBeenCalled();
    expect(vpn).toHaveBeenCalledWith({
      tileId: 'vpn',
      state: 'active',
      previousState: 'inactive',
      isLocked: false,
    });
    expect(ended).toBe(false);

    finishVpn();
    await task;
    expect(mockNative.updateTile).not.toHaveBeenCalled();
  });

  it('uses the latest handler when set twice', async () => {
    const { tiles, tap } = load();
    const first = jest.fn<TileTapHandler>();
    const second = jest.fn<TileTapHandler>();
    tiles.setTapHandler('vpn', first);
    tiles.setTapHandler('vpn', second);

    await tap();

    expect(first).not.toHaveBeenCalled();
    expect(second).toHaveBeenCalledTimes(1);
  });

  it.each([
    [
      'throws',
      () => {
        throw new Error('boom');
      },
    ],
    ['rejects', () => Promise.reject(new Error('boom'))],
  ])('reverts the toggle when the handler %s', async (_, handler) => {
    const consoleError = jest
      .spyOn(console, 'error')
      .mockImplementation(() => {});
    const { tiles, tap } = load();
    tiles.setTapHandler('vpn', handler);

    await tap();

    expect(consoleError).toHaveBeenCalledTimes(1);
    expect(mockNative.updateTile).toHaveBeenCalledWith('vpn', {
      state: 'inactive',
    });
  });

  it('leaves non-toggleable tiles alone when the handler fails', async () => {
    jest.spyOn(console, 'error').mockImplementation(() => {});
    const { tiles, tap } = load();
    tiles.setTapHandler('vpn', () => Promise.reject(new Error('boom')));

    await tap({ state: 'inactive', previousState: 'inactive' });

    expect(mockNative.updateTile).not.toHaveBeenCalled();
  });

  it('still ends the task when reverting fails', async () => {
    jest.spyOn(console, 'error').mockImplementation(() => {});
    mockNative.updateTile.mockRejectedValue(new Error('nope'));
    const { tiles, tap } = load();
    tiles.setTapHandler('vpn', () => Promise.reject(new Error('boom')));

    await expect(tap()).resolves.toBeUndefined();
  });

  it('warns when the tapped tile has no handler', async () => {
    const warn = jest.spyOn(console, 'warn').mockImplementation(() => {});
    const { tiles, tap } = load();
    tiles.setTapHandler('vpn', () => {});

    await tap({ tileId: 'scan' });

    expect(warn).toHaveBeenCalledWith(expect.stringContaining('"scan"'));
  });
});

describe('native calls', () => {
  it('passes arguments and results through', async () => {
    const { tiles } = load();
    const tile = { id: 'vpn', state: 'active' };
    mockNative.getTile.mockResolvedValue(tile);
    mockNative.requestAddTile.mockResolvedValue('already-added');

    await tiles.updateTile('vpn', { subtitle: null });
    tiles.moveTaskToBack();

    expect(mockNative.moveTaskToBack).toHaveBeenCalledTimes(1);
    expect(tiles.isSupported).toBe(true);
    expect(mockNative.updateTile).toHaveBeenCalledWith('vpn', {
      subtitle: null,
    });
    await expect(tiles.getTile('vpn')).resolves.toBe(tile);
    await expect(tiles.requestAddTile('vpn')).resolves.toBe('already-added');
  });

  it('forwards tile changes until removed', () => {
    const { tiles } = load();
    const subscription = { remove: jest.fn() };
    mockNative.onTileChange.mockReturnValue(subscription);
    const listener = jest.fn();

    expect(tiles.addTileListener(listener)).toBe(subscription);
    mockNative.onTileChange.mock.calls[0]![0]({ id: 'vpn' });

    expect(listener).toHaveBeenCalledWith({ id: 'vpn' });
  });
});

describe('without native support', () => {
  it('does nothing instead of throwing', async () => {
    const { tiles, registerHeadlessTask } = load({ supported: false });

    tiles.setTapHandler('vpn', () => {});
    tiles.addTileListener(() => {}).remove();
    tiles.moveTaskToBack();
    await tiles.updateTile('vpn', { state: 'active' });

    expect(tiles.isSupported).toBe(false);
    expect(registerHeadlessTask).not.toHaveBeenCalled();
    await expect(tiles.getTile('vpn')).resolves.toBeNull();
    await expect(tiles.requestAddTile('vpn')).resolves.toBe('unsupported');
  });
});
