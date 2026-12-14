# Sandos Backend v4.5 Customer Contract

`SandosCustomer v3.1.0` (versionCode 28) is aligned with the locked **`sandos-backend v4.5`** (commit `c7a81dc`).
All JSON below is snake_case, exactly as `backend/app/schemas/v45.py` serialises it; money is a JSON number.

## Error policy

- **Actions** (every `POST` / `PATCH` / `DELETE` the customer triggers) never succeed locally. Any non-2xx reply,
  including `404`/`405`, is shown to the customer with the server's own `detail` text (snackbar and inline), and no
  local state is changed. Typical replies: `400`, `401`, `402`, `403`, `409` (business rule), `422` (validation),
  `429` (code throttle, with `Retry-After`).
- **Loads** (`GET`) treat `404`/`405` as "nothing to show" (no poll open, no lunch plan, no open tab, or an older
  server) and hide the feature. Other failures are kept as an inline error; nothing is invented.
- Rider tips are **Sandos Wallet only**. The app checks the balance before sending and shows "Tipped ✓" only
  after the server confirms with `200`.

## Endpoints (prefix `/api/v1/app`)

| Feature | Method & path | Request body | Response |
|---|---|---|---|
| Scratch card | `POST /orders/{id}/scratch` | – | `title, title_ta, code, expires_days` |
| Stamp card | `GET /stamps` | – | `stamps, target, redeemed_count` |
| Stamp reward | `POST /stamps/claim` | – | `claimed, voucher_code` |
| Box QR bonus | `POST /box-qr/claim` | `code` (e.g. `SANDOS-DIRECT-75`) | `credited, bonus_amount, code, message` |
| Table QR | `GET /table-qr/resolve?code=` | – | `store_code, store_name, table_number` |
| Birthday treat | `POST /birthday/claim` | – | coupon: `code, source, title, title_ta, amount, min_order_amount, expires_at, status` |
| Rewards hub | `GET /rewards-hub` | – | `stamps, coupons[], eco_orders_count, eco_orders_to_next, eco_bonus_points, birthday_claimable` |
| Gift voucher buy | `POST /vouchers/purchase` | `amount` (250/500/1000), `recipient_name`, `message` | `code, amount, share_text, share_text_ta, expires_at` |
| Gift voucher redeem | `POST /vouchers/redeem` | `code` | `redeemed, amount, wallet_balance` |
| My vouchers | `GET /vouchers` | – | list of `code, amount, recipient_name, message, status, expires_at, redeemed_at, created_at` |
| Rider tip | `POST /orders/{id}/tip` | `amount` (10–500, whole rupees), `payment_mode: "WALLET"` | `tipped, order_id, amount, rider_name, wallet_balance` |
| Micro-issue credit | `POST /orders/{id}/micro-issue` | `issue_type`, `affected_item_name`, `description` | `credited, amount, ticket_id, wallet_balance, message` |
| Split settlement | `GET` / `PATCH /orders/{id}/split/settlement` | PATCH: `participant_name, paid` | `order_id, grand_total, collected, pending, participants[]` |
| Dine-in tab | `POST /dine-in-tabs` (201), `GET /dine-in-tabs/current`, `POST /dine-in-tabs/rounds` | `store_code, table_number` / – / `order_id` | `id, store_code, table_number, status, rounds[], taxable_amount, cgst, sgst, grand_total, amount_due, settled_at` |
| Settle tab | `POST /orders/{id}/settle-tab` | – | `settled, order_id, message` |
| Office lunch | `POST` / `GET` / `DELETE /lunch-subscriptions` | `enabled, slot_label, dish_id, dish_name, address_label, skipped_iso_date, store_code` | POST: `synced, status`; GET: plan with `cutoff_hour_ist, next_lunch_on, skip_date, swap_*` |
| Lunch skip / swap | `POST /lunch-subscriptions/skip`, `/swap` | `day` / `day, menu_item_id` | lunch plan |
| Bulk catering | `POST /bulk-catering/quote`, `POST /bulk-catering` (201), `GET /bulk-catering` | `store_code, headcount (≥10), items[{menu_item_id, quantity}]` (+ `event_date, event_slot, company_name, gstin, note`) | quote / request with `discount_percent` (10 % for 10–24, 15 % from 25), `subtotal, discount_amount, gst_amount, estimated_total` |
| Taste Lab | `GET /taste-lab?store_code=`, `POST /taste-lab/vote` | – / `dish_id` | poll with `options[{id, name, name_ta, votes, percent}], my_vote` / `recorded, tallies` |
| Hygiene | `GET /hygiene?store_code=` | – | `fssai_license, sanitized_at_ist, oil_changed_at_ist, shift_chef, hygiene_score` |
| Store live | `GET /store-live?store_code=` | – | `rain{active, surge_amount, banner_message}, happy_hour{…}, night_owl_boxes[]` |

Profile fields used by v4.5 (`GET` / `PATCH /me`, camelCase): `birthMonth` and `birthDay` (sent together),
`allergenLocks`, `ecoOrdersCount`, `completedOrders`.

Night Owl boxes are display-only in v4.5: the app shows them as a branch highlight and offers no add-to-cart.
