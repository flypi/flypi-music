@echo off
set "APP=%~dp0"
set "VLC_PLUGIN_PATH=%APP%vlc\plugins"
start "" "%APP%runtime\bin\javaw.exe" -Xmx256m -XX:+UseSerialGC -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 "-Djna.library.path=%APP%vlc" -cp "%APP%lib\*" flypi.MainKt
