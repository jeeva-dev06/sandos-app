# Models are serialised with generated serializers; no extra keep rules are required while minification is off.

# Razorpay Checkout: keep its classes and the JavaScript bridge it calls by reflection.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**
-optimizations !method/inlining/*
-keepclasseswithmembers class * {
    public void onPayment*(...);
}

# Google Maps Compose
-keep class com.google.android.gms.maps.** { *; }
-dontwarn com.google.android.gms.maps.**
