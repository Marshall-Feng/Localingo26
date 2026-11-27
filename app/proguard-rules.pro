# proguard-rules.pro: the keep rules of the release build. The release build runs R8, which removes the code nothing uses, renames the rest and
# removes the resources nothing uses (app/build.gradle.kts: isMinifyEnabled and isShrinkResources). R8 cannot see what is reached by a name from
# outside the Kotlin and Java code, so that must be kept by a rule. A debug build runs no shrinker and reads none of this.
#
# What the app itself needs is found by the Android build without a rule: the classes named in the manifest and in the layouts (the activity, the
# receivers, the views of the layouts) are kept by the rules that aapt2 writes from those files. The dependencies of LiteRT-LM that look things up by
# name (gson, kotlin-reflect, kotlinx-coroutines) bring their own rules in their jars, and R8 reads them. What is left is LiteRT-LM itself.

# LiteRT-LM, the engine that runs a model on the phone. Its native library (liblitertlm_jni.so) finds Java classes, fields and methods by their
# names (the result and the progress classes, the exception, the input data classes, the callbacks), and a name that R8 changed or removed makes
# the native code fail when it runs. The whole package is kept as it is, with its members. The engine is not offered to learners yet and cannot be
# tried in a release build, so this rule is as wide as it can be (it costs a few hundred kilobytes); narrow it only after a run on a phone.
-keep class com.google.ai.edge.litertlm.** { *; }

# The type information that reflection reads (gson reads the generic types of fields, kotlin-reflect the Kotlin metadata). Without these a library
# that reads a field's type finds none.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep class kotlin.Metadata { *; }
