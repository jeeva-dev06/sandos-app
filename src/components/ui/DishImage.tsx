import { View, type StyleProp, type ViewStyle } from 'react-native';
import { Image } from 'expo-image';
import { UtensilsCrossed } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { radius as radii } from '@/theme/tokens';

export function DishImage({
  uri,
  size,
  radius = radii.lg,
  dimmed,
  style,
}: {
  uri?: string | null;
  size: number;
  radius?: number;
  dimmed?: boolean;
  style?: StyleProp<ViewStyle>;
}) {
  const c = useColors();
  return (
    <View
      style={[
        { width: size, height: size, borderRadius: radius, overflow: 'hidden', backgroundColor: c.accentTint },
        { alignItems: 'center', justifyContent: 'center', opacity: dimmed ? 0.45 : 1 },
        style,
      ]}
    >
      {uri ? (
        <Image
          source={{ uri }}
          style={{ width: size, height: size }}
          contentFit="cover"
          transition={180}
          cachePolicy="memory-disk"
          recyclingKey={uri}
        />
      ) : (
        <UtensilsCrossed size={size * 0.3} color={c.accent} strokeWidth={1.6} />
      )}
    </View>
  );
}
