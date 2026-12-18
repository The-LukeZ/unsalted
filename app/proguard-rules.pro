# JAudioTagger builds tag frames and bodies by class name and is a desktop library: keep it whole.
-keep class org.jaudiotagger.** { *; }

# Desktop-only classes it references (artwork image decoding), absent on Android and never called.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
