import AsyncStorage from '@react-native-async-storage/async-storage';
import { MAX_ITEM_QTY, type MenuItem } from '@/api/types';
import { availabilityOf, stockLabel } from '@/domain/availability';
import { comboDiscountPreview, comboProgress, comboSlots } from '@/domain/combo';
import { itemCap, quantityOfItem, toOrderLines } from '@/domain/cart';
import { validateModifiers } from '@/domain/pricing';
import { planReorder } from '@/domain/reorder';
import { buildComboDraft } from '@/components/menu/ComboBuilderSheet';
import { draftFor } from '@/hooks/useCartActions';
import { useCart } from '@/store/cart';
import { catalog, chicken, coffee, fries, makeLine, makeOrder, mods, paneer, soldOutNachos } from './helpers/fixtures';

const byId = new Map<number, MenuItem>(catalog.items.map((i) => [i.id, i]));
const capOf = (id: number) => itemCap(byId.get(id));
const SOURDOUGH = [{ groupId: 1, optionId: 11 }];
const MULTIGRAIN = [{ groupId: 1, optionId: 12 }];

beforeEach(async () => {
  useCart.setState({ storeCode: 'ANN', lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  await AsyncStorage.clear();
});

describe('cart store — live stock caps', () => {
  test('stock cap is shared across different modifier variants of the same dish', () => {
    const cart = useCart.getState();
    expect(cart.add(draftFor(paneer, SOURDOUGH, null, 2), capOf)).toEqual({ ok: true, added: 2, clamped: false });
    // Different bread = different line, but only 1 unit of stock (3) remains.
    expect(useCart.getState().add(draftFor(paneer, MULTIGRAIN, null, 5), capOf)).toEqual({ ok: true, added: 1, clamped: true });
    expect(useCart.getState().lines).toHaveLength(2);
    expect(quantityOfItem(useCart.getState().lines, paneer.id)).toBe(3);
    expect(useCart.getState().add(draftFor(paneer, SOURDOUGH), capOf)).toEqual({ ok: false, reason: 'STOCK', cap: 3 });
    const key = useCart.getState().lines[0]!.key;
    expect(useCart.getState().increment(key, capOf)).toMatchObject({ ok: false, reason: 'STOCK' });
  });

  test('combo components count against the same live stock as standalone dishes', () => {
    const combo = buildComboDraft(comboSlots(catalog.categories), { main: paneer, side: fries, beverage: coffee });
    expect(combo).not.toBeNull();
    expect(useCart.getState().add({ ...combo!, quantity: 2 }, capOf)).toMatchObject({ ok: true, added: 2 });
    // 2 paneer consumed inside combos → only 1 left standalone.
    expect(useCart.getState().add(draftFor(paneer, SOURDOUGH, null, 3), capOf)).toMatchObject({ ok: true, added: 1, clamped: true });
    expect(useCart.getState().add({ ...combo!, quantity: 1 }, capOf)).toMatchObject({ ok: false, reason: 'STOCK' });
  });

  test('server max quantity of 50 per dish is enforced when stock is unlimited', () => {
    expect(itemCap(coffee)).toBe(MAX_ITEM_QTY);
    expect(useCart.getState().add(draftFor(coffee, [], null, 60), capOf)).toEqual({ ok: true, added: 50, clamped: true });
    const key = useCart.getState().lines[0]!.key;
    expect(useCart.getState().increment(key, capOf)).toEqual({ ok: false, reason: 'MAX_QTY', cap: 50 });
  });

  test('sold-out dishes cannot be added', () => {
    expect(itemCap({ stockCount: 0 })).toBe(0);
    expect(useCart.getState().add(draftFor({ ...soldOutNachos, stockCount: 0 }), (id) => (id === soldOutNachos.id ? 0 : 50))).toMatchObject({
      ok: false,
      reason: 'STOCK',
      cap: 0,
    });
  });
});

describe('cart store — KOT tags & wire format', () => {
  test('itemTag is normalised, kept per line and sent to the kitchen in OrderLineInput', () => {
    useCart.getState().add(draftFor(chicken, [], '  For   Mom '), capOf);
    useCart.getState().add(draftFor(chicken, [], 'Less Spicy'), capOf);
    useCart.getState().add(draftFor(chicken, [], 'For Mom'), capOf);
    const lines = useCart.getState().lines;
    expect(lines).toHaveLength(2);
    expect(lines.map((l) => [l.itemTag, l.quantity])).toEqual([
      ['For Mom', 2],
      ['Less Spicy', 1],
    ]);
    expect(toOrderLines(lines)).toEqual([
      { menuItemId: 102, quantity: 2, optionIds: [], tag: 'For Mom' },
      { menuItemId: 102, quantity: 1, optionIds: [], tag: 'Less Spicy' },
    ]);
  });

  test('re-tagging a line to an existing tag merges the lines', () => {
    useCart.getState().add(draftFor(chicken, [], 'No Onion'), capOf);
    useCart.getState().add(draftFor(chicken, [], null), capOf);
    const untagged = useCart.getState().lines.find((l) => l.itemTag === null)!;
    useCart.getState().setTag(untagged.key, 'No Onion');
    expect(useCart.getState().lines).toHaveLength(1);
    expect(useCart.getState().lines[0]).toMatchObject({ itemTag: 'No Onion', quantity: 2 });
  });

  test('combo lines serialise as isCombo + comboItems', () => {
    const combo = buildComboDraft(comboSlots(catalog.categories), { main: chicken, side: fries, beverage: coffee })!;
    useCart.getState().add(combo, capOf);
    expect(toOrderLines(useCart.getState().lines)).toEqual([
      {
        quantity: 1,
        isCombo: true,
        comboItems: [
          { menuItemId: 102, quantity: 1 },
          { menuItemId: 201, quantity: 1 },
          { menuItemId: 301, quantity: 1 },
        ],
        tag: '',
      },
    ]);
    // v3.0 AppLineIn: `modifiers` is the kiosk object and `tag` a plain string — never send either wrongly.
    const wire = JSON.stringify(toOrderLines(useCart.getState().lines));
    expect(wire).not.toContain('"modifiers"');
    expect(wire).not.toContain('null');
  });
});

describe('cart store — idempotent clientOrderId', () => {
  test('stays the same across retries and rotates only when the cart changes', () => {
    useCart.getState().add(draftFor(coffee), capOf);
    const first = useCart.getState().ensureClientOrderId();
    expect(first).toMatch(/^[0-9a-f-]{36}$/);
    expect(useCart.getState().ensureClientOrderId()).toBe(first);
    expect(useCart.getState().ensureClientOrderId()).toBe(first);
    useCart.getState().add(draftFor(fries), capOf);
    expect(useCart.getState().clientOrderId).toBeNull();
    const second = useCart.getState().ensureClientOrderId();
    expect(second).not.toBe(first);
    useCart.getState().setOfferCode('appfirst');
    expect(useCart.getState().offerCode).toBe('APPFIRST');
    expect(useCart.getState().clientOrderId).toBeNull();
  });

  test('switching branch clears the cart', () => {
    useCart.getState().add(draftFor(coffee), capOf);
    useCart.getState().bindStore('VEL');
    expect(useCart.getState()).toMatchObject({ storeCode: 'VEL', lines: [] });
  });
});

describe('menu domain', () => {
  test('live stock badges: Only 3 left, Sold Out and IST dayparting', () => {
    const [sandos, , , desserts] = catalog.categories;
    expect(stockLabel(availabilityOf(paneer, sandos, 14))).toBe('Only 3 left');
    expect(stockLabel(availabilityOf(soldOutNachos, sandos, 14))).toBe('Sold Out');
    const brownie = catalog.items.find((i) => i.id === 401)!;
    expect(stockLabel(availabilityOf(brownie, desserts, 14))).toBe('Available at 5 PM');
    expect(availabilityOf(brownie, desserts, 18).kind).toBe('available');
    // Windows that wrap midnight (22 → 2).
    expect(availabilityOf({ ...coffee, availableFromHour: 22, availableToHour: 2 }, undefined, 1).kind).toBe('available');
  });

  test('required modifier groups are enforced', () => {
    expect(validateModifiers(paneer, [])).toMatchObject({ ok: false, groupId: 1 });
    expect(validateModifiers(paneer, SOURDOUGH)).toEqual({ ok: true });
    expect(validateModifiers(paneer, [...SOURDOUGH, { groupId: 2, optionId: 21 }, { groupId: 2, optionId: 22 }, { groupId: 2, optionId: 23 }])).toMatchObject({ ok: false, groupId: 2 });
  });

  test('combo builder: 3 categories, min(₹65, 25%) and a live progress prompt', () => {
    const slots = comboSlots(catalog.categories);
    expect(slots.map((s) => [s.key, s.categoryId])).toEqual([
      ['main', 10],
      ['side', 20],
      ['beverage', 30],
    ]);
    expect(comboDiscountPreview(160)).toBe(40);
    expect(comboDiscountPreview(400)).toBe(65);
    expect(comboProgress(slots, { main: paneer, side: fries }).message).toBe('Add 1 Beverage to unlock ₹65 off');
    const done = comboProgress(slots, { main: paneer, side: fries, beverage: coffee });
    expect(done).toMatchObject({ complete: true, itemsTotal: 417, discount: 65 });
  });

  test('reorder re-checks live stock and skips unavailable dishes', () => {
    const order = makeOrder({
      items: [
        makeLine({ menuItemId: 101, quantity: 5, totalPrice: 945, modifiers: mods({ selectedFlavor: 'Sourdough' }), itemTag: 'For Mom' }),
        makeLine({ menuItemId: 202, name: 'Loaded Nachos', unitPrice: 159, totalPrice: 159 }),
        makeLine({ menuItemId: 999, name: 'Retired Dish', unitPrice: 99, totalPrice: 99 }),
      ],
    });
    const plan = planReorder(order, catalog.items, catalog.categories, [], 14);
    expect(plan.drafts).toHaveLength(1);
    expect(plan.drafts[0]).toMatchObject({ menuItemId: 101, quantity: 3, itemTag: 'For Mom', modifiers: SOURDOUGH });
    expect(plan.skipped.map((s) => s.name)).toEqual(['Loaded Nachos', 'Retired Dish']);
  });
});
