using System.Windows.Forms;

namespace PocketPad.WindowsCompanion;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        var startInTray = args.Any(x => string.Equals(x, "--tray", StringComparison.OrdinalIgnoreCase));
        Application.Run(new MainForm(startInTray));
    }
}
