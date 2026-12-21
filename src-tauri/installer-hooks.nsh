!macro NSIS_HOOK_PREINSTALL
  nsExec::Exec 'taskkill /F /IM tsunagu.exe /T'
  Pop $0
  nsExec::Exec 'taskkill /F /IM ShioriX.exe /T'
  Pop $0
  Sleep 500
!macroend

!macro NSIS_HOOK_PREUNINSTALL
  nsExec::Exec 'taskkill /F /IM tsunagu.exe /T'
  Pop $0
  nsExec::Exec 'taskkill /F /IM ShioriX.exe /T'
  Pop $0
  Sleep 500
  nsExec::Exec 'netsh advfirewall firewall show rule name="ShioriX Sync"'
  Pop $0
  ${If} $0 = 0
  ${AndIf} $UpdateMode != 1
    ExecShellWait "runas" "netsh" 'advfirewall firewall delete rule name="ShioriX Sync"' SW_HIDE
  ${EndIf}
!macroend
