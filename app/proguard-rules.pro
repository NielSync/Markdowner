# Converter libraries parse untrusted HTML; keep their entry points intact.
-keep class io.github.furstenheim.** { *; }
-keep class net.dankito.readability4j.** { *; }
-dontwarn org.jsoup.**
-dontwarn net.dankito.readability4j.**
# slf4j API references optional JDK14 bindings that never exist on Android.
-dontwarn org.slf4j.impl.StaticLoggerBinder
# Markwon's optional SVG decoder needs AndroidSVG, which we don't ship;
# raster images (png/jpg/webp) render normally. GIF needs the android-gif-
# drawable lib (also not shipped) — static images work without them.
-dontwarn com.caverock.androidsvg.**
-dontwarn pl.droidsonroids.gif.GifDrawable
