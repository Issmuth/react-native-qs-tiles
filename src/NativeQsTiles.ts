import {
  TurboModuleRegistry,
  type CodegenTypes,
  type TurboModule,
} from 'react-native';

type NativeTile = {
  id: string;
  state: string;
  label: string;
  subtitle: string | null;
  activeUntil: number | null;
  isAdded: boolean;
};

export interface Spec extends TurboModule {
  getTile(tileId: string): Promise<NativeTile>;
  updateTile(tileId: string, update: CodegenTypes.UnsafeObject): Promise<void>;
  requestAddTile(tileId: string): Promise<string>;
  moveTaskToBack(): void;
  readonly onTileChange: CodegenTypes.EventEmitter<NativeTile>;
}

// Null on platforms without Quick Settings, such as iOS.
export default TurboModuleRegistry.get<Spec>('QsTiles');
