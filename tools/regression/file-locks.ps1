param([Parameter(Mandatory=$true)][string]$Path)
$ErrorActionPreference = 'Stop'
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class MixFileLocks {
  [StructLayout(LayoutKind.Sequential)] struct UniqueProcess { public int pid; public System.Runtime.InteropServices.ComTypes.FILETIME time; }
  [StructLayout(LayoutKind.Sequential, CharSet=CharSet.Unicode)] struct Info {
    public UniqueProcess process;
    [MarshalAs(UnmanagedType.ByValTStr, SizeConst=256)] public string app;
    [MarshalAs(UnmanagedType.ByValTStr, SizeConst=64)] public string service;
    public int type; public uint status; public uint session; [MarshalAs(UnmanagedType.Bool)] public bool restartable;
  }
  [DllImport("rstrtmgr.dll", CharSet=CharSet.Unicode)] static extern int RmStartSession(out uint handle, int flags, string key);
  [DllImport("rstrtmgr.dll", CharSet=CharSet.Unicode)] static extern int RmRegisterResources(uint handle, uint count, string[] files, uint n, IntPtr apps, uint s, IntPtr services);
  [DllImport("rstrtmgr.dll")] static extern int RmGetList(uint handle, out uint needed, ref uint count, [In,Out] Info[] infos, ref uint reasons);
  [DllImport("rstrtmgr.dll")] static extern int RmEndSession(uint handle);
  public static string[] Query(string path) {
    uint handle; int error = RmStartSession(out handle, 0, Guid.NewGuid().ToString("N"));
    if (error != 0) throw new Exception("RmStartSession " + error);
    try {
      error = RmRegisterResources(handle, 1, new[]{path}, 0, IntPtr.Zero, 0, IntPtr.Zero);
      if (error != 0) throw new Exception("RmRegisterResources " + error);
      uint needed, count = 0, reasons = 0;
      error = RmGetList(handle, out needed, ref count, null, ref reasons);
      if (error == 0) return new string[0];
      if (error != 234) throw new Exception("RmGetList " + error);
      var infos = new Info[needed]; count = needed;
      error = RmGetList(handle, out needed, ref count, infos, ref reasons);
      if (error != 0) throw new Exception("RmGetList " + error);
      var result = new string[count];
      for (int i = 0; i < count; i++) result[i] = infos[i].process.pid + " " + infos[i].app;
      return result;
    } finally { RmEndSession(handle); }
  }
}
'@
[MixFileLocks]::Query($Path)
