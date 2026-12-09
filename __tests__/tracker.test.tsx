import { act, fireEvent, screen } from '@testing-library/react-native';
import { queryKeys } from '@/api/queryClient';
import { applyStatus, canSelfCancel, currentStepIndex, trackerSteps } from '@/domain/tracker';
import { applyLiveEvent } from '@/hooks/useLiveOrders';
import { useSession } from '@/store/session';
import { TrackerScreen, TrackerView } from '@/screens/TrackerScreen';
import { catalog, makeOrder, store } from './helpers/fixtures';
import { installFetch, type Route } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const noop = () => undefined;

/** Answers browse endpoints; `orders` handles everything under /orders. */
const withBrowse =
  (orders: Route): Route =>
  (url, init) => {
    if (url.includes('/api/v1/app/stores')) return { body: { stores: [store] } };
    if (url.includes('/api/v1/app/catalog')) return { body: catalog };
    return orders(url, init);
  };
const view = (order: ReturnType<typeof makeOrder>) => (
  <TrackerView order={order} live onCancel={noop} onRate={noop} onReceipt={noop} onReorder={noop} />
);

beforeEach(() => {
  useSession.setState({ status: 'authenticated', customer: { phone: '9876543210', loyaltyPoints: 0, totalOrders: 1 } });
});

describe('tracker steps', () => {
  test('DELIVERY and SELF_PICKUP have distinct flows', () => {
    expect(trackerSteps('DELIVERY').map((s) => s.label)).toEqual(['Placed', 'Preparing', 'Ready', 'Out for Delivery', 'Delivered']);
    expect(trackerSteps('SELF_PICKUP').map((s) => s.label)).toEqual(['Placed', 'Preparing', 'Ready for Pickup', 'Picked Up']);
    expect(currentStepIndex({ status: 'OUT_FOR_DELIVERY', fulfillmentType: 'DELIVERY' })).toBe(3);
    expect(currentStepIndex({ status: 'CANCELLED', fulfillmentType: 'DELIVERY' })).toBe(-1);
  });

  test('live status never moves backwards, but can always cancel', () => {
    const o = makeOrder({ status: 'READY' });
    expect(applyStatus(o, 'PREPARING').status).toBe('READY');
    expect(applyStatus(o, 'OUT_FOR_DELIVERY').status).toBe('OUT_FOR_DELIVERY');
    expect(applyStatus(o, 'CANCELLED').status).toBe('CANCELLED');
    expect(canSelfCancel({ status: 'NEW' })).toBe(true);
    expect(canSelfCancel({ status: 'PREPARING' })).toBe(false);
  });
});

describe('TrackerView', () => {
  test('Cancel button is visible ONLY while status is NEW', async () => {
    const { rerender } = await renderWithProviders(view(makeOrder({ status: 'NEW' })));
    expect(screen.getByTestId('cancel-order')).toBeTruthy();
    expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Placed');
    for (const status of ['PREPARING', 'READY', 'OUT_FOR_DELIVERY', 'COMPLETED'] as const) {
      await rerender(view(makeOrder({ status })));
      expect(screen.queryByTestId('cancel-order')).toBeNull();
    }
  });

  test('CANCELLED orders show the cancelled banner and no timeline', async () => {
    await renderWithProviders(view(makeOrder({ status: 'CANCELLED' })));
    expect(screen.getByTestId('cancelled-banner')).toBeTruthy();
    expect(screen.getByText('Order cancelled')).toBeTruthy();
    expect(screen.queryByTestId('timeline')).toBeNull();
    expect(screen.queryByTestId('cancel-order')).toBeNull();
  });

  test('self-pickup shows the prominent #S-001 counter card', async () => {
    await renderWithProviders(view(makeOrder({ fulfillmentType: 'SELF_PICKUP', status: 'READY' })));
    expect(screen.getByTestId('pickup-token')).toBeTruthy();
    expect(screen.getByText('#S-001')).toBeTruthy();
    expect(screen.getByText('Your order is ready — collect it now')).toBeTruthy();
    expect(screen.getByTestId('step-READY')).toBeTruthy();
    expect(screen.queryByTestId('step-OUT_FOR_DELIVERY')).toBeNull();
  });

  test('rate CTA appears only for completed, unrated orders', async () => {
    const { rerender } = await renderWithProviders(view(makeOrder({ status: 'COMPLETED' })));
    expect(screen.getByTestId('rate-order')).toBeTruthy();
    await rerender(view(makeOrder({ status: 'COMPLETED', hasReview: true })));
    expect(screen.queryByTestId('rate-order')).toBeNull();
  });
});

describe('TrackerScreen live updates', () => {
  test('a STATUS_UPDATED WebSocket event moves the tracker and hides Cancel', async () => {
    installFetch(withBrowse(() => ({ body: { order: makeOrder({ status: 'NEW' }) } })));
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.order(9001), makeOrder({ status: 'NEW' }));
    await renderWithProviders(<TrackerScreen orderId={9001} live />, client);
    expect(screen.getByTestId('cancel-order')).toBeTruthy();

    await act(async () => {
      applyLiveEvent(client, { type: 'STATUS_UPDATED', event: 'STATUS_UPDATED', orderId: 9001, status: 'PREPARING', paymentStatus: 'UNPAID' });
    });
    expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Preparing');
    expect(screen.queryByTestId('cancel-order')).toBeNull();

    await act(async () => {
      applyLiveEvent(client, { type: 'ORDER_CANCELLED', event: 'ORDER_CANCELLED', orderId: 9001, status: 'CANCELLED', paymentStatus: 'UNPAID', reason: 'Kitchen closed' });
    });
    expect(screen.getByTestId('cancelled-banner')).toBeTruthy();
  });

  test('self-cancel confirms in a sheet and calls /cancel', async () => {
    const fetchMock = installFetch(
      withBrowse((url, init) =>
        url.endsWith('/orders/9001/cancel') && init.method === 'POST'
          ? { body: { order: makeOrder({ status: 'CANCELLED' }) } }
          : { body: { order: makeOrder({ status: 'NEW' }) } },
      ),
    );
    const { setTokens } = jest.requireActual('@/auth/tokenStorage') as typeof import('@/auth/tokenStorage');
    await setTokens('acc', 'ref');
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.order(9001), makeOrder({ status: 'NEW' }));
    await renderWithProviders(<TrackerScreen orderId={9001} live />, client);

    await fireEvent.press(screen.getByTestId('cancel-order'));
    expect(screen.getByTestId('cancel-sheet')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('confirm-cancel'));
    expect(await screen.findByTestId('cancelled-banner')).toBeTruthy();
    expect(fetchMock.mock.calls.some(([u]) => String(u).endsWith('/api/v1/app/orders/9001/cancel'))).toBe(true);
  });
});
