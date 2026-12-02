' Starts MultiMonitor without a console window.
Set sh = CreateObject("WScript.Shell")
dir = CreateObject("Scripting.FileSystemObject").GetParentFolderName(WScript.ScriptFullName)
sh.CurrentDirectory = dir
sh.Run """" & dir & "\runtime\bin\javaw.exe"" -Xmx512m -cp """ & dir & "\lib\*"" app.multimonitor.desktop.MainKt", 0, False
