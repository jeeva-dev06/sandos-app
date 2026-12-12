# Sandos Backend v4.5 Optional Extension Contract

`SandosCustomer v3.0.0` is 100% compatible with **`sandos-backend v4.4.1`** out of the box. Every new endpoint below is treated by the Android client as progressive enhancement: if the server returns `404` or `405`, the client falls back cleanly to local `DataStore` persistence and deterministic offline behavior without blocking the customer.

## 1. Scratch Card & Retention (`#30`, `#31`, `#32`, `#36`, `#41`)

### Claim Post-Order Scratch Card (`#30`)
- **Endpoint:** `POST /api/v1/app/orders/{id}/scratch`
- **Response (`200 OK`):**
```json
{
  "title": "Free Spicy Fries",
  "title_ta": "இலவச ஸ்பைசி ஃப்ரைஸ்",
  "code": "SCRATCH14",
  "expires_days": 7
}
```

### Digital Stamp Card (`#31`)
- **Get Progress:** `GET /api/v1/app/stamps`
```json
{
  "stamps": 4,
  "target": 5,
  "redeemed_count": 1
}
```
- **Claim 6th Free Sando:** `POST /api/v1/app/stamps/claim`
```json
{
  "claimed": true,
  "voucher_code": "STAMPFREE6"
}
```

### Box QR Direct Bonus Claim (`#32`)
- **Endpoint:** `POST /api/v1/app/box-qr/claim`
- **Request:**
```json
{
  "code": "SANDOS-DIRECT-50"
}
```
- **Response (`200 OK`):**
```json
{
  "credited": true,
  "bonus_amount": 50.0,
  "code": "DIRECT50",
  "message": "₹50 Direct Bonus unlocked"
}
```

### Taste Lab Community Voting (`#36`)
- **Endpoint:** `POST /api/v1/app/taste-lab/vote`
- **Request:**
```json
{
  "dish_id": "chettinad_pepper_sando"
}
```
- **Response (`200 OK`):**
```json
{
  "recorded": true,
  "tallies": {
    "chettinad_pepper_sando": 148,
    "filter_kaapi_tiramisu": 112,
    "karuveppilai_chicken_wrap": 96
  }
}
```

### 100% Direct Rider Tip (`#41`)
- **Endpoint:** `POST /api/v1/app/orders/{id}/tip`
- **Request:**
```json
{
  "amount": 30.0
}
```

---

## 2. Hyper-Local, B2B & Trust Extensions (`#42`, `#48`, `#52`, `#53`)

### Office Lunch Subscription Sync (`#42`)
- **Endpoint:** `POST /api/v1/app/lunch-subscriptions`
- **Request:**
```json
{
  "enabled": true,
  "slot_label": "12:30 PM",
  "dish_id": 12,
  "dish_name": "Crispy Chicken Sando",
  "address_label": "Work",
  "skipped_iso_date": "2026-12-14"
}
```
- **Response (`200 OK`):**
```json
{
  "synced": true,
  "status": "ACTIVE"
}
```

### Dine-In Open Running Tab Settlement (`#48`)
- **Endpoint:** `POST /api/v1/app/orders/{id}/settle-tab`
- **Response (`200 OK`):**
```json
{
  "settled": true,
  "order_id": 409,
  "message": "Server notified to bring final table bill"
}
```

### Live Kitchen Hygiene & Shift Chef Proof (`#52`)
- **Endpoint:** `GET /api/v1/app/hygiene?store_code=ANNA`
- **Response (`200 OK`):**
```json
{
  "fssai_license": "12423008001942",
  "sanitized_at_ist": "2:30 PM IST",
  "oil_changed_at_ist": "12:00 PM IST",
  "shift_chef": "Chef Karthik Sundaram",
  "hygiene_score": 99
}
```

### Digital Gift Vouchers (`#53`)
- **Purchase Voucher:** `POST /api/v1/app/vouchers/purchase`
```json
{
  "amount": 500.0,
  "recipient_name": "Priya",
  "message": "Enjoy lunch!"
}
```
  **Response:**
```json
{
  "code": "SND-GIFT-4821",
  "amount": 500.0
}
```
- **Redeem Voucher:** `POST /api/v1/app/vouchers/redeem`
```json
{
  "code": "SND-GIFT-4821"
}
```
  **Response:**
```json
{
  "redeemed": true,
  "amount": 500.0,
  "wallet_balance": 750.0
}
```
