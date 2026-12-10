/**
 * Voice search through `expo-speech-recognition`. That module is not part of
 * Expo Go, so it is loaded lazily in development / store builds only; elsewhere
 * `voiceSupport()` says why and the mic button shows a friendly hint instead.
 */
import type { ExpoSpeechRecognitionModuleType } from 'expo-speech-recognition/build/ExpoSpeechRecognitionModule.types';
import { isExpoGoClient, lazyModule } from './native';

type SpeechModule = Pick<ExpoSpeechRecognitionModuleType, 'start' | 'stop' | 'requestPermissionsAsync' | 'isRecognitionAvailable' | 'addListener'>;

const mod = () =>
  lazyModule<SpeechModule>(
    'expo-speech-recognition',
    // eslint-disable-next-line @typescript-eslint/no-require-imports
    () => (require('expo-speech-recognition') as { ExpoSpeechRecognitionModule: SpeechModule }).ExpoSpeechRecognitionModule,
    { nativeOnly: true },
  );

export type VoiceSupport = { ok: true } | { ok: false; message: string };

export function voiceSupport(): VoiceSupport {
  const m = mod();
  if (!m) {
    return {
      ok: false,
      message: isExpoGoClient()
        ? 'Voice search needs the Sandos app build — type your craving for now.'
        : 'Voice search isn’t available on this device — type your craving instead.',
    };
  }
  try {
    return m.isRecognitionAvailable() ? { ok: true } : { ok: false, message: 'Speech recognition is turned off on this device.' };
  } catch {
    return { ok: false, message: 'Voice search isn’t available on this device.' };
  }
}

export interface VoiceHandlers {
  onPartial: (text: string) => void;
  onFinal: (text: string) => void;
  onEnd: () => void;
  onError: (message: string) => void;
}

/** Starts one listening session (Indian English or Tamil). Returns a stop function. */
export async function startVoiceSearch(locale: 'en' | 'ta', h: VoiceHandlers): Promise<() => void> {
  const m = mod();
  if (!m) {
    const support = voiceSupport();
    h.onError(support.ok ? 'Voice search isn’t available.' : support.message);
    return () => undefined;
  }
  try {
    const perm = await m.requestPermissionsAsync();
    if (!perm.granted) {
      h.onError('Allow microphone access to search by voice.');
      return () => undefined;
    }
    const subs = [
      m.addListener('result', (e) => {
        const text = e.results?.[0]?.transcript?.trim() ?? '';
        if (!text) return;
        if (e.isFinal) h.onFinal(text);
        else h.onPartial(text);
      }),
      m.addListener('error', () => h.onError('Didn’t catch that — try again.')),
      m.addListener('end', () => {
        subs.forEach((s) => s.remove());
        h.onEnd();
      }),
    ];
    m.start({ lang: locale === 'ta' ? 'ta-IN' : 'en-IN', interimResults: true, continuous: false, maxAlternatives: 1 });
    return () => {
      try {
        m.stop();
      } catch {
        /* already stopped */
      }
    };
  } catch {
    h.onError('Voice search isn’t available right now.');
    return () => undefined;
  }
}
