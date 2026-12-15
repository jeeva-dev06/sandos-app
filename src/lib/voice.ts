/**
 * Voice search through `expo-speech-recognition`. That module is not part of
 * Expo Go, so it is loaded lazily in development / store builds only; elsewhere
 * `voiceSupport()` says why and the mic button shows a friendly hint instead.
 */
import type { ExpoSpeechRecognitionModuleType } from 'expo-speech-recognition/build/ExpoSpeechRecognitionModule.types';
import { isExpoGoClient, lazyModule } from './native';
import { tNow } from '@/i18n';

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
        ? tNow('voice.needsBuild')
        : tNow('voice.unavailableType'),
    };
  }
  try {
    return m.isRecognitionAvailable() ? { ok: true } : { ok: false, message: tNow('voice.off') };
  } catch {
    return { ok: false, message: tNow('voice.unavailable') };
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
    h.onError(support.ok ? tNow('voice.unavailableShort') : support.message);
    return () => undefined;
  }
  try {
    const perm = await m.requestPermissionsAsync();
    if (!perm.granted) {
      h.onError(tNow('voice.allowMic'));
      return () => undefined;
    }
    const subs = [
      m.addListener('result', (e) => {
        const text = e.results?.[0]?.transcript?.trim() ?? '';
        if (!text) return;
        if (e.isFinal) h.onFinal(text);
        else h.onPartial(text);
      }),
      m.addListener('error', () => h.onError(tNow('voice.didntCatch'))),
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
    h.onError(tNow('voice.unavailableNow'));
    return () => undefined;
  }
}
