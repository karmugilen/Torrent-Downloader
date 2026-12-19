-keep class kar.torrentdownloader.EngineHost { *; }
-keep class kar.torrentdownloader.WebtorApp { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

