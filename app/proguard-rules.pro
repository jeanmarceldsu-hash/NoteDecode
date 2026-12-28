# ONNX Runtime uses JNI and reflective/native bindings. Keep its API intact
# while allowing R8 to shrink unused application and AndroidX code.
-keep class ai.onnxruntime.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
