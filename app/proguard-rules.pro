# Add project specific ProGuard rules here.

# Sherpa-ONNX: native-методы ищут классы по имени (JNI).
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Ktor IntellijIdeaDebugDetector трогает java.lang.management.* только на JVM-дебаге;
# на Android класс недоступен, детектор обёрнут в try/catch — предупреждение глушим.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
