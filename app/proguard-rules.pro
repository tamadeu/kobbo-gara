# O GeckoView usa reflexão e JNI entre Java e o motor nativo; mantém tudo dele.
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.gecko.** { *; }
-dontwarn org.mozilla.**

# Mensagens das extensões chegam como org.json.
-keep class org.json.** { *; }
