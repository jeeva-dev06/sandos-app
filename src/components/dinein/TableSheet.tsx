import { useEffect, useRef, useState, type ComponentType } from 'react';
import { StyleSheet, View } from 'react-native';
import { Camera, Hash, QrCode } from 'lucide-react-native';
import { normaliseTable, parseTableQr } from '@/domain/table';
import { haptics } from '@/lib/haptics';
import { lazyModule } from '@/lib/native';
import { usePrefs } from '@/store/prefs';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Sheet, TextField, Txt } from '@/components/ui';

type CameraViewProps = {
  style?: object;
  facing?: 'back' | 'front';
  barcodeScannerSettings?: { barcodeTypes: string[] };
  onBarcodeScanned?: (e: { data: string }) => void;
  testID?: string;
};
type CameraModule = {
  CameraView: ComponentType<CameraViewProps>;
  requestCameraPermissionsAsync: () => Promise<{ granted: boolean }>;
};

// eslint-disable-next-line @typescript-eslint/no-require-imports
const cameraModule = () => lazyModule<CameraModule>('expo-camera', () => require('expo-camera') as CameraModule);

type Mode = 'idle' | 'scanning' | 'denied' | 'unavailable';

/**
 * Dine-in entry: scan the table QR, or type the table number (always
 * available — the fallback for Expo Go, simulators and denied cameras).
 */
export function TableSheet({
  visible,
  onClose,
  storeCode,
  onConfirmed,
}: {
  visible: boolean;
  onClose: () => void;
  storeCode: string | null;
  onConfirmed: (table: string) => void;
}) {
  const c = useColors();
  const current = usePrefs((s) => s.tableNumber);
  const [mode, setMode] = useState<Mode>('idle');
  const [typed, setTyped] = useState(current ?? '');
  const [error, setError] = useState<string | null>(null);
  const handled = useRef(false);
  const cam = cameraModule();

  useEffect(() => {
    if (!visible) {
      setMode('idle');
      setError(null);
      handled.current = false;
    } else setTyped(current ?? '');
  }, [visible, current]);

  const confirm = (table: string) => {
    haptics.success();
    onConfirmed(table);
    toast(`Table ${table} — order from your seat`, 'success');
  };

  const startScan = async () => {
    if (!cam) {
      setMode('unavailable');
      return;
    }
    try {
      const perm = await cam.requestCameraPermissionsAsync();
      handled.current = false;
      setMode(perm.granted ? 'scanning' : 'denied');
    } catch {
      setMode('unavailable');
    }
  };

  const onScanned = ({ data }: { data: string }) => {
    if (handled.current) return;
    const res = parseTableQr(data, storeCode);
    if (res.ok) {
      handled.current = true;
      setMode('idle');
      confirm(res.table);
    } else {
      setError(res.reason);
    }
  };

  const submitTyped = () => {
    const t = normaliseTable(typed);
    if (!t) {
      haptics.warn();
      setError('Enter the number printed on your table, e.g. 12');
      return;
    }
    confirm(t);
  };

  const Cam = cam?.CameraView;

  return (
    <Sheet visible={visible} onClose={onClose} title="Dine-In" subtitle="₹0 delivery & packaging — served at your table" testID="table-sheet">
      {mode === 'scanning' && Cam ? (
        <View style={[styles.camera, { borderColor: c.accent }]}>
          <Cam
            testID="camera-view"
            style={StyleSheet.absoluteFill}
            facing="back"
            barcodeScannerSettings={{ barcodeTypes: ['qr'] }}
            onBarcodeScanned={onScanned}
          />
          <View pointerEvents="none" style={[styles.reticle, { borderColor: '#FFFFFF' }]} />
        </View>
      ) : (
        <Button
          testID="scan-table"
          label="Scan Table QR"
          variant="secondary"
          icon={<QrCode size={18} color={c.accent} />}
          onPress={() => void startScan()}
        />
      )}
      {mode === 'denied' ? (
        <View style={styles.note}>
          <Camera size={14} color={c.amber} />
          <Txt variant="caption" tone="amber" style={{ flex: 1 }}>
            Camera access is off — enter the table number below instead.
          </Txt>
        </View>
      ) : null}
      {mode === 'unavailable' ? (
        <Txt variant="caption" tone="muted" testID="scan-unavailable">
          Scanning isn’t available here — type the table number printed on your table.
        </Txt>
      ) : null}
      <TextField
        testID="table-input"
        label="Or enter table #"
        prefix={<Hash size={16} color={c.inkMuted} />}
        value={typed}
        onChangeText={(v) => {
          setTyped(v);
          setError(null);
        }}
        autoCapitalize="characters"
        keyboardType="default"
        maxLength={8}
        returnKeyType="done"
        onSubmitEditing={submitTyped}
        error={error}
      />
      <Button testID="table-confirm" label="Order to this table" onPress={submitTyped} />
    </Sheet>
  );
}

const styles = StyleSheet.create({
  camera: { height: 220, borderRadius: radius.lg, overflow: 'hidden', borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  reticle: { width: 150, height: 150, borderWidth: 2, borderRadius: radius.md, opacity: 0.85 },
  note: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
});
