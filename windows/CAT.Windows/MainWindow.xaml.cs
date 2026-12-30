using System.Windows;
using System.Windows.Input;
using CAT.Windows.Services;

namespace CAT.Windows;

public partial class MainWindow : Window
{
    private readonly LocalMemoryStore _memory = new();
    private AssistantEngine _assistant;

    public MainWindow()
    {
        InitializeComponent();
        _assistant = new AssistantEngine(_memory);
        AppendMessage("CAT", "Hello. I'm CAT. This is my first Windows foundation build. I can save and retrieve notes locally. My online intelligence and computer-control features will be added in later stages.");
    }

    private async void Send_Click(object sender, RoutedEventArgs e) => await SendMessageAsync();

    private async void MessageInput_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
        {
            e.Handled = true;
            await SendMessageAsync();
        }
    }

    private async Task SendMessageAsync()
    {
        var message = MessageInput.Text.Trim();
        if (message.Length == 0) return;
        MessageInput.Clear();
        AppendMessage("YOU", message);
        var response = await _assistant.RespondAsync(message);
        AppendMessage("CAT", response);
    }

    private void AppendMessage(string speaker, string message)
    {
        ConversationText.Text += $"{speaker}\n{message}\n\n";
        ConversationScroll.ScrollToEnd();
    }

    private void NewConversation_Click(object sender, RoutedEventArgs e)
    {
        ConversationText.Text = "";
        AppendMessage("CAT", "New conversation started. Your saved local memories remain available.");
    }

    private void Memory_Click(object sender, RoutedEventArgs e)
    {
        var items = _memory.GetAll();
        var content = items.Count == 0 ? "No saved memories on this Windows device." : string.Join("\n\n", items.Select((x, i) => $"{i + 1}. {x}"));
        var result = MessageBox.Show(content + "\n\nChoose Yes to clear all local memories, or No to keep them.", "CAT — Personal memory", MessageBoxButton.YesNoCancel, MessageBoxImage.Information);
        if (result == MessageBoxResult.Yes)
        {
            _memory.Clear();
            AppendMessage("CAT", "Your local memories on this Windows device have been cleared.");
        }
    }

    private void Settings_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show("This Windows build currently stores memories locally in your Windows user profile. AI provider keys, voice settings, permissions and automation controls will be added in later stages. Never place private API keys in source code or GitHub.", "CAT — Settings", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void Research_Click(object sender, RoutedEventArgs e)
    {
        AppendMessage("CAT", "Web research is not connected in this foundation build. The next development stage will add online search with source links.");
    }

    private void MemoryShortcut_Click(object sender, RoutedEventArgs e)
    {
        MessageInput.Text = "Remember that ";
        MessageInput.Focus();
        MessageInput.CaretIndex = MessageInput.Text.Length;
    }
}
