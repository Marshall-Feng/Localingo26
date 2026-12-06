# proguard-rules.pro: the keep rules of the release build. The release build runs R8, which removes the code nothing
# uses, renames the rest and removes the resources nothing uses (app/build.gradle.kts: isMinifyEnabled and
# isShrinkResources). R8 cannot see what is reached by a name from outside the Kotlin code, so that must be kept by a
# rule. A debug build runs no shrinker and reads none of this.
#
# The activity named in the manifest is kept by the rules the Android build writes from the manifest. Compose and
# kotlinx-coroutines bring their own rules in their libraries, and R8 reads them.

# The two drawables of the Comic and Notebook themes are made by Android from their full class names in
# res/drawable/comic_*.xml and notebook_*.xml, with their empty constructor; R8 must keep both under those names.
-keep class com.localingo.ui.theme.SketchedDrawable { <init>(); }
-keep class com.localingo.ui.theme.SlantedDrawable { <init>(); }
