# Reglas de optimización y reducción de R8 para Agenda

# 1. Atributos esenciales para reflexión, genéricos y anotaciones
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, SourceFile, LineNumberTable

# 2. Preservar nombres de fuentes y líneas para reportes de errores en Play Console
-renamesourcefileattribute SourceFile

# 3. Modelos de datos (POJOs) usados por Gson y Firestore
# Preservamos las clases completas para evitar problemas de serialización
-keep class com.pixelfox.agenda.Reminder { *; }
-keep class com.pixelfox.agenda.Note { *; }
-keep class com.pixelfox.agenda.ClassItem { *; }
-keep class com.pixelfox.agenda.ClassItem$* { *; }
-keep class com.pixelfox.agenda.Group { *; }
-keep class com.pixelfox.agenda.GroupPost { *; }
-keep class com.pixelfox.agenda.GroupPost$* { *; }
-keep class com.pixelfox.agenda.BackupData { *; }
-keep class com.pixelfox.agenda.CalendarDay { *; }
-keep class com.pixelfox.agenda.CalendarDay$EventPosition { *; }
-keepclassmembers enum com.pixelfox.agenda.CalendarDay$EventPosition { *; }
-keep class com.pixelfox.agenda.AppNotification { *; }
-keep class com.pixelfox.agenda.AppNotification$Type { *; }
-keepclassmembers enum com.pixelfox.agenda.AppNotification$Type { *; }

# Preservar el sistema de resiliencia y códigos de error para que funcione con R8
-keep class com.pixelfox.agenda.utils.ErrorCode { *; }
-keepclassmembers enum com.pixelfox.agenda.utils.ErrorCode { *; }
-keep class com.pixelfox.agenda.utils.GlobalCrashHandler { *; }
-keep class com.pixelfox.agenda.utils.SafeRunner { *; }
-keep class com.pixelfox.agenda.utils.ErrorDialogHelper { *; }
-keep class com.pixelfox.agenda.utils.ErrorActivity { *; }

# Preservar constructores públicos sin argumentos para Firestore/Gson en cualquier modelo potencial
-keepclassmembers class com.pixelfox.agenda.** {
    public <init>();
    public <init>(...);
}

# Preservar cualquier clase o miembro anotado con @Keep o anotaciones de Firestore
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

-keepattributes *Annotation*
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep @com.google.firebase.firestore.PropertyName class * { *; }

# 4. Reglas robustas para Gson
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * extends com.google.gson.reflect.TypeToken { *; }

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-dontwarn com.google.gson.**

# 5. Glide AppGlideModule
-keep public class * extends com.bumptech.glide.module.AppGlideModule
-keep class com.pixelfox.agenda.MyAppGlideModule { *; }
-keep class com.bumptech.glide.GeneratedAppGlideModuleImpl { *; }

# 6. Firebase / Firestore adicionales
-dontwarn com.google.firebase.firestore.**
-keep class com.google.firebase.firestore.** { *; }

# 7. Remover logs de depuración (Log.d y Log.v) automáticamente en builds release
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
