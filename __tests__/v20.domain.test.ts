import { Endpoints, trackPagePath, type CustomerOrder, type FlashDrop, type GroupCart, type SavedCreation } from '@/api/types';
import { buildBillRows } from '@/domain/quote';
import {
  DEFAULT_EXTRAS,
  amountPayable,
  benefitLine,
  buildExtras,
  clampDips,
  dineInFees,
  extrasProblems,
  hasPreset,
  togglePreset,
} from '@/domain/checkoutExtras';
import { creationName, modifiersFromOptionIds, resolveCreation } from '@/domain/creations';
import { daypartForHour, kitchenState, preorderSlot, resolveDaypart, shortcutCategoryId } from '@/domain/daypart';
import { flashCountdown, flashRoom, flashSavingsPercent, liveDrops } from '@/domain/flash';
import {
  budgetFraction,
  canCheckoutGroup,
  checkBudget,
  groupTag,
  membersWithPicks,
  normaliseGroupCode,
  roundedSplit,
  splitShareMessage,
} from '@/domain/group';
import { progressContent } from '@/domain/liveProgress';
import {
  addonCandidates,
  addonLines,
  chatOpen,
  cleanChat,
  graceLabel,
  graceSecondsLeft,
  shareTrackUrl,
  showArrivalSignal,
  showDoorstepPhoto,
  showSealBadge,
  supportOpen,
  ticketLine,
} from '@/domain/orderExtras';
import { isValidGstin, macroLine, matchesDietFilters, passportConflicts, portionLine, spiceDefaultOption } from '@/domain/passport';
import { normaliseTable, parseTableQr } from '@/domain/table';
import { canOrderSecret, ordersToUnlock, streakView, tierFraction } from '@/domain/tiers';
import { signedRupees, sortWallet } from '@/domain/wallet';
import { localDescription, localName, translate } from '@/i18n';
import { dishRatingsBody } from '@/components/tracker/RatingSheet';
import { riderLine } from '@/components/tracker/Flagship';
import { zoneLine } from '@/components/address/AddressTools';
import { catalog, fries, makeItem, makeOrder, paneer, quote } from './helpers/fixtures';

/** 10:00 IST on 10 Dec 2026. */
const T0 = new Date('2026-12-10T04:30:00Z');
const plus = (s: number) => new Date(T0.getTime() + s * 1000);

describe('v4.0 contract paths', () => {
  test('flagship endpoints match the designed contract byte-for-byte', () => {
    expect(Endpoints.orderAddon(7)).toBe('/api/v1/app/orders/7/addon');
    expect(Endpoints.arrivalSignal(7)).toBe('/api/v1/app/orders/7/arrival-signal');
    expect(Endpoints.invoicePdf(7)).toBe('/api/v1/app/orders/7/invoice.pdf');
    expect(Endpoints.groupItems('K7Q2XM', 3)).toBe('/api/v1/app/group-carts/K7Q2XM/members/3/items');
    expect(Endpoints.customerPhoto).toBe('/api/v1/app/uploads/customer-photo');
    expect(trackPagePath('abc_DEF-123')).toBe('/track/abc_DEF-123');
  });
});

describe('#1 daypart hero & #2 closed kitchen', () => {
  test.each([
    [6, 'BREAKFAST'],
    [12, 'LUNCH'],
    [17, 'EVENING'],
    [20, 'DINNER'],
    [1, 'LATE_NIGHT'],
    [23, 'LATE_NIGHT'],
  ] as const)('IST hour %i → %s', (h, part) => expect(daypartForHour(h)).toBe(part));

  test('server daypartContext wins over the clock', () => {
    expect(resolveDaypart({ daypart: 'EVENING', label: ' Chai time ', categoryId: 30 }, 9)).toEqual({
      daypart: 'EVENING',
      label: 'Chai time',
      greeting: null,
      categoryId: 30,
    });
    expect(resolveDaypart(null, 9).daypart).toBe('BREAKFAST');
  });

  test('shortcut uses the server pick, else a category whose name fits the daypart', () => {
    const cats = [
      { id: 1, name: 'Sandos' },
      { id: 2, name: 'Fries & Sides' },
    ];
    expect(shortcutCategoryId('EVENING', cats, 1)).toBe(1);
    expect(shortcutCategoryId('EVENING', cats)).toBe(2);
    expect(shortcutCategoryId('EVENING', cats, 99)).toBe(2);
  });

  test('kitchen state: closed with opening time, paused, open', () => {
    const closed = kitchenState({ isStoreOpen: false, opensAtIst: '2026-12-11T11:00:00' }, { isAcceptingOnlineOrders: true });
    expect(closed).toMatchObject({ kind: 'closed', opensAtLabel: '11 AM' });
    expect(kitchenState({}, { isAcceptingOnlineOrders: false })).toEqual({ kind: 'paused' });
    expect(kitchenState(undefined, { isAcceptingOnlineOrders: true })).toEqual({ kind: 'open' });
  });

  test('pre-order slot is 15 min after opening, rounded up to the quarter hour', () => {
    const opens = new Date('2026-12-11T05:30:00Z'); // 11:00 IST
    expect(preorderSlot(opens, T0)).toBe('2026-12-11T11:15:00+05:30');
  });
});

describe('#4 flash drops', () => {
  const drop = (over: Partial<FlashDrop>): FlashDrop => ({
    id: 1,
    menuItemId: 201,
    title: 'Fries Frenzy',
    flashPrice: 49,
    originalPrice: 99,
    stockLeft: 5,
    endsAtIst: '2026-12-10T10:34:12',
    ...over,
  });

  test('countdown, savings and live filtering (stock + time), soonest first', () => {
    expect(flashCountdown(drop({}), T0)).toBe('34:12');
    expect(flashSavingsPercent(drop({}))).toBe(51);
    const list = liveDrops(
      [drop({ id: 1 }), drop({ id: 2, endsAtIst: '2026-12-10T10:05:00' }), drop({ id: 3, stockLeft: 0 }), drop({ id: 4, endsAtIst: '2026-12-10T09:00:00' })],
      T0,
    );
    expect(list.map((d) => d.id)).toEqual([2, 1]);
  });

  test('one-tap add is capped by drop stock minus what is in the cart', () => {
    expect(flashRoom({ stockLeft: 3 }, 1)).toBe(2);
    expect(flashRoom({ stockLeft: 3 }, 5)).toBe(0);
  });
});

describe('#5 My Usual', () => {
  const creation = (over: Partial<SavedCreation>): SavedCreation => ({
    id: 9,
    menuItemId: paneer.id,
    name: 'My Paneer',
    optionIds: [12, 21],
    tag: ' For Me ',
    createdAtIst: '2026-12-01T10:00:00',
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

  test('a missing dish or broken required choice falls back to the sheet', () => {
    expect(resolveCreation(creation({ menuItemId: 999 }), byId)).toMatchObject({ ok: false, reason: 'missing' });
    expect(resolveCreation(creation({ optionIds: [21] }), byId)).toMatchObject({ ok: false, reason: 'needs-choice' });
    expect(creationName(paneer, ['Multigrain'])).toBe('Paneer Tikka Sando · Multigrain');
  });
});

describe('#6 dietary passport & dish facts', () => {
  test('conflicts flag passport tags against allergens and non-veg', () => {
    expect(passportConflicts({ allergens: ['EGG', 'NUTS'], isVeg: true }, ['EGGLESS'])).toEqual(['egg']);
    expect(passportConflicts({ allergens: [], isVeg: false }, ['JAIN']).length).toBeGreaterThan(0);
    expect(passportConflicts({ allergens: ['DAIRY'], isVeg: true }, ['NUT_FREE'])).toEqual([]);
  });

  test('diet chips filter by every selected tag', () => {
    expect(matchesDietFilters({ dietaryTags: ['EGGLESS', 'HIGH_PROTEIN'] }, ['EGGLESS'])).toBe(true);
    expect(matchesDietFilters({ dietaryTags: ['EGGLESS'] }, ['EGGLESS', 'JAIN'])).toBe(false);
    expect(matchesDietFilters({}, [])).toBe(true);
  });

  test('macro & portion lines, GSTIN check, default spice', () => {
    expect(macroLine({ macros: { kcal: 380, proteinG: 28 } })).toBe('380 kcal · 28g Protein');
    expect(portionLine({ portionInfo: { serves: 1, grams: 320 } })).toBe('Serves 1 · 320g');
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

describe('#22 secret menu & #21 tiers/streak', () => {
  test('tier gating and unlock hint', () => {
    expect(canOrderSecret({ memberTier: 'SILVER' }, 'BRONZE')).toBe(false);
    expect(canOrderSecret({ memberTier: 'SILVER' }, 'GOLD')).toBe(true);
    expect(ordersToUnlock('SILVER', { current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 })).toBe(2);
    expect(ordersToUnlock('GOLD', { current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 })).toBeNull();
    expect(tierFraction({ current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 })).toBeCloseTo(0.6);
  });

  test('craving streak view', () => {
    const v = streakView({ count: 2, target: 3, windowDays: 14, rewardPoints: 75, windowEndsAtIst: '2026-12-20T00:00:00' });
    expect(v).toEqual({ filled: [true, true, false], label: '2/3 orders in 14 days → Free 75 pts', done: false });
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
    expect(normaliseTable('table 1234')).toBeNull();
  });
});

describe('#7 group ordering', () => {
  const cart: GroupCart = {
    code: 'K7Q2XM',
    storeCode: 'ANN',
    fulfillmentType: 'DELIVERY',
    status: 'OPEN',
    budgetPerPerson: 250,
    createdAtIst: '2026-12-10T10:00:00',
    members: [
      { id: 2, name: 'Arun', isHost: false, items: [{ menuItemId: 201, quantity: 1, optionIds: [], tag: 'For Arun', name: 'Fries', unitPrice: 99, lineTotal: 99 }], subtotal: 99 },
      { id: 1, name: 'Priya', isHost: true, items: [{ menuItemId: 101, quantity: 1, optionIds: [11], tag: 'For Priya', name: 'Paneer', unitPrice: 189, lineTotal: 189 }], subtotal: 189 },
      { id: 3, name: 'Divya', isHost: false, items: [], subtotal: 0 },
    ],
  };

  test('codes normalise; only 6 alphanumerics are valid', () => {
    expect(normaliseGroupCode(' k7q 2xm ')).toBe('K7Q2XM');
    expect(normaliseGroupCode('K7Q2X')).toBeNull();
  });

  test('budget check, fill and host-only checkout', () => {
    expect(checkBudget(250, 189)).toEqual({ ok: true, left: 61 });
    expect(checkBudget(250, 300)).toEqual({ ok: false, over: 50 });
    expect(checkBudget(null, 900)).toEqual({ ok: true, left: null });
    expect(budgetFraction(250, 125)).toBe(0.5);
    expect(canCheckoutGroup(cart, 1)).toBe(true);
    expect(canCheckoutGroup(cart, 2)).toBe(false);
    expect(canCheckoutGroup({ ...cart, status: 'ORDERED' }, 1)).toBe(false);
  });

  test('picks grouped host-first with KOT name tags', () => {
    expect(membersWithPicks(cart).map((m) => m.name)).toEqual(['Priya', 'Arun']);
    expect(groupTag('  Priya Raman ')).toBe('For Priya');
  });

  test('split rounds to rupees without drift and shares cleanly', () => {
    const split = roundedSplit(
      [
        { memberId: 1, name: 'Priya', amount: 210.4 },
        { memberId: 2, name: 'Arun', amount: 110.4 },
      ],
      321.6,
    );
    expect(split.reduce((n, s) => n + s.amount, 0)).toBe(322);
    expect(splitShareMessage('#S-104', split)).toContain('Total ₹322');
  });
});

describe('#8–#10, #13, #23 checkout extras', () => {
  test('defaults send nothing — a v3.1 server sees an unchanged body', () => {
    expect(buildExtras(DEFAULT_EXTRAS, 'DELIVERY', null)).toEqual({});
    expect(DEFAULT_EXTRAS.cutlery).toBe(false);
  });

  test('every toggle maps to its v4.0 key', () => {
    const x = buildExtras(
      {
        ...DEFAULT_EXTRAS,
        cutlery: true,
        saucesOnSide: true,
        dips: 9,
        useWallet: true,
        useMealPack: true,
        forSomeoneElse: true,
        recipientName: ' Amma ',
        recipientPhone: '+91 98400 12345',
        gift: true,
        giftNote: ' Happy birthday! ',
        gstInvoice: true,
        companyName: 'Acme Pvt Ltd',
        gstin: '33aaacs1234a1z5',
      },
      'DINE_IN',
      't12',
    );
    expect(x).toEqual({
      tableNumber: 'T12',
      cutleryRequested: true,
      saucesOnSide: true,
      extraDips: 6,
      useWallet: true,
      useMealPackCredit: true,
      recipient: { name: 'Amma', phone: '9840012345' },
      gift: { hidePrices: true, note: 'Happy birthday!' },
      gstInvoice: { companyName: 'Acme Pvt Ltd', gstin: '33AAACS1234A1Z5' },
    });
    expect(clampDips(-2)).toBe(0);
  });

  test('client checks: recipient, GSTIN and dine-in table', () => {
    const bad = extrasProblems({ ...DEFAULT_EXTRAS, forSomeoneElse: true, gstInvoice: true, gstin: 'XYZ' }, 'DINE_IN', null);
    expect(bad.map((p) => p.field)).toEqual(['recipient', 'gst', 'table']);
    expect(extrasProblems(DEFAULT_EXTRAS, 'DINE_IN', '12')).toEqual([]);
  });

  test('dine-in shows ₹0 fees; wallet changes what is still to pay; benefit lines', () => {
    expect(dineInFees(quote, 'DINE_IN')).toMatchObject({ deliveryFee: 0, packagingFee: 0 });
    expect(dineInFees(quote, 'DELIVERY')).toBe(quote);
    expect(amountPayable({ grandTotal: 300, walletApplied: 120 })).toBe(180);
    expect(amountPayable({ grandTotal: 300, walletApplied: 120, amountPayable: 175 })).toBe(175);
    expect(benefitLine({ mealPackCreditApplied: true, mealsRemaining: 3 })).toBe('Lunch Pack meal applied · 3 left');
    expect(benefitLine({ passFreeDelivery: true })).toBe('Sandos Pass · Free delivery applied');
  });

  test('bill adds wallet, meal pack and dips rows from the quote', () => {
    const rows = buildBillRows({ ...quote, walletApplied: 50, mealPackDiscount: 189, extraDipsFee: 20 }, 'DELIVERY');
    const keys = rows.map((r) => r.key);
    expect(keys).toEqual(expect.arrayContaining(['mealpack', 'dips', 'grand', 'wallet', 'total']));
    expect(rows.at(-1)).toMatchObject({ key: 'total', label: 'To Pay', amount: Math.round((quote.grandTotal - 50) * 100) / 100 });
  });

  test('#11 delivery presets toggle in and out of the instructions', () => {
    const one = togglePreset('', 'Leave at Security');
    const two = togglePreset(one, 'Avoid Dogs');
    expect(two).toBe('Leave at Security · Avoid Dogs');
    expect(hasPreset(two, 'Avoid Dogs')).toBe(true);
    expect(togglePreset(two, 'Leave at Security')).toBe('Avoid Dogs');
  });
});

describe('#14 grace add-on, #15–#18 tracker superpowers', () => {
  const order = (over: Partial<CustomerOrder>) => makeOrder({ status: 'NEW', createdAtIst: '2026-12-10T10:00:00', ...over });

  test('grace window: 180 s from placement, closed once the kitchen moves past PREPARING', () => {
    expect(graceSecondsLeft(order({}), plus(19))).toBe(161);
    expect(graceLabel(161)).toBe('2:41');
    expect(graceSecondsLeft(order({}), plus(181))).toBe(0);
    expect(graceSecondsLeft(order({ status: 'READY' }), plus(10))).toBe(0);
    expect(graceSecondsLeft(order({ addonWindowEndsAtIst: '2026-12-10T10:01:00' }), plus(10))).toBe(50);
  });

  test('add-on picks are one-tap dishes, cheapest first; picks become lines', () => {
    const cats = new Map(catalog.categories.map((c) => [c.id, c]));
    const picks = addonCandidates(catalog.items, cats, 13);
    expect(picks[0]?.id).toBe(fries.id);
    expect(picks.some((p) => p.id === paneer.id)).toBe(false); // required bread choice
    expect(addonLines({ 201: 2, 301: 0 })).toEqual([{ menuItemId: 201, quantity: 2, optionIds: [], tag: '' }]);
  });

  test('arrival signal only for pickup before collection', () => {
    expect(showArrivalSignal({ fulfillmentType: 'SELF_PICKUP', status: 'READY' })).toBe(true);
    expect(showArrivalSignal({ fulfillmentType: 'DELIVERY', status: 'NEW' })).toBe(false);
    expect(showArrivalSignal({ fulfillmentType: 'SELF_PICKUP', status: 'COMPLETED' })).toBe(false);
  });

  test('share link needs a well-formed token; seal and doorstep photo rules', () => {
    expect(shareTrackUrl('https://kitchen.sandos.in/', 'tok_ABCdef12')).toBe('https://kitchen.sandos.in/track/tok_ABCdef12');
    expect(shareTrackUrl('https://kitchen.sandos.in', 'bad token!')).toBeNull();
    expect(showSealBadge({ sealVerified: true, status: 'OUT_FOR_DELIVERY' })).toBe(true);
    expect(showSealBadge({ sealVerified: true, status: 'CANCELLED' })).toBe(false);
    expect(showDoorstepPhoto({ status: 'COMPLETED', fulfillmentType: 'DELIVERY', doorstepPhotoUrl: '/uploads/d.jpg' })).toBe(true);
    expect(riderLine(1.234, 4.4)).toBe('1.2 km away · ~4 min');
    expect(riderLine(null, null)).toBe('Your rider is on the way');
  });

  test('chat stays open on active orders and cleans messages', () => {
    expect(chatOpen({ status: 'PREPARING' })).toBe(true);
    expect(chatOpen({ status: 'COMPLETED' })).toBe(false);
    expect(cleanChat('  coming   down  ')).toBe('coming down');
    expect(cleanChat('   ')).toBeNull();
    expect(cleanChat('x'.repeat(200))?.length).toBe(120);
  });

  test('#18 support opens for 2 h after completion; ticket lines', () => {
    const done = order({ status: 'COMPLETED', completedAtIst: '2026-12-10T10:00:00' });
    expect(supportOpen(done, plus(60 * 60))).toBe(true);
    expect(supportOpen(done, plus(2 * 3600 + 60))).toBe(false);
    expect(supportOpen(order({ status: 'PREPARING' }), plus(60))).toBe(false);
    expect(ticketLine({ status: 'RESOLVED', resolution: null, creditAmount: 149 })).toBe('₹149 credited to your Sandos Wallet');
    expect(ticketLine({ status: 'OPEN', resolution: null })).toMatch(/reviewing/);
  });

  test('#19 lock-screen progress replaces one notification per order', () => {
    const p = progressContent({ id: 42, status: 'PREPARING', fulfillmentType: 'DELIVERY', tokenNumber: '#S-104' });
    expect(p).toMatchObject({ identifier: 'order-progress-42', title: '#S-104 · Being prepared', body: '● ● ○ ○ ○', dismiss: false });
    expect(progressContent({ id: 42, status: 'COMPLETED', fulfillmentType: 'SELF_PICKUP', tokenNumber: '#S-104' }).dismiss).toBe(true);
  });

  test('rating: only voted dishes are sent', () => {
    expect(dishRatingsBody({ L1: { thumbsUp: false, tags: ['Soggy'] } })).toEqual([{ orderLineId: 'L1', thumbsUp: false, tags: ['Soggy'] }]);
  });
});

describe('#12 wallet, serviceability lines, #24 Tamil', () => {
  test('wallet amounts are signed and newest first', () => {
    expect(signedRupees(149)).toBe('+₹149');
    expect(signedRupees(-80)).toBe('−₹80');
    const sorted = sortWallet([
      { id: 1, type: 'ORDER_PAYMENT', amountDelta: -80, balanceAfter: 69, note: '', orderId: 3, createdAtIst: '2026-12-01T10:00:00' },
      { id: 2, type: 'SUPPORT_REFUND', amountDelta: 149, balanceAfter: 149, note: '', orderId: 2, createdAtIst: '2026-12-05T10:00:00' },
    ]);
    expect(sorted.map((t) => t.id)).toEqual([2, 1]);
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
    expect(translate('en', 'checkout.walletBalance', { amount: '₹40' })).toBe('₹40 available');
  });
});
