# Правила R8 для release-збірки BatteryStorage (практична №27).
# Базові правила — proguard-android-optimize.txt; бібліотеки (Retrofit, Room,
# WorkManager, Compose, DataStore) постачають власні consumer-правила.

# --- Атрибути, потрібні для рефлексії та читабельних стектрейсів ---
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keepattributes SourceFile, LineNumberTable
# Ім’я файлу у стектрейсах замінюємо, але номери рядків лишаємо — розшифровка через mapping.txt
-renamesourcefileattribute SourceFile

# --- Gson: поля моделей читаються рефлексією за іменами ---
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# DTO мережевого шару (практичні №2–3, РГР) — класи й конструктори без перейменування
-keep class com.example.batterystorage.network.** { *; }
-keep class com.example.batterystorage.rgr.data.remote.** { *; }
# Моделі JSON практичної №6 позначені @Keep (androidx.annotation) — додатково страхуємо пакети
-keep class com.example.batterystorage.practice6.files.*Dto { *; }
-keep class com.example.batterystorage.practice6.media.MediaItem { *; }
-keepclassmembers enum com.example.batterystorage.practice6.media.MediaKind { *; }
-keepclassmembers enum com.example.batterystorage.practice4.data.StationStatus { *; }

# Gson TypeToken і generic-адаптери
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory

# --- MPAndroidChart: анімації через рефлексію (ObjectAnimator) ---
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**

# --- Google Maps / Play Services (практична №4) ---
-dontwarn com.google.android.gms.**

# --- Логування: у release прибираємо виклики Log.d/v (менше витоку даних, менший код) ---
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
