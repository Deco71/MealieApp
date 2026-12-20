-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# kotlinx-datetime mentions java.time.zone.ZoneRulesProvider only in JvmTimeZone.toString();
# the class is not part of the Android SDK.
-dontwarn java.time.zone.ZoneRulesProvider
