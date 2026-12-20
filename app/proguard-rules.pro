# Nuvora Boost R8 / ProGuard configuration
# Zero reflection-based JSON/network libraries are used.
# Room and DataStore ship consumer rules via AndroidX artifacts.

-dontwarn java.lang.invoke.StringConcatFactory

# Keep domain models clean for debugging stacktraces if needed without preventing shrinking
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
