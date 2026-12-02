# Règles R8 d'Orbit. AndroidX (Room, WorkManager, Compose, Glance…), OkHttp et
# Firebase embarquent leurs propres règles consommateur ; on ne garde ici que
# ce qui dépend de notre code.

# Numéros de ligne lisibles dans les traces de crash.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- kotlinx.serialization ---------------------------------------------------
# Serializers générés de nos classes @Serializable (accès par réflexion via
# serializer<T>() / Companion).
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-if @kotlinx.serialization.Serializable class io.karelisio.orbit.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class io.karelisio.orbit.** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class io.karelisio.orbit.**
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Room ----------------------------------------------------------------------
# Implémentations générées (<Database>_Impl) instanciées par réflexion.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }

# --- Glance (widgets) ----------------------------------------------------------
# Les ActionCallback sont instanciés par réflexion (nom de classe gardé dans le
# PendingIntent) : la règle de glance-appwidget ne garde pas leur constructeur
# en mode complet R8.
-keep class * extends androidx.glance.appwidget.action.ActionCallback { <init>(); }

# OkHttp : avertissements sur des plateformes TLS optionnelles absentes.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
