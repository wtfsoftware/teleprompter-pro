# Add project specific ProGuard rules here.

# Sherpa-ONNX: native-методы ищут классы по имени (JNI).
-keep class com.k2fsa.sherpa.onnx.** { *; }
