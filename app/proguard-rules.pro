# Keep ML Kit native & model reflection classes
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# Room entities and DAOs
-keep class com.viluong.screentranslator.data.db.** { *; }
