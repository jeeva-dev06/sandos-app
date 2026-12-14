import { useState } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { Image } from 'expo-image';
import { UtensilsCrossed } from 'lucide-react-native';
import { useServerConfig } from '@/config/serverUrl';
import { resolveMediaUrl } from '@/lib/media';
import { useColors } from '@/theme/ThemeProvider';
import { radius as radii } from '@/theme/tokens';

/**
 * Every dish photo in the app renders through here: server-relative upload
 * paths are resolved against the active server, and a missing or broken photo
 * falls back to the warm placeholder frame (never a blank box).
 */
export function DishImage({
  uri,
  size,
  radius = radii.lg,
  dimmed,
  style,
  testID,
  aspect,
}: {
  uri?: string | null;
  size: number;
  /** Full-width card media at this width/height ratio (16/10 on v3.2 dish cards) instead of a square. */
  aspect?: number;
  radius?: number;
  dimmed?: boolean;
  style?: StyleProp<ViewStyle>;
  testID?: string;
}) {
  const c = useColors();
  const baseUrl = useServerConfig((s) => s.baseUrl);
  const resolved = resolveMediaUrl(uri, baseUrl);
  const [failed, setFailed] = useState<string | null>(null);
  const show = resolved !== null && failed !== resolved;
  return (
    <View
      testID={testID}
      style={[
        aspect
          ? { width: '100%', aspectRatio: aspect, borderRadius: radius, overflow: 'hidden', backgroundColor: c.accentTint }
          : { width: size, height: size, borderRadius: radius, overflow: 'hidden', backgroundColor: c.accentTint },
        { alignItems: 'center', justifyContent: 'center', opacity: dimmed ? 0.45 : 1 },
        { borderWidth: show ? 0 : 1, borderColor: c.hairline },
        style,
      ]}
    >
      {show ? (
        <Image
          testID={testID ? `${testID}-img` : undefined}
          source={{ uri: resolved }}
          style={aspect ? { width: '100%', height: '100%' } : { width: size, height: size }}
          contentFit="cover"
          transition={180}
          cachePolicy="memory-disk"
          recyclingKey={resolved}
          onError={() => setFailed(resolved)}
          accessibilityIgnoresInvertColors
        />
      ) : (
        <UtensilsCrossed size={size * 0.3} color={c.accent} strokeWidth={1.6} />
      )}
    </View>
  );
}
