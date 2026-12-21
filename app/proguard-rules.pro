# Protobuf (GTFS-Realtime bindings) uses reflection on generated message classes.
-keep class com.google.transit.realtime.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageV3 { *; }
-dontwarn com.google.protobuf.**
