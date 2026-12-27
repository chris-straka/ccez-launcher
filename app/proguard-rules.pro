# UniFFI / JNA: the generated bindings call the Rust core by name.
-keep class uk.ccez.keys.core.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-dontwarn java.awt.**

# The log names menu actions by class (MainActivity's "menu" event): kept
# readable, not "q11".
-keepnames class uk.ccez.launcher.MenuAction
-keepnames class uk.ccez.launcher.MenuAction$*

# WorkManager (the handwriting model's download) builds its Room database by
# reflection; without this a release build stops as it starts.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.** { *; }

# ML Kit finds its parts, and digital ink its own classes, by reflection:
# without these a release build reads no handwriting (debug builds do).
-keep class com.google.mlkit.**.*Registrar { <init>(); }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.vision.digitalink.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_digital_ink** { *; }
