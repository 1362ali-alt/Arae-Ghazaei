# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to rules specified
# in /Users/.../build-tools/.../proguard-android.txt

-keep class androidx.appcompat.** { *; }
-keep class com.google.android.material.** { *; }
-keep class androidx.recyclerview.** { *; }
-keep class androidx.cardview.** { *; }

-dontwarn androidx.**
-dontwarn com.google.android.material.**
