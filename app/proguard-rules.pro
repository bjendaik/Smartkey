# Keep hardware integration contract and models intact
-keep interface com.bjendaik.smartkey.integration.SmartkeyHardwareAdapter { *; }
-keep class com.bjendaik.smartkey.device.** { *; }
-keep class com.bjendaik.smartkey.security.** { *; }
