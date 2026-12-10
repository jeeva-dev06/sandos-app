import {
  CATALOG_API_VERSION,
  DELIVERY_PRESETS,
  DIETARY_TAGS,
  Endpoints,
  GROUP_EDIT_KEY_HEADER,
  PUSH_PAYLOAD_VERSION,
  QUOTE_API_VERSION,
  WS_EVENTS,
  groupWsPath,
  isWsGroupFrame,
  trackPagePath,
  type CustomerOrder,
  type FlashDrop,
  type GroupCart,
  type SavedCreation,
} from '@/api/types';
import { buildBillRows, totalSavings } from '@/domain/quote';
import {
  DEFAULT_EXTRAS,
  MAX_DIPS,
  PRESET_LABEL,
  amountPayable,
  benefitLine,
  buildOrderExtras,
  buildQuoteExtras,
  dineInFees,
  extrasProblems,
  toggleDip,
  togglePreset,
} from '@/domain/checkoutExtras';
import { activeFlashDropId } from '@/store/cart';
import { creationName, modifiersFromOptionIds, resolveCreation } from '@/domain/creations';
import { daypartForHour, kitchenState, preorderSlot, resolveDaypart, shortcutCategoryId } from '@/domain/daypart';
import { flashCountdown, flashPreviewPrice, flashRoom, liveDrops } from '@/domain/flash';
import {
  budgetFraction,
  canCheckoutGroup,
  checkBudget,
  groupItemsFromCart,
  groupTotals,
  groupTotalsError,
  normaliseGroupCode,
  participantFor,
  removableLineIds,
  splitShareMessage,
} from '@/domain/group';
import { progressContent } from '@/domain/liveProgress';
import { pushHref, safeRoute } from '@/domain/notifications';
import {
  addonCandidates,
  addonLines,
  chatOpen,
  cleanChat,
  delayApologyFor,
  graceLabel,
  graceSecondsLeft,
  shareTrackUrl,
  showArrivalSignal,
  showDoorstepPhoto,
  showSealBadge,
  supportOpen,
  supportTargets,
  ticketLine,
} from '@/domain/orderExtras';
import { isValidGstin, macroLine, matchesDietFilters, passportConflicts, portionLine, spiceDefaultOption } from '@/domain/passport';
import { normaliseTable, parseTableQr } from '@/domain/table';
import { canOrderSecret, ordersToUnlock, streakFromMe, streakView, tierFraction, tierProgressFromMe } from '@/domain/tiers';
import { WALLET_LABEL, signedRupees, sortWallet } from '@/domain/wallet';
import { localDescription, localName, translate } from '@/i18n';
import { dishFeedbackBody } from '@/components/tracker/RatingSheet';
import { riderLine } from '@/components/tracker/Flagship';
import { zoneLine } from '@/components/address/AddressTools';
import { invoicePdfPath } from '@/lib/invoice';
import { catalog, fries, makeItem, makeLine, makeOrder, paneer, quote } from './helpers/fixtures';

/** 10:00 IST on 10 Dec 2026. */
const T0 = new Date('2026-12-10T04:30:00Z');
const plus = (s: number) => new Date(T0.getTime() + s * 1000);

describe('v4.0 contract paths & opt-in flags (backend 11429a2)', () => {
  test('every v4 route matches routers/customer_app.py and routers/group_carts.py', () => {
    expect(Endpoints.flashDrops).toBe('/api/v1/app/flash-drops');
    expect(Endpoints.savedCreations).toBe('/api/v1/app/saved-creations');
    expect(Endpoints.savedCreation(4)).toBe('/api/v1/app/saved-creations/4');
    expect(Endpoints.customerPhoto).toBe('/api/v1/app/uploads/customer-photo');
    expect(Endpoints.wallet).toBe('/api/v1/app/wallet');
    expect(Endpoints.plans).toBe('/api/v1/app/plans');
    expect(Endpoints.activateSubscription).toBe('/api/v1/app/subscriptions/activate');
    expect(Endpoints.mySubscriptions).toBe('/api/v1/app/subscriptions/me');
    expect(Endpoints.invoicePdf(7)).toBe('/api/v1/app/orders/7/invoice.pdf');
    expect(invoicePdfPath(7, true)).toBe('/api/v1/app/orders/7/invoice.pdf?gift_receipt=true');
    expect(invoicePdfPath(7)).toBe('/api/v1/app/orders/7/invoice.pdf');
    expect(Endpoints.orderAddon(7)).toBe('/api/v1/app/orders/7/addon');
    expect(Endpoints.arrivalSignal(7)).toBe('/api/v1/app/orders/7/arrival-signal');
    expect(Endpoints.orderMessages(7)).toBe('/api/v1/app/orders/7/messages');
    expect(Endpoints.orderSupport(7)).toBe('/api/v1/app/orders/7/support');
    expect(Endpoints.mySupport).toBe('/api/v1/app/support');
    expect(Endpoints.groupCarts).toBe('/api/v1/app/group-carts');
    expect(Endpoints.groupCart('SND-7K2QXM')).toBe('/api/v1/app/group-carts/SND-7K2QXM');
    expect(Endpoints.groupItems('SND-7K2QXM')).toBe('/api/v1/app/group-carts/SND-7K2QXM/items');
    expect(Endpoints.groupItem('SND-7K2QXM', 12)).toBe('/api/v1/app/group-carts/SND-7K2QXM/items/12');
    expect(Endpoints.groupCheckout('SND-7K2QXM')).toBe('/api/v1/app/group-carts/SND-7K2QXM/checkout');
    expect(Endpoints.publicTrack('tok')).toBe('/api/v1/public/track/tok');
    expect(groupWsPath('SND-7K2QXM')).toBe('/ws/group/SND-7K2QXM');
    expect(trackPagePath('abc_DEF-123')).toBe('/track/abc_DEF-123');
    expect(GROUP_EDIT_KEY_HEADER).toBe('X-Edit-Key');
  });

  test('opt-in versions: catalog ?apiVersion=4, quote apiVersion 4, push payload v2', () => {
    expect(CATALOG_API_VERSION).toBe(4);
    expect(QUOTE_API_VERSION).toBe(4);
    expect(PUSH_PAYLOAD_VERSION).toBe(2);
  });

  test('server enums match schemas/app.py', () => {
    expect([...DIETARY_TAGS].sort()).toEqual(
      ['DAIRY_FREE', 'EGGLESS', 'GLUTEN_FREE', 'HIGH_PROTEIN', 'JAIN', 'LOW_CARB', 'NUT_FREE', 'VEGAN', 'VEG_ONLY'].sort(),
    );
    expect(DELIVERY_PRESETS).toEqual(['LEAVE_AT_SECURITY', 'LEAVE_AT_DOOR', 'NO_BELL', 'CALL_ON_ARRIVAL', 'HAND_TO_ME', 'PET_AT_HOME']);
    expect(WS_EVENTS).toEqual(
      expect.arrayContaining([
        'NEW_ORDER',
        'STATUS_UPDATED',
        'ORDER_PAID',
        'ORDER_CANCELLED',
        'ORDER_UPDATED',
        'ORDER_ADDON',
        'ORDER_MESSAGE',
        'PICKUP_ARRIVAL_SIGNAL',
        'RIDER_LOCATION',
      ]),
    );
  });

  test('group socket frames: READY / GROUP_CART_UPDATED / PONG', () => {
    expect(isWsGroupFrame({ type: 'GROUP_CART_UPDATED', event: 'GROUP_CART_UPDATED', code: 'SND-7K2QXM', version: 3, status: 'OPEN' })).toBe(true);
    expect(isWsGroupFrame({ type: 'READY', event: 'READY', code: 'SND-7K2QXM' })).toBe(true);
    expect(isWsGroupFrame({ type: 'PONG' })).toBe(true);
    expect(isWsGroupFrame({ type: 'NEW_ORDER' })).toBe(false);
    expect(isWsGroupFrame('nope')).toBe(false);
  });
});

describe('#1 daypart hero & #2 closed kitchen', () => {
  test.each([
    [5, 'MORNING'],
    [10, 'MORNING'],
    [11, 'LUNCH'],
    [15, 'LUNCH'],
    [16, 'EVENING'],
    [21, 'EVENING'],
    [22, 'LATE_NIGHT'],
    [1, 'LATE_NIGHT'],
  ] as const)('IST hour %i → %s (services/catalog daypart_for_hour)', (h, part) => expect(daypartForHour(h)).toBe(part));

  test('server daypartContext wins over the clock', () => {
    expect(
      resolveDaypart(
        {
          currentDaypart: 'EVENING',
          greeting: ' Snack o’clock ',
          subtitle: 'Fries, shakes and wraps',
          isStoreOpen: true,
          nextOpenTimeIst: null,
          openingHourIst: 10,
          closingHourIst: 23,
        },
        9,
      ),
    ).toEqual({ daypart: 'EVENING', greeting: 'Snack o’clock', subtitle: 'Fries, shakes and wraps' });
    expect(resolveDaypart(null, 9)).toEqual({ daypart: 'MORNING', greeting: null, subtitle: null });
  });

  test('shortcut picks a category whose name fits the daypart', () => {
    const cats = [
      { id: 1, name: 'Sandos' },
      { id: 2, name: 'Fries & Sides' },
    ];
    expect(shortcutCategoryId('EVENING', cats)).toBe(2);
    expect(shortcutCategoryId('EVENING', [{ id: 1, name: 'Sandos' }])).toBeNull();
  });

  test('kitchen state: closed with opening time (daypartContext), paused, open', () => {
    const ctx = {
      currentDaypart: 'LATE_NIGHT' as const,
      greeting: 'Late night',
      subtitle: 'Opens at 11 AM',
      isStoreOpen: false,
      nextOpenTimeIst: '2026-12-11T11:00:00+05:30',
      openingHourIst: 11,
      closingHourIst: 23,
    };
    expect(kitchenState({ daypartContext: ctx }, { isAcceptingOnlineOrders: true })).toMatchObject({ kind: 'closed', opensAtLabel: '11 AM' });
    expect(kitchenState({}, { isAcceptingOnlineOrders: false })).toEqual({ kind: 'paused' });
    expect(kitchenState(undefined, { isAcceptingOnlineOrders: true })).toEqual({ kind: 'open' });
  });

  test('pre-order slot is 15 min after opening, rounded up to the quarter hour', () => {
    const opens = new Date('2026-12-11T05:30:00Z'); // 11:00 IST
    expect(preorderSlot(opens, T0)).toBe('2026-12-11T11:15:00+05:30');
  });
});

describe('#4 flash drops (flash_drop_to_dict)', () => {
  const drop = (over: Partial<FlashDrop>): FlashDrop => ({
    id: 1,
    menuItemId: 201,
    title: 'Fries Frenzy',
    discountPercent: 50,
    totalQty: 20,
    remainingQty: 5,
    startsAtIst: '2026-12-10T09:45:00+05:30',
    expiresAtIst: '2026-12-10T10:34:12+05:30',
    secondsLeft: 2052,
    isActive: true,
    isLive: true,
    createdBy: 'owner',
    itemName: 'Masala Fries',
    imageUrl: null,
    ...over,
  });

  test('countdown off expiresAtIst; live filtering (isLive + stock + time), soonest first', () => {
    expect(flashCountdown(drop({}), T0)).toBe('34:12');
    const list = liveDrops(
      [
        drop({ id: 1 }),
        drop({ id: 2, expiresAtIst: '2026-12-10T10:05:00+05:30' }),
        drop({ id: 3, remainingQty: 0 }),
        drop({ id: 4, expiresAtIst: '2026-12-10T09:00:00+05:30' }),
        drop({ id: 5, isLive: false }),
      ],
      T0,
    );
    expect(list.map((d) => d.id)).toEqual([2, 1]);
  });

  test('preview price is price × (1 − pct/100) to the paisa; room capped by remainingQty', () => {
    expect(flashPreviewPrice(99, drop({}))).toBe(49.5);
    expect(flashPreviewPrice(279, drop({ discountPercent: 15 }))).toBe(237.15);
    expect(flashRoom({ remainingQty: 3 }, 1)).toBe(2);
    expect(flashRoom({ remainingQty: 3 }, 5)).toBe(0);
  });

  test('flashDropId only rides while the drop’s dish is in the cart', () => {
    const line = { menuItemId: 201, isCombo: false };
    expect(activeFlashDropId({ id: 9, menuItemId: 201 }, [line])).toBe(9);
    expect(activeFlashDropId({ id: 9, menuItemId: 201 }, [{ menuItemId: 101, isCombo: false }])).toBeNull();
    expect(activeFlashDropId(null, [line])).toBeNull();
  });
});

describe('#5 My Usual (creation_to_dict)', () => {
  const creation = (over: Partial<SavedCreation>): SavedCreation => ({
    id: 9,
    label: 'My Paneer',
    storeId: 1,
    menuItemId: paneer.id,
    optionIds: [12, 21],
    itemTag: ' For Me ',
    itemName: paneer.name,
    price: 219,
    imageUrl: null,
    isAvailable: true,
    createdAtIst: '2026-12-01T10:00:00+05:30',
    ...over,
  });
  const byId = new Map(catalog.items.map((i) => [i.id, i]));

  test('resolves saved options to cart modifiers, dropping vanished ids', () => {
    expect(modifiersFromOptionIds(paneer, [12, 21, 999])).toEqual([
      { groupId: 1, optionId: 12 },
      { groupId: 2, optionId: 21 },
    ]);
    expect(resolveCreation(creation({}), byId)).toMatchObject({ ok: true, tag: 'For Me' });
  });

  test('a missing dish or broken required choice falls back to the sheet; label ≤ 120', () => {
    expect(resolveCreation(creation({ menuItemId: 999 }), byId)).toMatchObject({ ok: false, reason: 'missing' });
    expect(resolveCreation(creation({ optionIds: [21] }), byId)).toMatchObject({ ok: false, reason: 'needs-choice' });
    expect(creationName(paneer, ['Multigrain'])).toBe('Paneer Tikka Sando · Multigrain');
    expect(creationName(paneer, ['x'.repeat(200)]).length).toBe(120);
  });
});

describe('#6 dietary passport & dish facts (item v4 keys)', () => {
  test('conflicts match free-text allergens and veg-only rules', () => {
    expect(passportConflicts({ allergens: ['Egg', 'Peanuts'], isVeg: true }, ['EGGLESS'])).toEqual(['egg']);
    expect(passportConflicts({ allergens: ['Gluten', 'Dairy'], isVeg: true }, ['GLUTEN_FREE', 'DAIRY_FREE'])).toEqual(['gluten', 'dairy']);
    expect(passportConflicts({ allergens: [], isVeg: false }, ['VEG_ONLY'])).toEqual(['meat']);
    expect(passportConflicts({ allergens: ['Dairy'], isVeg: true }, ['NUT_FREE'])).toEqual([]);
  });

  test('diet chips filter by every selected tag', () => {
    expect(matchesDietFilters({ dietaryTags: ['EGGLESS', 'HIGH_PROTEIN'] }, ['EGGLESS'])).toBe(true);
    expect(matchesDietFilters({ dietaryTags: ['EGGLESS'] }, ['EGGLESS', 'JAIN'])).toBe(false);
    expect(matchesDietFilters({}, [])).toBe(true);
  });

  test('caloriesKcal/proteinG, portionInfo text, GSTIN check, default spice', () => {
    expect(macroLine({ caloriesKcal: 380, proteinG: 28 })).toBe('380 kcal · 28g Protein');
    expect(macroLine({ caloriesKcal: null, proteinG: null })).toBeNull();
    expect(portionLine({ portionInfo: ' 1 sando · 320 g ' })).toBe('1 sando · 320 g');
    expect(portionLine({ portionInfo: '' })).toBeNull();
    expect(isValidGstin('33aaacs1234a1z5')).toBe(true);
    expect(isValidGstin('33AAACS1234A1Y5')).toBe(false);
    const spicy = makeItem({
      id: 5,
      modifierGroups: [
        {
          id: 7,
          name: 'Spice Level',
          isRequired: true,
          minSelect: 1,
          maxSelect: 1,
          options: [
            { id: 71, name: 'Mild', priceDelta: 0, isAvailable: true },
            { id: 72, name: 'Spicy', priceDelta: 0, isAvailable: true },
          ],
        },
      ],
    });
    expect(spiceDefaultOption(spicy, 'SPICY')).toEqual({ groupId: 7, optionId: 72 });
    expect(spiceDefaultOption(paneer, 'SPICY')).toBeNull();
  });
});

describe('#22 secret menu & #21 tiers/streak (from GET /me)', () => {
  const me = {
    phone: '9840012345',
    name: 'Priya',
    email: null,
    loyaltyPoints: 120,
    totalOrders: 3,
    loyaltyTier: 'BRONZE' as const,
    completedOrders: 3,
    nextTier: 'SILVER' as const,
    ordersToNextTier: 2,
    streakCount: 2,
    streakGoal: 3,
    streakBonusPoints: 75,
    streakEndsAtIst: '2026-12-20T00:00:00+05:30',
  };

  test('minLoyaltyTier gating and unlock hint', () => {
    expect(canOrderSecret({ minLoyaltyTier: 'SILVER' }, 'BRONZE')).toBe(false);
    expect(canOrderSecret({ minLoyaltyTier: 'SILVER' }, 'GOLD')).toBe(true);
    expect(canOrderSecret({ minLoyaltyTier: 'BRONZE' }, null)).toBe(true);
    const progress = tierProgressFromMe(me);
    expect(progress).toEqual({ current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 });
    expect(ordersToUnlock('SILVER', progress)).toBe(2);
    expect(ordersToUnlock('GOLD', progress)).toBeNull();
    expect(tierFraction(progress)).toBeCloseTo(0.6);
    expect(tierProgressFromMe({ ...me, loyaltyTier: undefined })).toBeNull();
  });

  test('craving streak view from streakCount/streakGoal/streakBonusPoints', () => {
    const s = streakFromMe(me);
    expect(s).toEqual({ count: 2, goal: 3, bonusPoints: 75, endsAtIst: '2026-12-20T00:00:00+05:30' });
    expect(streakView(s)).toEqual({ filled: [true, true, false], label: '2/3 orders in 14 days → Free 75 pts', done: false });
    expect(streakView(null)).toBeNull();
  });
});

describe('#3 dine-in table QR', () => {
  test.each([
    ['https://kitchen.sandos.in/t/ANN/12', 'ANN', { ok: true, table: '12', storeCode: 'ANN' }],
    ['sandos://table?store=ann&table=a4', 'ANN', { ok: true, table: 'A4', storeCode: 'ANN' }],
    ['7', 'ANN', { ok: true, table: '7', storeCode: null }],
  ] as const)('%s parses', (qr, active, out) => expect(parseTableQr(qr, active)).toEqual(out));

  test('refuses another branch and non-table QRs; typed numbers normalise', () => {
    expect(parseTableQr('https://x.in/t/VLC/3', 'ANN').ok).toBe(false);
    expect(parseTableQr('https://example.com/promo', 'ANN').ok).toBe(false);
    expect(normaliseTable('Table # 12')).toBe('12');
    // Server TABLE_NUMBER: 1–10 of [A-Za-z0-9-].
    expect(normaliseTable('table 1234')).toBe('1234');
    expect(normaliseTable('T-12345678901')).toBeNull();
    expect(normaliseTable('12/A')).toBeNull();
  });
});

describe('#7 group carts (group_cart_view)', () => {
  const cart: GroupCart = {
    code: 'SND-7K2QXM',
    status: 'OPEN',
    fulfillmentType: 'DELIVERY',
    storeId: 1,
    perPersonBudgetCap: 250,
    isHost: true,
    expiresAtIst: '2026-12-10T13:00:00+05:30',
    version: 4,
    orderId: null,
    participants: [
      {
        participantName: 'Priya',
        itemsTotal: 189,
        remainingBudget: 61,
        items: [{ id: 11, menuItemId: 101, name: 'Paneer Tikka Sando', quantity: 1, optionIds: [11], note: '', unitPrice: 189, lineTotal: 189 }],
      },
      {
        participantName: 'Arun',
        itemsTotal: 99,
        remainingBudget: 151,
        items: [{ id: 12, menuItemId: 201, name: 'Masala Fries', quantity: 1, optionIds: [], note: '', unitPrice: 99, lineTotal: 99 }],
      },
    ],
    totals: { subtotal: 288, discount: 0, deliveryFee: 30, packagingFee: 10, cgst: 8.2, sgst: 8.2, grandTotal: 344.4 },
    splitSummary: [
      { participantName: 'Priya', itemsTotal: 189, shareOfFeesAndTax: 37.02, totalOwed: 226.02 },
      { participantName: 'Arun', itemsTotal: 99, shareOfFeesAndTax: 19.38, totalOwed: 118.38 },
    ],
  };

  test('codes normalise to SND- + 6 chars of the referral alphabet', () => {
    expect(normaliseGroupCode(' snd 7k2qxm ')).toBe('SND-7K2QXM');
    expect(normaliseGroupCode('7K2QXM')).toBe('SND-7K2QXM');
    expect(normaliseGroupCode('SND-7K2QX')).toBeNull();
    expect(normaliseGroupCode('SND-0OI1LZ')).toBeNull(); // ambiguous characters are never issued
  });

  test('budget check, fill and host-only checkout', () => {
    expect(checkBudget(250, 189)).toEqual({ ok: true, left: 61 });
    expect(checkBudget(250, 189, 99)).toEqual({ ok: false, over: 38 });
    expect(checkBudget(null, 900)).toEqual({ ok: true, left: null });
    expect(budgetFraction(250, 125)).toBe(0.5);
    expect(canCheckoutGroup(cart)).toBe(true);
    expect(canCheckoutGroup({ ...cart, isHost: false })).toBe(false);
    expect(canCheckoutGroup({ ...cart, status: 'LOCKED' })).toBe(false);
  });

  test('participants match the server’s case/whitespace rule; edit keys decide removable lines', () => {
    expect(participantFor(cart, '  arun ')?.itemsTotal).toBe(99);
    expect([...removableLineIds(cart, {})]).toEqual([11, 12]);
    expect([...removableLineIds({ ...cart, isHost: false }, { 12: 'k' })]).toEqual([12]);
  });

  test('totals vs {error}; split shares straight from splitSummary', () => {
    expect(groupTotals(cart)?.grandTotal).toBe(344.4);
    expect(groupTotalsError({ totals: { error: 'Masala Fries is sold out' } })).toBe('Masala Fries is sold out');
    const msg = splitShareMessage('#S-104', cart.splitSummary);
    expect(msg).toContain('Priya: ₹226.02');
    expect(msg).toContain('Total ₹344.40');
  });

  test('cart lines → GroupItemIn bodies (numeric dish, qty 1–20, note ≤ 120); combos skipped', () => {
    const out = groupItemsFromCart(
      [
        { isCombo: false, menuItemId: 101, quantity: 25, modifiers: [{ groupId: 1, optionId: 11 }], itemTag: ' For Priya ' },
        { isCombo: true, menuItemId: undefined, quantity: 1, modifiers: [], itemTag: '' },
      ],
      ' Priya ',
    );
    expect(out.skipped).toBe(1);
    expect(out.bodies).toEqual([{ participantName: 'Priya', menuItemId: 101, quantity: 20, optionIds: [11], note: 'For Priya' }]);
  });
});

describe('#8–#10, #13, #23 checkout extras (AppQuoteIn / AppOrderIn)', () => {
  test('defaults: quote sends only apiVersion 4; order sends no extras', () => {
    expect(buildQuoteExtras(DEFAULT_EXTRAS, { fulfillment: 'DELIVERY', tableNumber: null, signedIn: true })).toEqual({ apiVersion: 4 });
    expect(buildOrderExtras(DEFAULT_EXTRAS)).toEqual({});
    expect(DEFAULT_EXTRAS.cutlery).toBe(false);
  });

  test('quote opt-ins: tableNumber (dine-in), flashDropId, useWalletBalance, useMealPackCredit', () => {
    const x = { ...DEFAULT_EXTRAS, useWallet: true, useMealPack: true };
    expect(buildQuoteExtras(x, { fulfillment: 'DINE_IN', tableNumber: 't12', flashDropId: 9, signedIn: true })).toEqual({
      apiVersion: 4,
      tableNumber: 'T12',
      flashDropId: 9,
      useWalletBalance: true,
      useMealPackCredit: true,
    });
    // Guests can't spend a wallet or pack (401 on the server).
    expect(buildQuoteExtras(x, { fulfillment: 'DELIVERY', tableNumber: 't12', signedIn: false })).toEqual({ apiVersion: 4 });
  });

  test('order extras map to the exact v4 keys', () => {
    expect(
      buildOrderExtras({
        ...DEFAULT_EXTRAS,
        cutlery: true,
        sauceOnSide: true,
        dips: ['Garlic mayo', 'Peri-peri'],
        forSomeoneElse: true,
        recipientName: ' Amma ',
        recipientPhone: '+91 98400 12345',
        gift: true,
        giftNote: ' Happy birthday! ',
        gstInvoice: true,
        companyName: 'Acme Pvt Ltd',
        gstin: '33aaacs1234a1z5',
      }),
    ).toEqual({
      includeCutlery: true,
      sauceOnSide: true,
      dipSelections: ['Garlic mayo', 'Peri-peri'],
      recipientName: 'Amma',
      recipientPhone: '9840012345',
      isGift: true,
      giftNote: 'Happy birthday!',
      hidePricesOnReceipt: true,
      billingCompanyName: 'Acme Pvt Ltd',
      billingGstin: '33AAACS1234A1Z5',
    });
  });

  test('dips toggle by name, capped at 5', () => {
    let dips: string[] = [];
    for (const d of ['a', 'b', 'c', 'd', 'e', 'f']) dips = toggleDip(dips, d);
    expect(dips).toHaveLength(MAX_DIPS);
    expect(toggleDip(dips, 'a')).toEqual(['b', 'c', 'd', 'e']);
  });

  test('client checks: recipient, GSTIN and dine-in table', () => {
    const bad = extrasProblems({ ...DEFAULT_EXTRAS, forSomeoneElse: true, gstInvoice: true, gstin: 'XYZ' }, 'DINE_IN', null);
    expect(bad.map((p) => p.field)).toEqual(['recipient', 'gst', 'table']);
    expect(extrasProblems(DEFAULT_EXTRAS, 'DINE_IN', '12')).toEqual([]);
  });

  test('dine-in ₹0 fees; amountPayable after walletAmountUsed; benefit lines', () => {
    expect(dineInFees(quote, 'DINE_IN')).toMatchObject({ deliveryFee: 0, packagingFee: 0 });
    expect(dineInFees(quote, 'DELIVERY')).toBe(quote);
    expect(amountPayable({ grandTotal: 300, walletAmountUsed: 120 })).toBe(180);
    expect(amountPayable({ grandTotal: 300, walletAmountUsed: 120, amountPayable: 175 })).toBe(175);
    expect(benefitLine({ mealPackDiscount: 189 })).toBe('Meal pack credit applied');
    expect(benefitLine({ deliveryFeeWaivedByPass: true })).toBe('Sandos Pass · Free delivery applied');
    expect(benefitLine({})).toBeNull();
  });

  test('bill: meal-pack row, wallet row and To Pay; flash cut counts as a saving', () => {
    const rows = buildBillRows({ ...quote, walletAmountUsed: 50, mealPackDiscount: 189 }, 'DELIVERY');
    const keys = rows.map((r) => r.key);
    expect(keys).toEqual(expect.arrayContaining(['mealpack', 'grand', 'wallet', 'total']));
    expect(keys).not.toContain('dips');
    expect(rows.at(-1)).toMatchObject({ key: 'total', label: 'To Pay', amount: Math.round((quote.grandTotal - 50) * 100) / 100 });
    expect(totalSavings({ comboDiscount: 10, offerDiscount: 20, loyaltyDiscount: 0, flashDropDiscount: 49.5, mealPackDiscount: 0 })).toBe(79.5);
  });

  test('#11 delivery presets are address enum codes (≤ 6, server order)', () => {
    const one = togglePreset([], 'NO_BELL');
    const two = togglePreset(one, 'LEAVE_AT_SECURITY');
    expect(two).toEqual(['LEAVE_AT_SECURITY', 'NO_BELL']);
    expect(togglePreset(two, 'NO_BELL')).toEqual(['LEAVE_AT_SECURITY']);
    expect(PRESET_LABEL.LEAVE_AT_SECURITY).toBe('Leave at Security');
  });
});

describe('#14 grace add-on, #15–#18 tracker superpowers (order_v4_fields)', () => {
  const order = (over: Partial<CustomerOrder>) => makeOrder({ status: 'NEW', createdAtIst: '2026-12-10T10:00:00', ...over });

  test('grace window: 180 s, closed past PREPARING, by canAddItems=false or 3 add-ons', () => {
    expect(graceSecondsLeft(order({}), plus(19))).toBe(161);
    expect(graceLabel(161)).toBe('2:41');
    expect(graceSecondsLeft(order({}), plus(181))).toBe(0);
    expect(graceSecondsLeft(order({ status: 'READY' }), plus(10))).toBe(0);
    expect(graceSecondsLeft(order({ addonWindowEndsAtIst: '2026-12-10T10:01:00' }), plus(10))).toBe(50);
    expect(graceSecondsLeft(order({ canAddItems: false }), plus(10))).toBe(0);
    expect(graceSecondsLeft(order({ addonCount: 3 }), plus(10))).toBe(0);
  });

  test('add-on picks are one-tap open-menu dishes, cheapest first; picks become lines', () => {
    const cats = new Map(catalog.categories.map((c) => [c.id, c]));
    const picks = addonCandidates(catalog.items, cats, 13);
    expect(picks[0]?.id).toBe(fries.id);
    expect(picks.some((p) => p.id === paneer.id)).toBe(false); // required bread choice
    expect(addonLines({ 201: 2, 301: 0 })).toEqual([{ menuItemId: 201, quantity: 2, optionIds: [], tag: '' }]);
  });

  test('arrival signal for SELF_PICKUP/TAKEAWAY in NEW, PREPARING or READY', () => {
    expect(showArrivalSignal({ fulfillmentType: 'SELF_PICKUP', status: 'READY' })).toBe(true);
    expect(showArrivalSignal({ fulfillmentType: 'SELF_PICKUP', status: 'NEW' })).toBe(true);
    expect(showArrivalSignal({ fulfillmentType: 'DELIVERY', status: 'NEW' })).toBe(false);
    expect(showArrivalSignal({ fulfillmentType: 'SELF_PICKUP', status: 'COMPLETED' })).toBe(false);
  });

  test('share link needs a 24+ char url-safe token; seal and doorstep photo rules', () => {
    const tok = 'tok_ABCdef12-345678901234';
    expect(shareTrackUrl('https://kitchen.sandos.in/', tok)).toBe(`https://kitchen.sandos.in/track/${tok}`);
    expect(shareTrackUrl('https://kitchen.sandos.in', 'short_token')).toBeNull();
    expect(shareTrackUrl('https://kitchen.sandos.in', 'bad token! with spaces and more')).toBeNull();
    expect(showSealBadge({ sealVerified: true, status: 'OUT_FOR_DELIVERY' })).toBe(true);
    expect(showSealBadge({ sealVerified: true, status: 'CANCELLED' })).toBe(false);
    expect(showDoorstepPhoto({ status: 'COMPLETED', fulfillmentType: 'DELIVERY', doorstepPhotoUrl: '/uploads/d.jpg' })).toBe(true);
    expect(riderLine(null, 4.4)).toBe('Your rider is ~4 min away');
    expect(riderLine(null, null)).toBe('Your rider is on the way');
  });

  test('delay apology comes from the APOLOGY_CREDIT wallet row for this order', () => {
    const txs = [
      { id: 1, type: 'APOLOGY_CREDIT' as const, amountDelta: 50, balanceAfter: 50, note: 'Sorry, your order is running late', orderId: 42, createdAtIst: '2026-12-10T10:40:00+05:30' },
      { id: 2, type: 'APOLOGY_CREDIT' as const, amountDelta: 50, balanceAfter: 100, note: '', orderId: 7, createdAtIst: '2026-12-10T10:41:00+05:30' },
    ];
    expect(delayApologyFor(42, txs)?.amountDelta).toBe(50);
    expect(delayApologyFor(43, txs)).toBeNull();
    expect(delayApologyFor(42, undefined)).toBeNull();
  });

  test('chat open on active orders; messages collapse whitespace, ≤ 240', () => {
    expect(chatOpen({ status: 'PREPARING' })).toBe(true);
    expect(chatOpen({ status: 'COMPLETED' })).toBe(false);
    expect(cleanChat('  coming   down  ')).toBe('coming down');
    expect(cleanChat('   ')).toBeNull();
    expect(cleanChat('x'.repeat(400))?.length).toBe(240);
  });

  test('#18 support: 2 h window, dish names + "Whole order", ticket statuses', () => {
    const done = order({ status: 'COMPLETED', updatedAtIst: '2026-12-10T10:00:00' });
    expect(supportOpen(done, plus(60 * 60))).toBe(true);
    expect(supportOpen(done, plus(2 * 3600 + 60))).toBe(false);
    expect(supportOpen(order({ status: 'PREPARING' }), plus(60))).toBe(false);
    expect(supportTargets(order({ items: [makeLine({ name: 'Masala Fries' }), makeLine({ id: 'L2', name: 'Masala Fries' })] }))).toEqual([
      'Masala Fries',
      'Whole order',
    ]);
    expect(ticketLine({ status: 'RESOLVED_WALLET', resolutionNote: null, refundAmount: 149 })).toBe('₹149.00 credited to your Sandos Wallet');
    expect(ticketLine({ status: 'RESOLVED_NOTE', resolutionNote: 'Sorry! Fresh fries next time.', refundAmount: null })).toBe(
      'Sorry! Fresh fries next time.',
    );
    expect(ticketLine({ status: 'OPEN', resolutionNote: null, refundAmount: null })).toMatch(/reviewing/);
  });

  test('#19 lock-screen progress replaces one notification per order', () => {
    const p = progressContent({ id: 42, status: 'PREPARING', fulfillmentType: 'DELIVERY', tokenNumber: '#S-104' });
    expect(p).toMatchObject({ identifier: 'order-progress-42', title: '#S-104 · Being prepared', body: '● ● ○ ○ ○', dismiss: false });
    expect(progressContent({ id: 42, status: 'COMPLETED', fulfillmentType: 'SELF_PICKUP', tokenNumber: '#S-104' }).dismiss).toBe(true);
  });

  test('rating: dishFeedback keyed by menuItemId, voted dishes only, combos skipped', () => {
    const lines = [makeLine({ id: 'L1', menuItemId: 201 }), makeLine({ id: 'L2', menuItemId: null, isCombo: true })];
    expect(
      dishFeedbackBody(
        {
          L1: { thumbsUp: false, tags: ['Soggy', 'a', 'b', 'c', 'd', 'e', 'f'] },
          L2: { thumbsUp: true, tags: [] },
        },
        lines,
      ),
    ).toEqual([{ menuItemId: 201, isPositive: false, tags: ['Soggy', 'a', 'b', 'c', 'd', 'e'] }]);
  });
});

describe('#12 wallet, push routes, serviceability lines, #24 Tamil', () => {
  test('wallet amounts are signed and newest first; every server tx type has a label', () => {
    expect(signedRupees(149)).toBe('+₹149');
    expect(signedRupees(-80)).toBe('−₹80');
    const sorted = sortWallet([
      { id: 1, type: 'ORDER_PAYMENT', amountDelta: -80, balanceAfter: 69, note: '', orderId: 3, createdAtIst: '2026-12-01T10:00:00' },
      { id: 2, type: 'SUPPORT_REFUND', amountDelta: 149, balanceAfter: 149, note: '', orderId: 2, createdAtIst: '2026-12-05T10:00:00' },
    ]);
    expect(sorted.map((t) => t.id)).toEqual([2, 1]);
    expect(Object.keys(WALLET_LABEL).sort()).toEqual(
      ['ADMIN_CREDIT', 'APOLOGY_CREDIT', 'CANCEL_REFUND', 'ORDER_PAYMENT', 'SUBSCRIPTION_PURCHASE', 'SUPPORT_REFUND'].sort(),
    );
  });

  test('push data.route from the server maps onto app screens; anything else is ignored', () => {
    expect(pushHref({ orderId: 42, route: '/tracker/42' })).toBe('/tracker/42');
    expect(safeRoute('/subscriptions')).toBe('/pass');
    expect(safeRoute('/flash-drops')).toBe('/');
    expect(safeRoute('/wallet')).toBe('/wallet');
    expect(safeRoute('https://evil.example/x')).toBeNull();
    expect(pushHref({ route: '/support', ticketId: 3 })).toBe('/orders');
  });

  test('pin card zone line', () => {
    expect(zoneLine({ serviceable: true, liveDeliveryEtaMins: 28, deliveryFee: 0, freeDeliveryAbove: 299, distanceKm: 2.46 })).toBe(
      'Delivers in ~28 min · 2.5 km · Free delivery',
    );
    expect(zoneLine({ serviceable: false, liveDeliveryEtaMins: 0, deliveryFee: 30, freeDeliveryAbove: 299 })).toMatch(/Self-Pickup/);
  });

  test('Tamil prefers nameTa/descriptionTa and falls back to English', () => {
    expect(localName({ name: 'Masala Fries', nameTa: 'மசாலா ஃப்ரைஸ்' }, 'ta')).toBe('மசாலா ஃப்ரைஸ்');
    expect(localName({ name: 'Masala Fries', nameTa: '  ' }, 'ta')).toBe('Masala Fries');
    expect(localName({ name: 'Masala Fries', nameTa: 'மசாலா ஃப்ரைஸ்' }, 'en')).toBe('Masala Fries');
    expect(localDescription({ description: 'Crispy', descriptionTa: null }, 'ta')).toBe('Crispy');
    expect(translate('ta', 'mode.delivery')).toBe('டெலிவரி');
    expect(translate('en', 'home.greeting.MORNING')).toBe('Good morning');
    expect(translate('en', 'checkout.walletBalance', { amount: '₹40' })).toBe('₹40 available');
  });
});
