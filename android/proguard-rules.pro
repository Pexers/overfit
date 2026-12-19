# R8 release size optimizations (flatten obfuscated package prefixes, broaden inlining, strip verbose logs).
-repackageclasses ''
-allowaccessmodification

-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}
