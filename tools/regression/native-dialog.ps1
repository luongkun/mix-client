param([int]$OwnerPid, [string]$AppExecutable, [ValidateSet('Restore','Cancel')][string]$Button)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName UIAutomationClient
Add-Type -AssemblyName UIAutomationTypes
Add-Type @'
using System;
using System.Text;
using System.Runtime.InteropServices;
public static class MixQaDialog {
  delegate bool EnumProc(IntPtr h, IntPtr p);
  [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc f, IntPtr p);
  [DllImport("user32.dll")] static extern bool EnumChildWindows(IntPtr h, EnumProc f, IntPtr p);
  [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] static extern bool PostMessage(IntPtr h, uint msg, IntPtr w, IntPtr l);
  public static bool Click(int owner, string text) {
    bool clicked = false;
    EnumWindows((window, p) => {
      uint pid; GetWindowThreadProcessId(window, out pid);
      if (pid != owner) return true;
      EnumChildWindows(window, (child, q) => {
        var value = new StringBuilder(512); GetWindowText(child, value, value.Capacity);
        if (value.ToString().Replace("&", "") == text) {
          clicked = PostMessage(child, 0x00F5, IntPtr.Zero, IntPtr.Zero); return false;
        }
        return true;
      }, IntPtr.Zero);
      return !clicked;
    }, IntPtr.Zero);
    return clicked;
  }
}
'@
$root = [System.Windows.Automation.AutomationElement]::RootElement
$owner = New-Object System.Windows.Automation.PropertyCondition([System.Windows.Automation.AutomationElement]::ProcessIdProperty, $OwnerPid)
$buttonType = New-Object System.Windows.Automation.PropertyCondition([System.Windows.Automation.AutomationElement]::ControlTypeProperty, [System.Windows.Automation.ControlType]::Button)
$deadline = [DateTime]::UtcNow.AddSeconds(25)
while ([DateTime]::UtcNow -lt $deadline) {
  $owned = @($OwnerPid)
  if ($AppExecutable) { $owned += @(Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -eq $AppExecutable } | ForEach-Object { [int]$_.ProcessId }) }
  foreach ($processId in $owned) {
    if ([MixQaDialog]::Click($processId, $Button)) { Write-Output "Clicked owned native dialog: $Button (PID $processId)"; exit 0 }
  }
  $windows = $root.FindAll([System.Windows.Automation.TreeScope]::Children, $owner)
  foreach ($window in $windows) {
    $buttons = $window.FindAll([System.Windows.Automation.TreeScope]::Descendants, $buttonType)
    foreach ($item in $buttons) {
      if ($item.Current.Name.Replace('&', '') -eq $Button) {
        $invoke = $item.GetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern)
        $invoke.Invoke()
        Write-Output "Invoked owned restore dialog button: $Button"
        exit 0
      }
    }
  }
  Start-Sleep -Milliseconds 100
}
throw "Owned restore dialog button not found: $Button (PID $OwnerPid)"
