# Keep DialLearn data models, services, widgets, and custom views intact
-keep class com.diallearn.app.** { *; }
-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-dontwarn androidx.biometric.**
