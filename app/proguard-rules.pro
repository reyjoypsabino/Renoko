# Keep Firestore data models and serialized reminder alarms intact when R8 minification is enabled
-keep class com.renoko.app.data.** { *; }
-keep class com.renoko.app.notifications.** { *; }
