# R8 rules for the release build. verifyReleaseConfig checks the rules below, verifyR8Output checks
# the result in mapping.txt: when you add a class that is reached by name, add it to both.

# Readable crash traces: keep file names and line numbers, hide the real file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Glance creates the widget's ActionCallback by class name (actionRunCallback<ToggleTaskAction>()).
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# AppFunctions (KSP-generated inventory, factories and the @AppFunctionSerializable CreatedTask) are
# found by name by the platform; the package is small, so keep all of it.
-keep class com.adamfoerster.mdhabits.appfunctions.** { *; }

# Type-safe navigation looks up each route's serializer from its KClass at runtime.
-keep @kotlinx.serialization.Serializable class com.adamfoerster.mdhabits.ui.navigation.** { *; }
-keep class com.adamfoerster.mdhabits.ui.navigation.**$Companion { *; }
-keep class com.adamfoerster.mdhabits.ui.navigation.**$$serializer { *; }

# work-runtime 2.7.1 / room-runtime 2.2.5 ship `-keep class * extends X` rules without members. Under R8 full
# mode that keeps the class but drops its no-arg constructor, and WorkManager creates both by reflection:
# WorkDatabase_Impl (Room) at process start, and the InputMergers (OverwritingInputMerger) when a worker runs.
# Without the constructor the app crashes at launch and the widget never renders.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
