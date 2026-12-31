# Namen behalten, damit Fehlerberichte lesbar bleiben
-dontobfuscate
# Der native Scanner greift über JNI auf diese Klassen zu
-keep class zxingcpp.** { *; }
