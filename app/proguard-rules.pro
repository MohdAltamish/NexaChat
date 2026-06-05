# Keep crypto classes — security-critical, must not be obfuscated
-keep class org.bouncycastle.** { *; }
-keep class io.jsonwebtoken.** { *; }

# Keep data models (for Gson serialization)
-keep class com.securechat.app.data.model.** { *; }

# Keep Room database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *

# Keep ViewModel classes
-keep class * extends androidx.lifecycle.ViewModel

# Prevent stripping of security-critical annotations
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# Keep Gson TypeToken (needed for generic types)
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Don't warn about BouncyCastle
-dontwarn org.bouncycastle.**
