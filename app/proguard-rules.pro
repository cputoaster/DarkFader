# Add project specific ProGuard / R8 rules here.
# By default, the flags in this file are appended to flags specified
# in the Android SDK ProGuard configuration.

# Keep Bluetooth GATT callbacks intact
-keepclassmembers class com.cputoasters.darkfader.ble.BleHeartRateManager$* {
    *;
}
