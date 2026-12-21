# kotlinx-datetime mentions java.time.zone.ZoneRulesProvider only in JvmTimeZone.toString();
# the class is not part of the Android SDK.
-dontwarn java.time.zone.ZoneRulesProvider
