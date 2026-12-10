import type * as PickerNS from 'expo-image-picker';
import type { LocalPhoto } from '@/api/endpoints';
import { lazyModule } from './native';

type PickerModule = typeof PickerNS;

const mod = () =>
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  lazyModule<PickerModule>('expo-image-picker', () => require('expo-image-picker') as PickerModule);

export type PhotoSource = 'camera' | 'library';
export type PhotoResult = { ok: true; photo: LocalPhoto } | { ok: false; cancelled: boolean; message?: string };

/** One compressed photo (JPEG ~0.6, no EXIF location). Never throws. */
export async function pickPhoto(source: PhotoSource): Promise<PhotoResult> {
  const P = mod();
  if (!P) return { ok: false, cancelled: false, message: 'Photos aren’t available in this build.' };
  try {
    const perm = source === 'camera' ? await P.requestCameraPermissionsAsync() : await P.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      return { ok: false, cancelled: false, message: source === 'camera' ? 'Allow camera access to take a photo.' : 'Allow photo access to attach a picture.' };
    }
    const opts: PickerNS.ImagePickerOptions = { mediaTypes: ['images'], quality: 0.6, exif: false, allowsEditing: false };
    const res = source === 'camera' ? await P.launchCameraAsync(opts) : await P.launchImageLibraryAsync(opts);
    const asset = res.canceled ? null : res.assets?.[0];
    if (!asset) return { ok: false, cancelled: true };
    return { ok: true, photo: { uri: asset.uri, mimeType: asset.mimeType ?? 'image/jpeg', fileName: asset.fileName ?? null } };
  } catch {
    return { ok: false, cancelled: false, message: 'Couldn’t open the camera or gallery.' };
  }
}
