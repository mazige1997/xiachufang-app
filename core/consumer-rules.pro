# JNA / UniFFI：通过反射加载 libxcf_core.so 与生成的绑定，必须整体保留。
# 该文件经 consumerProguardFiles 自动套用到 :app / :tv 的 release 缩减。
-keep class com.sun.jna.** { *; }
-keep class com.xcf.kitchen.core.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-dontwarn java.awt.**
-dontwarn javax.swing.**

# androidx / kotlin 标准自带的 consumer rules 已覆盖其余依赖
