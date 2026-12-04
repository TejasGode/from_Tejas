using System.Drawing;

namespace PocketPad.WindowsCompanion;

internal sealed class MainForm : Form
{
    private readonly TextBox _log = new();
    private readonly Label _status = new();
    private readonly CancellationTokenSource _shutdown = new();
    private readonly ControllerBridge _bridge;
    private readonly NotifyIcon _tray;
    private readonly bool _startInTray;
    private bool _allowExit;

    public MainForm(bool startInTray = false)
    {
        _startInTray = startInTray;
        Text = "PocketPad PC Gamepad Companion";
        StartPosition = FormStartPosition.CenterScreen;
        MinimumSize = new Size(560, 300);
        Size = new Size(680, 390);
        _bridge = new ControllerBridge(WriteStatus, WriteLog);

        _status.Dock = DockStyle.Top;
        _status.Height = 38;
        _status.Padding = new Padding(12, 10, 12, 4);
        _status.Text = "Starting Windows gamepad compatibility…";

        _log.Dock = DockStyle.Fill;
        _log.Multiline = true;
        _log.ReadOnly = true;
        _log.ScrollBars = ScrollBars.Vertical;
        _log.Font = new Font(FontFamily.GenericMonospace, 9f);
        _log.BackColor = Color.FromArgb(22, 26, 32);
        _log.ForeColor = Color.Gainsboro;

        Controls.Add(_log);
        Controls.Add(_status);

        var menu = new ContextMenuStrip();
        menu.Items.Add("Open PocketPad Companion", null, (_, _) => RestoreWindow());
        menu.Items.Add("Exit", null, (_, _) => ExitApplication());

        _tray = new NotifyIcon
        {
            Text = "PocketPad PC Gamepad Companion",
            Icon = SystemIcons.Application,
            ContextMenuStrip = menu,
            Visible = true
        };
        _tray.DoubleClick += (_, _) => RestoreWindow();

        Shown += (_, _) =>
        {
            _ = Task.Run(() => _bridge.RunAsync(Handle, _shutdown.Token));
            if (_startInTray) HideToTray();
        };
        Resize += (_, _) =>
        {
            if (WindowState == FormWindowState.Minimized)
                HideToTray();
        };
        FormClosing += OnFormClosing;
    }

    private void OnFormClosing(object? sender, FormClosingEventArgs e)
    {
        if (!_allowExit)
        {
            e.Cancel = true;
            HideToTray();
            return;
        }
        _shutdown.Cancel();
    }

    private void HideToTray()
    {
        Hide();
        ShowInTaskbar = false;
        _tray.ShowBalloonTip(1800, "PocketPad is running",
            "Your virtual gamepad stays active in the background.", ToolTipIcon.Info);
    }

    private void RestoreWindow()
    {
        Show();
        ShowInTaskbar = true;
        WindowState = FormWindowState.Normal;
        Activate();
    }

    private void ExitApplication()
    {
        _allowExit = true;
        _shutdown.Cancel();
        _tray.Visible = false;
        Close();
    }

    private void WriteStatus(string message)
    {
        if (IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke(new Action(() =>
            {
                if (!IsDisposed) _status.Text = message;
                if (_tray.Visible)
                    _tray.Text = message.Length > 63 ? message[..63] : message;
            }));
        }
        catch (InvalidOperationException) { }
    }

    private void WriteLog(string message)
    {
        if (IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke(new Action(() =>
            {
                if (IsDisposed) return;
                _log.AppendText($"[{DateTime.Now:HH:mm:ss}] {message}{Environment.NewLine}");
            }));
        }
        catch (InvalidOperationException) { }
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        _shutdown.Cancel();
        _shutdown.Dispose();
        _tray.Visible = false;
        _tray.Dispose();
        base.OnFormClosed(e);
    }
}
