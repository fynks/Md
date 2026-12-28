# Md release rules.
# The parser is the heart of the app: keep CommonMark's public node and
# extension classes intact (the parser builds them through its own code paths).
-keep class org.commonmark.** { *; }
-dontwarn org.commonmark.**

# Coil discovers some loaders reflectively; its consumer rules already cover
# the common cases, this only silences optional OkHttp references.
-dontwarn okhttp3.**
-dontwarn okio.**

# Smaller, tidier release artefacts.
-renamesourcefileattribute SourceFile
