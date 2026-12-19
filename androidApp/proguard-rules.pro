# libzenezing registers its natives on this class by name in JNI_OnLoad (engine/jni/jni_bindings.cpp).
-keep class com.pdcraft.zenezing.services.audio.impl.NativeEngine {
    native <methods>;
}
