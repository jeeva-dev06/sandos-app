import { useLocalSearchParams } from 'expo-router';
import { useLiveStatus } from '@/store/live';
import { TrackerScreen } from '@/screens/TrackerScreen';

export default function TrackerRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const live = useLiveStatus((s) => s.connected);
  return <TrackerScreen orderId={Number(id)} live={live} />;
}
