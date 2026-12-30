# Corner Lock for Windows
# Double-click CornerLock.bat to open. Pick 1 to 4 images (animated GIFs move), then either
#   - "Lock for 24 hours", or
#   - "Always on": the corners stay, with no break. After 8 hours unused, the first input starts
#     5 minutes of prayer and the day's readings.
# The images sit in the four corners of every screen, click-through,
# and are relaunched every minute (also after a restart).

param([switch]$Overlay, [switch]$Gate, [switch]$InstallSystem, [switch]$ShortsBlock, [string]$From = '')

# Per-user state folder, or (after "protect every account") one shared folder for the whole PC.
$UserDir = Join-Path $env:LOCALAPPDATA 'CornerLock'
$SysDir  = Join-Path $env:ProgramData 'CornerLock'
$AppDir  = if ($InstallSystem -or (Test-Path -LiteralPath (Join-Path $SysDir 'always.txt'))) { $SysDir } else { $UserDir }
$SystemMode = ($AppDir -eq $SysDir)
$script:SysPrincipal = $null   # set while installing for every account: the task then runs for any user who logs on
$script:InstallError = $null
$LockFile = Join-Path $AppDir 'until.txt'
$AlwaysFile = Join-Path $AppDir 'always.txt'
$Script   = Join-Path $AppDir 'CornerLock.ps1'
$Vbs      = Join-Path $AppDir 'run-overlay.vbs'
$TaskName = 'CornerLock'
$Hours    = 24
$MaxImages = 4
$GateTask    = 'CornerLockGate'
$GateVbs     = Join-Path $AppDir 'run-gate.vbs'
$GateStart   = Join-Path $AppDir 'gate-start.txt'   # UTC time the overlay saw the first input after 8+ hours unused
$GateMinutes = 5
# Shown on the gate to be prayed.
$PadreNostro = 'Padre nostro che sei nei cieli, sia santificato il tuo nome, venga il tuo regno, sia fatta la tua volont' + [char]0xE0 + ' come in cielo cos' + [char]0xEC + ' in terra. Dacci oggi il nostro pane quotidiano e rimetti a noi i nostri debiti come anche noi li rimettiamo ai nostri debitori, e non abbandonarci alla tentazione, ma liberaci dal male. Amen.'
$MenologioUrl = 'https://claude.ai/artifact/DirxjtWFD137rJtQLVvUcS'

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

function Get-LockUntil {
    if (-not (Test-Path $LockFile)) { return $null }
    try {
        $s = (Get-Content -LiteralPath $LockFile -Raw).Trim()
        return [datetime]::Parse($s, [Globalization.CultureInfo]::InvariantCulture,
                                 [Globalization.DateTimeStyles]::RoundtripKind).ToUniversalTime()
    } catch { return $null }
}

function Remove-Lock {
    Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $LockFile -Force -ErrorAction SilentlyContinue
}

function Test-Always { return (Test-Path -LiteralPath $AlwaysFile) }

function Get-IsoToday {
    return (Get-Date).ToString('yyyy-MM-dd', [Globalization.CultureInfo]::InvariantCulture)
}

function Start-Overlay {
    Start-Process -FilePath 'wscript.exe' -ArgumentList "`"$Vbs`""
}

function Get-SavedImages {
    return @(Get-ChildItem -LiteralPath $AppDir -Filter 'image*.dat' -ErrorAction SilentlyContinue |
             Where-Object { $_.Length -gt 0 } | Sort-Object Name | ForEach-Object { $_.FullName })
}

function Format-Left([datetime]$untilUtc) {
    $left = $untilUtc - [datetime]::UtcNow
    if ($left.TotalSeconds -lt 0) { $left = [TimeSpan]::Zero }
    $mins = [int][Math]::Ceiling($left.TotalMinutes)
    return ('{0}h {1}m' -f [int][Math]::Floor($mins / 60), ($mins % 60))
}

# ---------------------------------------------------------------- overlay mode
if ($Overlay) {
    $created = $false
    $mutex = New-Object System.Threading.Mutex($true, 'Local\CornerLockOverlay', [ref]$created)
    if (-not $created) { exit }   # already showing

    $always = Test-Always
    $until = Get-LockUntil
    if (-not $always -and ($until -eq $null -or $until -le [datetime]::UtcNow)) { Remove-Lock; exit }
    $untilTicks = if ($until -ne $null) { $until.Ticks } else { 0 }

    Add-Type -ReferencedAssemblies System.Windows.Forms, System.Drawing -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Diagnostics;
using System.Drawing.Imaging;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace CornerLock
{
    public class CornerForm : Form
    {
        const int WS_EX_LAYERED = 0x80000, WS_EX_TRANSPARENT = 0x20, WS_EX_TOOLWINDOW = 0x80,
                  WS_EX_NOACTIVATE = 0x8000000, WS_EX_TOPMOST = 0x8;

        [StructLayout(LayoutKind.Sequential)] struct POINT { public int x, y; }
        [StructLayout(LayoutKind.Sequential)] struct SIZE { public int cx, cy; }
        [StructLayout(LayoutKind.Sequential, Pack = 1)]
        struct BLENDFUNCTION { public byte BlendOp, BlendFlags, SourceConstantAlpha, AlphaFormat; }

        [DllImport("user32.dll", SetLastError = true)]
        static extern bool UpdateLayeredWindow(IntPtr hwnd, IntPtr hdcDst, ref POINT pptDst, ref SIZE psize,
            IntPtr hdcSrc, ref POINT pprSrc, int crKey, ref BLENDFUNCTION pblend, int dwFlags);
        [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr hWnd);
        [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr hWnd, IntPtr hDC);
        [DllImport("gdi32.dll")] static extern IntPtr CreateCompatibleDC(IntPtr hDC);
        [DllImport("gdi32.dll")] static extern bool DeleteDC(IntPtr hdc);
        [DllImport("gdi32.dll")] static extern IntPtr SelectObject(IntPtr hDC, IntPtr hObject);
        [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr hObject);

        public CornerForm()
        {
            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            TopMost = true;
        }

        protected override CreateParams CreateParams
        {
            get
            {
                CreateParams cp = base.CreateParams;
                cp.ExStyle |= WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE | WS_EX_TOPMOST;
                return cp;
            }
        }

        protected override bool ShowWithoutActivation { get { return true; } }

        public void SetBitmap(Bitmap bmp, int x, int y)
        {
            IntPtr screenDc = GetDC(IntPtr.Zero);
            IntPtr memDc = CreateCompatibleDC(screenDc);
            IntPtr hBmp = IntPtr.Zero, oldBmp = IntPtr.Zero;
            try
            {
                hBmp = bmp.GetHbitmap(Color.FromArgb(0));
                oldBmp = SelectObject(memDc, hBmp);
                SIZE size = new SIZE { cx = bmp.Width, cy = bmp.Height };
                POINT src = new POINT { x = 0, y = 0 };
                POINT dst = new POINT { x = x, y = y };
                BLENDFUNCTION blend = new BLENDFUNCTION { BlendOp = 0, BlendFlags = 0, SourceConstantAlpha = 255, AlphaFormat = 1 };
                UpdateLayeredWindow(Handle, screenDc, ref dst, ref size, memDc, ref src, 0, ref blend, 2);
            }
            finally
            {
                ReleaseDC(IntPtr.Zero, screenDc);
                if (hBmp != IntPtr.Zero) { SelectObject(memDc, oldBmp); DeleteObject(hBmp); }
                DeleteDC(memDc);
            }
        }
    }

    /// <summary>Frames of one image (a still image has one frame), with per-frame delays in ms.</summary>
    public class Anim
    {
        public List<Bitmap> Frames = new List<Bitmap>();
        public List<int> Delays = new List<int>();
    }

    public class Corner
    {
        public CornerForm Form;
        public Anim Anim;
        public Point Pos;
        public int Frame;
        public int Due;
    }

    public static class Overlay
    {
        [DllImport("user32.dll")] static extern bool SetProcessDPIAware();
        [DllImport("user32.dll")]
        static extern bool SetWindowPos(IntPtr hWnd, IntPtr after, int x, int y, int cx, int cy, uint flags);
        static readonly IntPtr HWND_TOPMOST = new IntPtr(-1);
        const uint SWP_NOSIZE = 0x1, SWP_NOMOVE = 0x2, SWP_NOACTIVATE = 0x10;

        const int SourceMaxPx = 256;   // frames are kept at most this big
        const int MaxFrames = 200;

        static readonly List<Corner> corners = new List<Corner>();
        static readonly Dictionary<string, Anim> scaledCache = new Dictionary<string, Anim>();
        static List<Anim> sources = new List<Anim>();
        static string layout;
        static long untilTicks;
        static string imageDir, alwaysFile;
        static bool always;
        static string taskName = "CornerLock";
        static string taskXml;
        static DateTime boostUntil = DateTime.MinValue;
        static CornerForm banner;
        static int tickCount;
        static readonly Dictionary<string, byte[]> snapshot = new Dictionary<string, byte[]>();
        static DateTime lastActiveWrite = DateTime.MinValue;

        [StructLayout(LayoutKind.Sequential)] struct LASTINPUTINFO { public uint cbSize; public uint dwTime; }
        [DllImport("user32.dll")] static extern bool GetLastInputInfo(ref LASTINPUTINFO info);

        // imageDir holds image1.dat .. image4.dat. alwaysFile exists while "always on" is set.
        // untilUtcTicks only matters for the 24-hour lock.
        public static void Run(string imageDirPath, long untilUtcTicks, string alwaysFilePath)
        {
            SetProcessDPIAware();
            imageDir = imageDirPath;
            untilTicks = untilUtcTicks;
            alwaysFile = alwaysFilePath;
            always = !string.IsNullOrEmpty(alwaysFile) && File.Exists(alwaysFile);
            LoadSources();
            if (always)
            {
                SnapshotFiles();
                int code;
                string xml = RunTool("schtasks.exe", "/Query /TN " + taskName + " /XML", out code);
                if (code == 0 && !string.IsNullOrEmpty(xml)) taskXml = xml;
            }
            Build();

            // Housekeeping: end of lock, screen changes, stay on top.
            Timer t = new Timer();
            t.Interval = 2000;
            t.Tick += delegate
            {
                bool over = always ? !File.Exists(alwaysFile) : DateTime.UtcNow.Ticks >= untilTicks;
                if (over)
                {
                    t.Stop();
                    Clear();
                    Application.ExitThread();
                    return;
                }
                if (always) TrackActivity();
                if (always && Guard()) return;
                if (boostUntil != DateTime.MinValue)
                {
                    if (DateTime.UtcNow >= boostUntil) { boostUntil = DateTime.MinValue; CloseBanner(); Build(); return; }
                    ShowBanner();
                }
                if (Layout() != layout) { Build(); return; }
                foreach (Corner c in corners)
                    SetWindowPos(c.Form.Handle, HWND_TOPMOST, 0, 0, 0, 0, SWP_NOMOVE | SWP_NOSIZE | SWP_NOACTIVATE);
            };
            t.Start();

            // Animation: each corner advances on its own GIF timing.
            Timer anim = new Timer();
            anim.Interval = 30;
            anim.Tick += delegate { Animate(); };
            anim.Start();

            Application.Run();
        }

        // ---- anti-removal (always-on only): put back what was deleted, and make the corners bigger for 10 minutes

        static string RunTool(string exe, string args, out int code)
        {
            code = -1;
            try
            {
                ProcessStartInfo psi = new ProcessStartInfo(exe, args);
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;
                psi.RedirectStandardOutput = true;
                psi.RedirectStandardError = true;
                using (Process p = Process.Start(psi))
                {
                    string o = p.StandardOutput.ReadToEnd();
                    p.StandardError.ReadToEnd();
                    p.WaitForExit(15000);
                    code = p.HasExited ? p.ExitCode : -1;
                    return o;
                }
            }
            catch { return ""; }
        }

        // Remember every file of the state folder so it can be put back.
        static void SnapshotFiles()
        {
            try
            {
                foreach (string f in Directory.GetFiles(imageDir))
                {
                    string name = Path.GetFileName(f);
                    try { snapshot[name] = File.ReadAllBytes(f); } catch { }
                }
            }
            catch { }
        }

        // Recreate the folder and any missing file. True if something had to be put back.
        static bool RestoreFiles()
        {
            bool restored = false;
            try
            {
                if (!Directory.Exists(imageDir)) { Directory.CreateDirectory(imageDir); restored = true; }
                foreach (KeyValuePair<string, byte[]> kv in snapshot)
                {
                    string f = Path.Combine(imageDir, kv.Key);
                    if (!File.Exists(f)) { try { File.WriteAllBytes(f, kv.Value); restored = true; } catch { } }
                }
            }
            catch { }
            return restored;
        }

        static void Protect()
        {
            int code;
            RunTool("attrib.exe", "+h +s \"" + imageDir + "\"", out code);
            RunTool("icacls.exe", "\"" + imageDir + "\" /deny \"" + Environment.UserDomainName + "\\" + Environment.UserName +
                    ":(OI)(CI)(DE,DC)\"", out code);
        }

        static bool TaskExists()
        {
            int code;
            RunTool("schtasks.exe", "/Query /TN " + taskName, out code);
            return code == 0;
        }

        // Called every 2 seconds. Returns true if it rebuilt the overlay.
        static bool Guard()
        {
            tickCount++;
            bool tampered = RestoreFiles();
            if (tampered) Protect();
            if (tickCount % 5 == 0)
            {
                if (!TaskExists() && taskXml != null)
                {
                    string tmp = Path.Combine(Path.GetTempPath(), "cornerlock-task.xml");
                    try
                    {
                        File.WriteAllText(tmp, taskXml, System.Text.Encoding.Unicode);
                        int code;
                        RunTool("schtasks.exe", "/Create /TN " + taskName + " /XML \"" + tmp + "\" /F", out code);
                        File.Delete(tmp);
                        tampered = true;
                    }
                    catch { }
                }
                else if (!tampered) SnapshotFiles();   // keep the copy current
            }
            if (!tampered) return false;
            boostUntil = DateTime.UtcNow.AddMinutes(10);
            ShowBanner();
            Build();
            return true;
        }

        static void ShowBanner()
        {
            int secs = (int)Math.Max(0, (boostUntil - DateTime.UtcNow).TotalSeconds);
            string text = "Corner Lock e' stato ripristinato. Angoli piu' grandi per " + (secs / 60) + ":" + (secs % 60).ToString("00");
            Rectangle r = Screen.PrimaryScreen.Bounds;
            int w = Math.Min(r.Width - 40, 720), h = 56;
            Bitmap b = new Bitmap(w, h, PixelFormat.Format32bppPArgb);
            using (Graphics g = Graphics.FromImage(b))
            using (Brush back = new SolidBrush(Color.FromArgb(215, 20, 20, 20)))
            using (Brush fore = new SolidBrush(Color.White))
            using (Font font = new Font("Segoe UI", 14, FontStyle.Bold))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAlias;
                g.FillRectangle(back, 0, 0, w, h);
                StringFormat sf = new StringFormat();
                sf.Alignment = StringAlignment.Center; sf.LineAlignment = StringAlignment.Center;
                g.DrawString(text, font, fore, new RectangleF(0, 0, w, h), sf);
            }
            if (banner == null)
            {
                banner = new CornerForm();
                banner.Bounds = new Rectangle(r.Left + (r.Width - w) / 2, r.Top + 20, w, h);
                banner.Show();
            }
            banner.SetBitmap(b, r.Left + (r.Width - w) / 2, r.Top + 20);
            b.Dispose();
        }

        static void CloseBanner()
        {
            if (banner != null) { banner.Close(); banner.Dispose(); banner = null; }
        }

        // Milliseconds since the last keyboard or mouse input.
        static uint IdleMs()
        {
            LASTINPUTINFO i = new LASTINPUTINFO();
            i.cbSize = (uint)Marshal.SizeOf(typeof(LASTINPUTINFO));
            if (!GetLastInputInfo(ref i)) return 0;
            return unchecked((uint)Environment.TickCount - i.dwTime);
        }

        static DateTime ReadUtc(string file)
        {
            try
            {
                return DateTime.Parse(File.ReadAllText(file).Trim(), System.Globalization.CultureInfo.InvariantCulture,
                                      System.Globalization.DateTimeStyles.RoundtripKind).ToUniversalTime();
            }
            catch { return DateTime.MinValue; }
        }

        // The morning gate: the first input after 8 hours or more unused writes gate-start.txt (the gate window reads it).
        static void TrackActivity()
        {
            if (!always || IdleMs() > 5000) return;
            DateTime now = DateTime.UtcNow;
            if (now - lastActiveWrite < TimeSpan.FromSeconds(20)) return;
            lastActiveWrite = now;
            try
            {
                string activeFile = Path.Combine(imageDir, "active.txt");
                DateTime last = File.Exists(activeFile) ? ReadUtc(activeFile) : DateTime.MinValue;
                if (last != DateTime.MinValue && now - last >= TimeSpan.FromHours(8))
                    File.WriteAllText(Path.Combine(imageDir, "gate-start.txt"), now.ToString("o"));
                File.WriteAllText(activeFile, now.ToString("o"));
            }
            catch { }
        }

        static void LoadSources()
        {
            foreach (Anim old in sources)
                foreach (Bitmap b in old.Frames) b.Dispose();
            sources = new List<Anim>();
            try
            {
                string[] files = Directory.GetFiles(imageDir, "image*.dat");
                Array.Sort(files, StringComparer.Ordinal);
                foreach (string f in files)
                {
                    Anim a = LoadAnim(f);
                    if (a != null && a.Frames.Count > 0) sources.Add(a);
                    if (sources.Count == 4) break;
                }
            }
            catch { }
            if (sources.Count == 0) sources.Add(FallbackAnim());
        }

        static void Animate()
        {
            int now = Environment.TickCount;
            foreach (Corner c in corners)
            {
                int n = c.Anim.Frames.Count;
                if (n < 2 || unchecked(now - c.Due) < 0) continue;
                int guard = 0;
                while (unchecked(now - c.Due) >= 0 && guard++ < n)
                {
                    c.Frame = (c.Frame + 1) % n;
                    c.Due = unchecked(c.Due + c.Anim.Delays[c.Frame]);
                }
                if (unchecked(now - c.Due) >= 0) c.Due = unchecked(now + c.Anim.Delays[c.Frame]);
                c.Form.SetBitmap(c.Anim.Frames[c.Frame], c.Pos.X, c.Pos.Y);
            }
        }

        static Anim LoadAnim(string path)
        {
            try
            {
                byte[] bytes = File.ReadAllBytes(path);
                using (MemoryStream ms = new MemoryStream(bytes))
                using (Image img = Image.FromStream(ms))
                {
                    Anim a = new Anim();
                    int n = 1;
                    try { n = img.GetFrameCount(FrameDimension.Time); } catch { n = 1; }
                    if (n < 1) n = 1;
                    byte[] delays = null;
                    if (n > 1) { try { delays = img.GetPropertyItem(0x5100).Value; } catch { delays = null; } }
                    int count = Math.Min(n, MaxFrames);
                    for (int i = 0; i < count; i++)
                    {
                        if (n > 1) img.SelectActiveFrame(FrameDimension.Time, i);
                        a.Frames.Add(Fit(img, SourceMaxPx, false));
                        int d = 100;
                        if (delays != null && delays.Length >= (i + 1) * 4)
                        {
                            d = BitConverter.ToInt32(delays, i * 4) * 10;
                            if (d < 20) d = 100;   // same rule browsers use for "as fast as possible" GIFs
                        }
                        a.Delays.Add(d);
                    }
                    return a;
                }
            }
            catch { return null; }
        }

        static Anim FallbackAnim()
        {
            // A plain white dot with a dark ring.
            Bitmap b = new Bitmap(64, 64, PixelFormat.Format32bppArgb);
            using (Graphics g = Graphics.FromImage(b))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.FillEllipse(Brushes.Black, 4, 4, 56, 56);
                g.FillEllipse(Brushes.White, 10, 10, 44, 44);
            }
            Anim a = new Anim();
            a.Frames.Add(b);
            a.Delays.Add(1000);
            return a;
        }

        static string Layout()
        {
            string s = "";
            foreach (Screen sc in Screen.AllScreens) s += sc.Bounds.ToString() + ";";
            return s;
        }

        static Bitmap Fit(Image src, int box, bool allowUpscale)
        {
            double k = Math.Min((double)box / src.Width, (double)box / src.Height);
            if (!allowUpscale && k > 1) k = 1;
            int w = Math.Max(1, (int)Math.Round(src.Width * k));
            int h = Math.Max(1, (int)Math.Round(src.Height * k));
            Bitmap b = new Bitmap(w, h, PixelFormat.Format32bppArgb);
            using (Graphics g = Graphics.FromImage(b))
            {
                g.InterpolationMode = InterpolationMode.HighQualityBicubic;
                g.PixelOffsetMode = PixelOffsetMode.HighQuality;
                g.CompositingQuality = CompositingQuality.HighQuality;
                g.DrawImage(src, 0, 0, w, h);
            }
            return b;
        }

        static Anim Scaled(int sourceIndex, int box)
        {
            string key = sourceIndex + ":" + box;
            Anim cached;
            if (scaledCache.TryGetValue(key, out cached)) return cached;
            Anim src = sources[sourceIndex];
            Anim a = new Anim();
            for (int i = 0; i < src.Frames.Count; i++)
            {
                a.Frames.Add(Fit(src.Frames[i], box, true));
                a.Delays.Add(src.Delays[i]);
            }
            scaledCache[key] = a;
            return a;
        }

        static void Clear()
        {
            foreach (Corner c in corners) { c.Form.Close(); c.Form.Dispose(); }
            corners.Clear();
            foreach (Anim a in scaledCache.Values)
                foreach (Bitmap b in a.Frames) b.Dispose();
            scaledCache.Clear();
        }

        static void Build()
        {
            Clear();
            layout = Layout();
            int now = Environment.TickCount;
            foreach (Screen sc in Screen.AllScreens)
            {
                Rectangle r = sc.Bounds;
                int box = Math.Max(48, (int)Math.Round(r.Height * 0.07));    // about 75 px on a 1080p screen
                if (DateTime.UtcNow < boostUntil) box *= 2;
                int m = Math.Max(6, box / 6);
                // Clockwise from top-left, so with 2 images each pair sits on a diagonal.
                for (int k = 0; k < 4; k++)
                {
                    Anim a = Scaled(k % sources.Count, box);
                    Size s = a.Frames[0].Size;
                    Point p;
                    if (k == 0) p = new Point(r.Left + m, r.Top + m);
                    else if (k == 1) p = new Point(r.Right - m - s.Width, r.Top + m);
                    else if (k == 2) p = new Point(r.Right - m - s.Width, r.Bottom - m - s.Height);
                    else p = new Point(r.Left + m, r.Bottom - m - s.Height);

                    CornerForm f = new CornerForm();
                    f.Bounds = new Rectangle(p, s);
                    f.Show();
                    f.SetBitmap(a.Frames[0], p.X, p.Y);

                    Corner c = new Corner();
                    c.Form = f;
                    c.Anim = a;
                    c.Pos = p;
                    c.Frame = 0;
                    c.Due = unchecked(now + a.Delays[0]);
                    corners.Add(c);
                }
            }
        }
    }
}
'@

    [CornerLock.Overlay]::Run($AppDir, $untilTicks, $AlwaysFile)
    if (-not (Test-Always)) { Remove-Lock }   # the 24-hour lock ran out (always-on never gets here)
    $mutex.ReleaseMutex()
    exit
}

# ---------------------------------------------------------------- morning gate
# After 8 hours or more without using the PC, the first input starts 10 minutes of full-screen prayer (the overlay
# notices it and writes gate-start.txt; this mode, started every minute by a scheduled task, shows the window).
# It can be minimized, never closed. While minimized only the Menologio and WhatsApp windows can be used.
if ($Gate) {
    $created = $false
    $gateMutex = New-Object System.Threading.Mutex($true, 'Local\CornerLockGate', [ref]$created)
    if (-not $created) { exit }
    if (-not (Test-Always) -or -not (Test-Path -LiteralPath $GateStart)) { exit }
    try {
        $started = [datetime]::Parse((Get-Content -LiteralPath $GateStart -Raw).Trim(), [Globalization.CultureInfo]::InvariantCulture,
                                     [Globalization.DateTimeStyles]::RoundtripKind).ToUniversalTime()
    } catch { exit }
    $script:end = $started.AddMinutes($GateMinutes)
    if ([datetime]::UtcNow -ge $script:end -or $started -gt [datetime]::UtcNow.AddMinutes(1)) { exit }

    Add-Type -TypeDefinition @'
using System;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;

namespace CornerLockGate
{
    public static class Win
    {
        [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder sb, int n);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr h, StringBuilder sb, int n);
        [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
        [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr h, int cmd);

        // handle, title, class, process name of the window in front.
        public static string[] Foreground()
        {
            IntPtr h = GetForegroundWindow();
            if (h == IntPtr.Zero) return null;
            StringBuilder t = new StringBuilder(256), c = new StringBuilder(256);
            GetWindowText(h, t, 256);
            GetClassName(h, c, 256);
            uint pid; GetWindowThreadProcessId(h, out pid);
            string proc = "";
            try { proc = Process.GetProcessById((int)pid).ProcessName; } catch { }
            return new string[] { h.ToInt64().ToString(), t.ToString(), c.ToString(), proc };
        }

        public static void Minimize(long handle) { ShowWindow(new IntPtr(handle), 6); }
    }
}
'@

    [System.Windows.Forms.Application]::EnableVisualStyles()
    $script:done = $false
    $gateForm = New-Object System.Windows.Forms.Form
    $gateForm.Text = 'Corner Lock'
    $gateForm.FormBorderStyle = 'None'
    $gateForm.WindowState = 'Maximized'
    $gateForm.TopMost = $true
    $gateForm.ShowInTaskbar = $true
    $gateForm.BackColor = [System.Drawing.Color]::FromArgb(24, 20, 16)
    $gateForm.ForeColor = [System.Drawing.Color]::FromArgb(236, 226, 205)
    $gateForm.Font = New-Object System.Drawing.Font('Georgia', 16)

    $screen = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
    $cx = [int]($screen.Width / 2)

    $title = New-Object System.Windows.Forms.Label
    $title.Text = 'Prima di tutto la preghiera e le letture'
    $title.Font = New-Object System.Drawing.Font('Georgia', 30, [System.Drawing.FontStyle]::Bold)
    $title.TextAlign = 'MiddleCenter'
    $title.SetBounds($cx - 500, 80, 1000, 70)
    $gateForm.Controls.Add($title)

    $clock = New-Object System.Windows.Forms.Label
    $clock.Font = New-Object System.Drawing.Font('Georgia', 54, [System.Drawing.FontStyle]::Bold)
    $clock.TextAlign = 'MiddleCenter'
    $clock.SetBounds($cx - 300, 170, 600, 100)
    $gateForm.Controls.Add($clock)

    # The Padre nostro, then Apostolo and Vangelo of today (Julian calendar, as in the Menologio) from readings.json.
    $readingsText = $PadreNostro
    try {
        $rf = Join-Path $AppDir 'readings.json'
        if (Test-Path -LiteralPath $rf) {
            $j = Get-Content -LiteralPath $rf -Raw -Encoding UTF8 | ConvertFrom-Json
            $day = $j.d.PSObject.Properties[(Get-IsoToday)]
            if ($day -ne $null) {
                foreach ($e in $day.Value) {
                    $pe = $j.p.PSObject.Properties[[string]$e[1]].Value
                    $readingsText += "`r`n`r`n" + ([string]$e[0]).ToUpper() + '  ' + $pe.ref + "`r`n" + $pe.text
                }
            }
        }
    } catch { }
    $prayer = New-Object System.Windows.Forms.TextBox
    $prayer.Multiline = $true
    $prayer.ReadOnly = $true
    $prayer.ScrollBars = 'Vertical'
    $prayer.BorderStyle = 'None'
    $prayer.BackColor = $gateForm.BackColor
    $prayer.ForeColor = $gateForm.ForeColor
    $prayer.Font = New-Object System.Drawing.Font('Georgia', 18)
    $prayer.TabStop = $false
    $prayer.Text = $readingsText
    $prayer.SetBounds($cx - 450, 290, 900, [Math]::Max(200, $screen.Height - 290 - 130))
    $gateForm.Controls.Add($prayer)

    $mino = New-Object System.Windows.Forms.Button
    $mino.Text = 'Menologio'
    $mino.ForeColor = [System.Drawing.Color]::Black
    $mino.SetBounds($cx - 400, $screen.Height - 90, 260, 48)
    $gateForm.Controls.Add($mino)

    $wa = New-Object System.Windows.Forms.Button
    $wa.Text = 'WhatsApp'
    $wa.ForeColor = [System.Drawing.Color]::Black
    $wa.SetBounds($cx - 130, $screen.Height - 90, 260, 48)
    $gateForm.Controls.Add($wa)

    $small = New-Object System.Windows.Forms.Button
    $small.Text = 'Riduci a icona'
    $small.ForeColor = [System.Drawing.Color]::Black
    $small.SetBounds($cx + 140, $screen.Height - 90, 260, 48)
    $gateForm.Controls.Add($small)

    # A browser needs a few seconds before its window shows the page title, so don't minimize browsers right after opening one.
    $script:grace = [datetime]::MinValue
    function Open-Menologio {
        $script:grace = [datetime]::UtcNow.AddSeconds(25)
        $gateForm.WindowState = 'Minimized'
        try { Start-Process $MenologioUrl } catch { }
    }
    $small.Add_Click({ $gateForm.WindowState = 'Minimized' })
    $mino.Add_Click({ Open-Menologio })
    $wa.Add_Click({
        $script:grace = [datetime]::UtcNow.AddSeconds(25)
        $gateForm.WindowState = 'Minimized'
        try { Start-Process 'whatsapp:' -ErrorAction Stop } catch { try { Start-Process 'https://web.whatsapp.com' } catch { } }
    })
    # The Menologio opens by itself when the gate starts.
    $gateForm.Add_Shown({ Open-Menologio })
    # Alt+F4 and "End task" are refused until the time is up; log-off and shutdown are not blocked.
    $gateForm.Add_FormClosing({
        param($sender, $e)
        if (-not $script:done -and ($e.CloseReason -eq 'UserClosing' -or $e.CloseReason -eq 'TaskManagerClosing')) { $e.Cancel = $true }
    })

    $skipClass = @('Shell_TrayWnd', 'Shell_SecondaryTrayWnd', 'Progman', 'WorkerW', 'NotifyIconOverflowWindow',
                   'TopLevelWindowForOverflowXamlIsland', 'XamlExplorerHostIslandWindow', 'Windows.UI.Core.CoreWindow')
    $skipProc = @('consent', 'LockApp', 'LogonUI', 'SearchHost', 'StartMenuExperienceHost', 'ShellExperienceHost',
                  'TextInputHost', 'SecurityHealthSystray')
    # Other monitors: a black cover while the gate is up, so they can't be used instead.
    $covers = @()
    foreach ($sc in [System.Windows.Forms.Screen]::AllScreens) {
        if ($sc.Primary) { continue }
        $c = New-Object System.Windows.Forms.Form
        $c.FormBorderStyle = 'None'; $c.StartPosition = 'Manual'; $c.Bounds = $sc.Bounds
        $c.BackColor = [System.Drawing.Color]::Black; $c.TopMost = $true; $c.ShowInTaskbar = $false
        $c.Add_FormClosing({ param($sender, $e) if (-not $script:done -and $e.CloseReason -eq 'UserClosing') { $e.Cancel = $true } })
        $c.Show()
        $covers += $c
    }
    $watch = New-Object System.Windows.Forms.Timer
    $watch.Interval = 700
    $watch.Add_Tick({
        $left = $script:end - [datetime]::UtcNow
        if ($left.TotalSeconds -le 0) { $script:done = $true; $watch.Stop(); $gateForm.Close(); return }
        $clock.Text = ('{0}:{1:00}' -f [int][Math]::Floor($left.TotalMinutes), $left.Seconds)
        foreach ($c in $covers) { $c.Visible = ($gateForm.WindowState -ne 'Minimized') }
        if ($gateForm.WindowState -ne 'Minimized') { $gateForm.TopMost = $true; return }
        $fg = [CornerLockGate.Win]::Foreground()
        if ($fg -eq $null -or [string]::IsNullOrEmpty($fg[1])) { return }
        if ($skipClass -contains $fg[2] -or $skipProc -contains $fg[3]) { return }
        if ($fg[3] -match '^(?i)whatsapp' -or $fg[1] -match 'WhatsApp' -or $fg[1] -match 'Menologio') { return }
        if ([datetime]::UtcNow -lt $script:grace -and $fg[3] -match '^(?i)(chrome|msedge|firefox|brave|opera|vivaldi)$') { return }
        [CornerLockGate.Win]::Minimize([long]$fg[0])
    })
    $watch.Start()

    [void]$gateForm.ShowDialog()
    foreach ($c in $covers) { $c.Dispose() }
    $gateMutex.ReleaseMutex()
    exit
}

# ---------------------------------------------------------------- button window
function Save-Images($images) {
    New-Item -ItemType Directory -Force -Path $AppDir | Out-Null
    # Slots are overwritten, never deleted: the folder is protected against deletion while "always on" runs.
    for ($i = 0; $i -lt $MaxImages; $i++) {
        $f = Join-Path $AppDir ('image{0}.dat' -f ($i + 1))
        if ($i -lt $images.Count) { [IO.File]::WriteAllBytes($f, $images[$i]) }
        elseif (Test-Path -LiteralPath $f) { [IO.File]::WriteAllBytes($f, [byte[]]@()) }
    }
}

# Deny deleting the state folder and everything in it (for this user), and hide the folder and the task.
function Protect-AppDir {
    if ($SystemMode) {
        # Shared folder: no account, administrators included, can delete inside it without first changing its permissions.
        & icacls.exe $AppDir /deny '*S-1-5-32-545:(OI)(CI)(DE,DC)' | Out-Null
        & icacls.exe $AppDir /deny '*S-1-5-32-544:(OI)(CI)(DE,DC)' | Out-Null
    } else {
        $who = [Security.Principal.WindowsIdentity]::GetCurrent().Name
        & icacls.exe $AppDir /deny "${who}:(OI)(CI)(DE,DC)" | Out-Null
    }
    & attrib.exe +h +s $AppDir | Out-Null
    try {
        $t = Get-ScheduledTask -TaskName $TaskName -ErrorAction Stop
        $t.Settings.Hidden = $true
        Set-ScheduledTask -InputObject $t -ErrorAction Stop | Out-Null
    } catch { }
}

# The morning gate: runs at every log-on and once a minute (it exits at once when today's gate is cleared).
function Register-Gate {
    try {
        $cmd = 'CreateObject("WScript.Shell").Run "powershell.exe -NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File ""' +
               $Script + '"" -Gate", 0, False'
        Set-Content -LiteralPath $GateVbs -Value $cmd -Encoding Unicode
        $action   = New-ScheduledTaskAction -Execute 'wscript.exe' -Argument "`"$GateVbs`""
        $triggers = @((New-ScheduledTaskTrigger -AtLogOn),
                      (New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes 1) -RepetitionDuration (New-TimeSpan -Days 3650)))
        $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
                        -StartWhenAvailable -MultipleInstances IgnoreNew -Hidden
        $extra = @{}
        if ($script:SysPrincipal) { $extra.Principal = $script:SysPrincipal }
        Register-ScheduledTask -TaskName $GateTask -Action $action -Trigger $triggers -Settings $settings -Force `
            -ErrorAction Stop @extra | Out-Null
    } catch { $script:InstallError = $_.Exception.Message }
}

function Copy-Readings {
    try {
        $src = Join-Path (Split-Path -Parent $PSCommandPath) 'readings.json'
        if (Test-Path -LiteralPath $src) { Copy-Item -LiteralPath $src -Destination (Join-Path $AppDir 'readings.json') -Force }
    } catch { }
}

function Write-Launcher {
    Copy-Readings
    if ($PSCommandPath -ne $Script) { Copy-Item -LiteralPath $PSCommandPath -Destination $Script -Force }
    $cmd = 'CreateObject("WScript.Shell").Run "powershell.exe -NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File ""' +
           $Script + '"" -Overlay", 0, False'
    Set-Content -LiteralPath $Vbs -Value $cmd -Encoding Unicode
}

# Relaunch every minute (covers closing it in Task Manager) and at every log-on.
function Register-Relaunch([bool]$forever) {
    try {
        $action   = New-ScheduledTaskAction -Execute 'wscript.exe' -Argument "`"$Vbs`""
        $span = if ($forever) { New-TimeSpan -Days 3650 } else { New-TimeSpan -Hours ($Hours + 1) }
        $triggers = @(New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) `
                        -RepetitionInterval (New-TimeSpan -Minutes 1) -RepetitionDuration $span)
        if ($forever) { $triggers += New-ScheduledTaskTrigger -AtLogOn }
        $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
                        -StartWhenAvailable -MultipleInstances IgnoreNew
        $extra = @{}
        if ($script:SysPrincipal) { $extra.Principal = $script:SysPrincipal; $settings.Hidden = $true }
        Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $triggers -Settings $settings -Force `
            -ErrorAction Stop @extra | Out-Null
    } catch {
        if ($InstallSystem) { $script:InstallError = $_.Exception.Message; return }
        [System.Windows.Forms.MessageBox]::Show(
            "The corners are on, but Windows wouldn't let me set up the auto-relaunch:`n$($_.Exception.Message)`n`nIf the overlay gets closed or the PC restarts, open Corner Lock again to bring it back.",
            'Corner Lock') | Out-Null
    }
}

# "Protect every account": one shared folder under ProgramData and tasks that start at the log-on of ANY account,
# so a new Windows account does not get around the corners. Runs elevated (the app asks Windows for administrator rights).
# Chrome and Edge refuse YouTube (Shorts first, then the whole site, except YouTube Music), TikTok, Facebook, Reddit,
# X, Snapchat and Instagram Reels for every account on the PC (browser policy, needs administrator rights).
function Set-ShortsBlock {
    $blocked = 'youtube.com/shorts', 'youtube.com', 'youtu.be', 'tiktok.com', 'facebook.com', 'reddit.com',
               'x.com', 'twitter.com', 'snapchat.com', 'instagram.com/reels'
    foreach ($browser in 'Google\Chrome', 'Microsoft\Edge') {
        $block = "HKLM:\SOFTWARE\Policies\$browser\URLBlocklist"
        $allow = "HKLM:\SOFTWARE\Policies\$browser\URLAllowlist"
        New-Item -Path $block -Force | Out-Null
        New-Item -Path $allow -Force | Out-Null
        $n = 9101
        foreach ($u in $blocked) {
            New-ItemProperty -Path $block -Name "$n" -Value $u -PropertyType String -Force | Out-Null
            $n++
        }
        New-ItemProperty -Path $allow -Name '9201' -Value 'music.youtube.com' -PropertyType String -Force | Out-Null
    }
}

function Install-System {
    New-Item -ItemType Directory -Force -Path $AppDir | Out-Null
    & icacls.exe $AppDir /grant '*S-1-5-32-545:(OI)(CI)M' | Out-Null   # every account can read and write the state
    if ($From -and (Test-Path -LiteralPath $From)) {
        foreach ($f in @(Get-ChildItem -LiteralPath $From -File -ErrorAction SilentlyContinue |
                         Where-Object { $_.Name -match '^(image[0-9]\.dat|readings\.json|active\.txt)$' })) {
            Copy-Item -LiteralPath $f.FullName -Destination (Join-Path $AppDir $f.Name) -Force
        }
    }
    Write-Launcher
    'on' | Set-Content -LiteralPath $AlwaysFile -Encoding ASCII
    $script:SysPrincipal = New-ScheduledTaskPrincipal -GroupId 'S-1-5-32-545' -RunLevel Limited
    Register-Relaunch $true
    Register-Gate
    Protect-AppDir
    try { Set-ShortsBlock } catch { }
}

if ($ShortsBlock) {
    try { Set-ShortsBlock } catch { exit 2 }
    exit 0
}

if ($InstallSystem) {
    try { Install-System } catch { $script:InstallError = $_.Exception.Message }
    if ($script:InstallError) { exit 2 }
    exit 0
}

# Asks Windows for administrator rights and installs for every account. Returns the exit code, or -1 if refused.
function Start-SystemInstall([string]$mode = '-InstallSystem') {
    try {
        $argList = '-NoProfile -ExecutionPolicy Bypass -File "{0}" {2} -From "{1}"' -f $PSCommandPath, $UserDir, $mode
        $p = Start-Process -FilePath 'powershell.exe' -ArgumentList $argList -Verb RunAs -Wait -PassThru -WindowStyle Hidden
        return $p.ExitCode
    } catch { return -1 }
}

$always = Test-Always
$until = Get-LockUntil
if (-not $always -and $until -ne $null -and $until -gt [datetime]::UtcNow) {
    if (Test-Path $Vbs) { Start-Overlay }
    [System.Windows.Forms.MessageBox]::Show(
        "Corner Lock is on.`n`n$(Format-Left $until) left.", 'Corner Lock') | Out-Null
    exit
}
if ($always -and (Test-Path $Vbs)) {
    # Opening the app again refreshes the installed copy and re-applies protection and hiding (takes full effect after a restart).
    try { if ($PSCommandPath -ne $Script) { Copy-Item -LiteralPath $PSCommandPath -Destination $Script -Force; Copy-Readings } } catch { }
    if (-not $SystemMode) { Protect-AppDir; Register-Gate }
    Start-Overlay
}

$here = Split-Path -Parent $PSCommandPath
$script:chosen = New-Object 'System.Collections.Generic.List[byte[]]'
$script:streams = New-Object System.Collections.ArrayList   # GIF previews need their streams kept open
if ($always) {
    foreach ($f in (Get-SavedImages)) { $script:chosen.Add([IO.File]::ReadAllBytes($f)) }
} else {
    # Default: the four icons that ship next to this script (corner1..corner4), clockwise from top-left.
    $defaults = @(Get-ChildItem -LiteralPath $here -Filter 'corner*.png' -ErrorAction SilentlyContinue |
                  Sort-Object Name | Select-Object -First $MaxImages)
    foreach ($f in $defaults) { $script:chosen.Add([IO.File]::ReadAllBytes($f.FullName)) }
}

[System.Windows.Forms.Application]::EnableVisualStyles()
$form = New-Object System.Windows.Forms.Form
$form.Text = 'Corner Lock'
$form.ClientSize = New-Object System.Drawing.Size(340, 395)
$form.FormBorderStyle = 'FixedDialog'
$form.MaximizeBox = $false
$form.StartPosition = 'CenterScreen'
$form.Font = New-Object System.Drawing.Font('Segoe UI', 10)

$label = New-Object System.Windows.Forms.Label
$label.Text = "These go in the four corners of your screen.`nPick 1 image for all corners, or up to 4 (one per corner). Animated GIFs move."
$label.SetBounds(20, 15, 300, 65)
$form.Controls.Add($label)

$slots = @()
for ($i = 0; $i -lt $MaxImages; $i++) {
    $pb = New-Object System.Windows.Forms.PictureBox
    $pb.SetBounds(20 + $i * 78, 90, 70, 70)
    $pb.SizeMode = 'Zoom'
    $form.Controls.Add($pb)
    $slots += $pb
}

function Show-Choice {
    for ($i = 0; $i -lt $MaxImages; $i++) {
        $pb = $slots[$i]
        if ($i -lt $script:chosen.Count) {
            $ms = New-Object IO.MemoryStream(,$script:chosen[$i])
            [void]$script:streams.Add($ms)
            $pb.Image = [System.Drawing.Image]::FromStream($ms)
            $pb.Visible = $true
        } else {
            $pb.Image = $null
            $pb.Visible = $false
        }
    }
}
Show-Choice

$choose = New-Object System.Windows.Forms.Button
$choose.Text = 'Choose images (1 to 4)...'
$choose.SetBounds(20, 180, 300, 40)
$choose.Add_Click({
    if ($always) {
        [System.Windows.Forms.MessageBox]::Show('Always on: the images are fixed.', 'Corner Lock') | Out-Null
        return
    }
    $dlg = New-Object System.Windows.Forms.OpenFileDialog
    $dlg.Filter = 'Images|*.png;*.jpg;*.jpeg;*.bmp;*.gif'
    $dlg.Multiselect = $true
    if ($dlg.ShowDialog() -ne 'OK') { return }
    $picked = New-Object 'System.Collections.Generic.List[byte[]]'
    foreach ($f in ($dlg.FileNames | Select-Object -First $MaxImages)) {
        try {
            $bytes = [IO.File]::ReadAllBytes($f)
            $ms = New-Object IO.MemoryStream(,$bytes)
            [System.Drawing.Image]::FromStream($ms).Dispose()   # just checks it opens
            $ms.Dispose()
            $picked.Add($bytes)
        } catch {
            [System.Windows.Forms.MessageBox]::Show("Couldn't open:`n$f", 'Corner Lock') | Out-Null
            return
        }
    }
    if ($picked.Count -gt 0) {
        $script:chosen = $picked
        Show-Choice
        if ($always) {
            try { Save-Images $script:chosen } catch {
                [System.Windows.Forms.MessageBox]::Show("Something went wrong:`n$($_.Exception.Message)", 'Corner Lock') | Out-Null
            }
        }
    }
})
$form.Controls.Add($choose)

if (-not $always) {
    $lock = New-Object System.Windows.Forms.Button
    $lock.Text = 'Lock for 24 hours'
    $lock.SetBounds(20, 230, 300, 48)
    $lock.Font = New-Object System.Drawing.Font('Segoe UI', 11, [System.Drawing.FontStyle]::Bold)
    $lock.Add_Click({
        if ($script:chosen.Count -eq 0) {
            [System.Windows.Forms.MessageBox]::Show('Choose an image first.', 'Corner Lock') | Out-Null
            return
        }
        $answer = [System.Windows.Forms.MessageBox]::Show(
            "The images will stay in your screen corners for 24 hours and come back if closed.`n`nLock now?",
            'Corner Lock', 'YesNo', 'Warning')
        if ($answer -ne 'Yes') { return }
        try {
            Save-Images $script:chosen
            Write-Launcher
            [datetime]::UtcNow.AddHours($Hours).ToString('o') | Set-Content -LiteralPath $LockFile -Encoding ASCII
        } catch {
            [System.Windows.Forms.MessageBox]::Show("Something went wrong:`n$($_.Exception.Message)", 'Corner Lock') | Out-Null
            return
        }
        Register-Relaunch $false
        Start-Overlay
        $form.Close()
    })
    $form.Controls.Add($lock)

    $alwaysBtn = New-Object System.Windows.Forms.Button
    $alwaysBtn.Text = 'Always on (no break)'
    $alwaysBtn.SetBounds(20, 290, 300, 48)
    $alwaysBtn.Add_Click({
        if ($script:chosen.Count -eq 0) {
            [System.Windows.Forms.MessageBox]::Show('Choose an image first.', 'Corner Lock') | Out-Null
            return
        }
        $answer = [System.Windows.Forms.MessageBox]::Show(
            "The images stay in your screen corners all the time, and come back after a restart.`n`nThere is no break and no off switch in the app. Choose the images first: they can't be changed afterwards.`n`nTurn it on?",
            'Corner Lock', 'YesNo', 'Warning')
        if ($answer -ne 'Yes') { return }
        try {
            Save-Images $script:chosen
            Write-Launcher
            'on' | Set-Content -LiteralPath $AlwaysFile -Encoding ASCII
        } catch {
            [System.Windows.Forms.MessageBox]::Show("Something went wrong:`n$($_.Exception.Message)", 'Corner Lock') | Out-Null
            return
        }
        Register-Relaunch $true
        Protect-AppDir
        Register-Gate
        Start-Overlay
        $form.Close()
    })
    $form.Controls.Add($alwaysBtn)

    $hint = New-Object System.Windows.Forms.Label
    $hint.Text = 'Always on: no break. Choose the images first.'
    $hint.ForeColor = [System.Drawing.Color]::Gray
    $hint.SetBounds(20, 345, 300, 40)
    $form.Controls.Add($hint)
} else {
    $info = New-Object System.Windows.Forms.Label
    $info.Text = "Always on. No break and no way out inside the app.`n`nAfter 8 hours unused, the first input starts 5 minutes of prayer and the day's readings."
    $info.SetBounds(20, 230, 300, 120)
    $form.Controls.Add($info)
    $form.ClientSize = New-Object System.Drawing.Size(340, 470)
    if ($SystemMode) {
        $all = New-Object System.Windows.Forms.Label
        $all.Text = 'Active for every account on this PC.'
        $all.ForeColor = [System.Drawing.Color]::Gray
        $all.SetBounds(20, 360, 300, 40)
        $form.Controls.Add($all)
    } else {
        $allBtn = New-Object System.Windows.Forms.Button
        $allBtn.Text = 'Protect every account on this PC'
        $allBtn.SetBounds(20, 355, 300, 48)
        $allBtn.Add_Click({
            $answer = [System.Windows.Forms.MessageBox]::Show(
                "Corner Lock will run for every Windows account on this PC, new ones included.`n`nWindows will ask for administrator rights once.`n`nContinue?",
                'Corner Lock', 'YesNo', 'Warning')
            if ($answer -ne 'Yes') { return }
            $code = Start-SystemInstall
            if ($code -eq 0) {
                [System.Windows.Forms.MessageBox]::Show("Done. Corner Lock now starts for every account.`n`nRestart the PC to apply it fully.", 'Corner Lock') | Out-Null
                try { Start-Process -FilePath 'wscript.exe' -ArgumentList ('"' + (Join-Path $SysDir 'run-overlay.vbs') + '"') } catch { }
                $form.Close()
            } elseif ($code -eq -1) {
                [System.Windows.Forms.MessageBox]::Show('Windows did not give the administrator rights, so nothing changed.', 'Corner Lock') | Out-Null
            } else {
                [System.Windows.Forms.MessageBox]::Show("It didn't work (code $code). Nothing else changed.", 'Corner Lock') | Out-Null
            }
        })
        $form.Controls.Add($allBtn)
    }
    $shortsBtn = New-Object System.Windows.Forms.Button
    $shortsBtn.Text = 'Block YouTube and distractions in Chrome and Edge'
    $shortsBtn.SetBounds(20, 415, 300, 48)
    $shortsBtn.Add_Click({
        $code = Start-SystemInstall '-ShortsBlock'
        if ($code -eq 0) {
            [System.Windows.Forms.MessageBox]::Show("Done. Close and reopen Chrome and Edge: YouTube (except YouTube Music), TikTok, Facebook, Reddit, X, Snapchat and Instagram Reels will no longer open, in any account.", 'Corner Lock') | Out-Null
        } elseif ($code -eq -1) {
            [System.Windows.Forms.MessageBox]::Show('Windows did not give the administrator rights, so nothing changed.', 'Corner Lock') | Out-Null
        } else {
            [System.Windows.Forms.MessageBox]::Show("It didn't work (code $code).", 'Corner Lock') | Out-Null
        }
    })
    $form.Controls.Add($shortsBtn)
    $form.ClientSize = New-Object System.Drawing.Size(340, 480)
}

$form.ShowDialog() | Out-Null
