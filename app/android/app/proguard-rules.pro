# sherpa-onnx is consumed as a local AAR, so its bundled consumer rules are not applied
# automatically. Its Kotlin wrappers are reached from JNI through exact class and member names.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Lines
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
