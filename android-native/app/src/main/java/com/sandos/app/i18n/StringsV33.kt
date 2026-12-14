package com.sandos.app.i18n

/** v3.3.0 bilingual English & Chennai Tamil copy for Google Maps, the map address picker and Razorpay UPI checkout. */
val v33Strings: Map<String, Pair<String, String>> = mapOf(
    // Payment methods as stored on an order
    "pay.ONLINE_CARD" to ("Card" to "கார்டு"),
    "pay.WALLET" to ("Sandos wallet" to "சாண்டோஸ் வாலெட்"),
    "pay.other" to ("Other" to "மற்றவை"),
    "pay.option.ONLINE_UPI" to ("UPI / Razorpay" to "UPI / Razorpay"),
    "pay.option.ONLINE_UPI.sub" to ("GPay, PhonePe, Paytm, BHIM or card" to "GPay, PhonePe, Paytm, BHIM அல்லது கார்டு"),
    "pay.option.COD.sub" to ("Pay the rider in cash or UPI at your door" to "வீட்டு வாசல்ல ரைடர்கிட்ட பணம் அல்லது UPI"),
    "pay.option.PAY_AT_PICKUP.sub" to ("Pay at the counter when you collect" to "வாங்கும்போது கவுண்டர்ல செலுத்துங்க"),

    // Razorpay checkout
    "razorpay.testMode" to ("Test mode" to "சோதனை முறை"),
    "razorpay.unavailable" to ("Online payment is not available right now. Please choose cash." to "ஆன்லைன் பேமெண்ட் இப்போ இல்ல. பணமா செலுத்துங்க."),
    "razorpay.placing" to ("Placing your order…" to "ஆர்டர் போடுறோம்…"),
    "razorpay.opening" to ("Opening secure UPI payment…" to "பாதுகாப்பான UPI பேமெண்ட் திறக்குது…"),
    "razorpay.verifying" to ("Confirming your payment…" to "பேமெண்டை உறுதி பண்றோம்…"),
    "razorpay.title" to ("Payment not completed" to "பேமெண்ட் முடியல"),
    "razorpay.cancelled" to ("You closed the payment. Your cart is safe — try again or pay with cash." to "பேமெண்டை மூடிட்டீங்க. கார்ட் அப்படியே இருக்கு — மறுபடி முயற்சி பண்ணுங்க அல்லது பணமா செலுத்துங்க."),
    "razorpay.failed" to ("The payment didn't go through. Your cart is safe." to "பேமெண்ட் போகல. உங்க கார்ட் அப்படியே இருக்கு."),
    "razorpay.unverified" to ("We couldn't confirm the payment yet. If money left your account, it will be confirmed or refunded." to "பேமெண்டை இன்னும் உறுதி பண்ண முடியல. பணம் போயிருந்தா உறுதியாகும் அல்லது திரும்ப வரும்."),
    "razorpay.notStarted" to ("We couldn't start the payment. Your cart is safe." to "பேமெண்டை தொடங்க முடியல. உங்க கார்ட் அப்படியே இருக்கு."),
    "razorpay.retry" to ("Try UPI again" to "மறுபடி UPI முயற்சி"),
    "razorpay.switchCash" to ("Pay with cash instead" to "பதிலா பணமா செலுத்து"),
    "razorpay.switchCounter" to ("Pay at counter instead" to "பதிலா கவுண்டர்ல செலுத்து"),
    "razorpay.signInTitle" to ("Sign in to pay via UPI" to "UPI-ல செலுத்த உள்நுழையுங்க"),
    "razorpay.signInNeeded" to ("UPI payments are linked to your Sandos account. Sign in with a quick OTP — your cart stays as it is and payment continues right after." to "UPI பேமெண்ட் உங்க சாண்டோஸ் கணக்கோட இணைஞ்சது. ஒரு OTP-ல உள்நுழையுங்க — கார்ட் அப்படியே இருக்கும், உடனே பேமெண்ட் தொடரும்."),
    "razorpay.signInToPay" to ("Sign in with OTP to pay via UPI" to "OTP-ல உள்நுழைஞ்சு UPI-ல செலுத்து"),
    "razorpay.close" to ("Keep my cart" to "கார்ட் வெச்சுக்கோ"),
    "tracker.paidVia" to ("Paid via {method}" to "{method} மூலம் செலுத்தியாச்சு"),
    "tracker.payDue" to ("To pay: {method}" to "செலுத்த வேண்டியது: {method}"),
    "checkout.payUpi" to ("Pay {total} via UPI" to "{total} UPI-ல செலுத்து"),

    // Native Google map on the tracker
    "map.kitchen" to ("Kitchen" to "கிச்சன்"),
    "map.drop" to ("Drop" to "டெலிவரி இடம்"),
    "map.rider" to ("Rider" to "ரைடர்"),
    "map.roadRoute" to ("{km} km by road" to "சாலை வழி {km} கிமீ"),
    "map.straightRoute" to ("Approximate route" to "தோராயமான வழி"),

    // Map address picker
    "picker.open" to ("Pick on map" to "மேப்ல தேர்ந்தெடு"),
    "picker.title" to ("Set delivery location" to "டெலிவரி இடத்தை அமை"),
    "picker.search" to ("Search area, street or landmark" to "பகுதி, தெரு அல்லது அடையாளம் தேடுங்க"),
    "picker.hint" to ("Move the map to place the pin on your door" to "பின்னை உங்க வாசல்ல வைக்க மேப்பை நகர்த்துங்க"),
    "picker.locating" to ("Finding the address…" to "முகவரியை தேடுறோம்…"),
    "picker.confirm" to ("Use this location" to "இந்த இடத்தை பயன்படுத்து"),
    "picker.noResults" to ("No matching places" to "பொருந்தும் இடம் இல்ல"),
    "picker.searchOff" to ("Address search is unavailable right now" to "முகவரி தேடல் இப்போ இல்ல"),
    "picker.error" to ("Couldn't read this spot — nudge the pin a little" to "இந்த இடத்தை படிக்க முடியல — பின்னை கொஞ்சம் நகர்த்துங்க"),
    "picker.noMap" to ("Search for your area to set the pin" to "பின் வைக்க உங்க பகுதியை தேடுங்க"),
)
