using System.Drawing;

namespace PocketPad.WindowsCompanion;

internal sealed class MainForm : Form
{
    private readonly TextBox _log = new();
    private readonly Label _status = new();
    private readonly CancellationTokenSource _shutdown = new();
    private readonly ControllerBridge _bridge;

    public MainForm()
    {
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

        Shown += (_, _) =>
        {
            _ = Task.Run(() => _bridge.RunAsync(Handle, _shutdown.Token));
        };
        FormClosing += (_, _) => _shutdown.Cancel();
    }

    private void WriteStatus(string message)
    {
        if (IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke(new Action(() =>
            {
                if (!IsDisposed) _status.Text = message;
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
        base.OnFormClosed(e);
    }
}
