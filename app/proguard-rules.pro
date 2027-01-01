# R8 rules for the release build.
#
# R8 does not encrypt string constants, so this file cannot hide the API key of a managed
# build; it only shrinks the APK and renames classes so jadx output is harder to read.
#
# Components declared in AndroidManifest.xml (MainActivity, CapAskAccessibilityService) are
# kept automatically by AGP. The explicit rule below only documents that the service name is
# part of the system contract and must not be renamed.

-keep class com.clydecole.capask4ui.service.CapAskAccessibilityService { *; }

# Keep readable crash stack traces. The original source file name is replaced, but line numbers
# stay; `build/outputs/mapping/release/mapping.txt` is required to de-obfuscate a stack trace
# and is overwritten on every release build, so archive it together with each APK.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
