# JNI: native method names must match the C symbols (Java_com_jyotishcalc_engine_SwissEph_*).
-keep class com.jyotishcalc.engine.SwissEph { native <methods>; }
-keepclasseswithmembernames class * { native <methods>; }
