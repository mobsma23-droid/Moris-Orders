# Preserve line numbers and anonymized source file info for Play Console crash deobfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve generic signatures, annotations, and inner/enclosing metadata for reflection (Firestore / Coroutines)
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Keep all explicitly @Keep-annotated classes and Firestore model data classes
-keep @androidx.annotation.Keep class * { *; }
-keep class com.example.model.** { *; }

# Keep Android NotificationListenerService subclass used for WhatsApp order capture
-keep class com.example.service.WhatsAppOrderListenerService { *; }

# Keep Firebase Firestore / Auth reflection hooks intact
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
