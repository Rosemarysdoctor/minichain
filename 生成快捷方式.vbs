' 生成 MiniChain 快捷方式（双击运行一次即可）
' 会在本文件夹下创建「一键启动.lnk」和「停止服务.lnk」
Option Explicit

Dim root, ws, lnk
root = CreateObject("Scripting.FileSystemObject").GetParentFolderName(WScript.ScriptFullName)
Set ws = CreateObject("WScript.Shell")

' 一键启动
Set lnk = ws.CreateShortcut(root & "\一键启动.lnk")
lnk.TargetPath = root & "\start.bat"
lnk.WorkingDirectory = root
lnk.IconLocation = "C:\Windows\System32\shell32.dll,14"
lnk.Description = "MiniChain 一键启动全部服务"
lnk.Save

' 停止服务
Set lnk = ws.CreateShortcut(root & "\停止服务.lnk")
lnk.TargetPath = root & "\stop.bat"
lnk.WorkingDirectory = root
lnk.IconLocation = "C:\Windows\System32\shell32.dll,27"
lnk.Description = "MiniChain 停止全部服务"
lnk.Save

MsgBox "快捷方式已创建：" & vbCrLf & "一键启动.lnk" & vbCrLf & "停止服务.lnk", vbInformation, "MiniChain"
