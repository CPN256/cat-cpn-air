using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace CAT.Windows.Services;

public sealed class LocalMemoryStore
{
    private readonly string _directory = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CAT");
    private string FilePath => Path.Combine(_directory, "memory.bin");

    public IReadOnlyList<string> GetAll()
    {
        try
        {
            if (!File.Exists(FilePath)) return [];
            var protectedBytes = File.ReadAllBytes(FilePath);
            var plainBytes = ProtectedData.Unprotect(protectedBytes, null, DataProtectionScope.CurrentUser);
            return JsonSerializer.Deserialize<List<string>>(Encoding.UTF8.GetString(plainBytes)) ?? [];
        }
        catch
        {
            return [];
        }
    }

    public void Add(string memory)
    {
        var items = GetAll().ToList();
        items.Add(memory.Trim());
        Directory.CreateDirectory(_directory);
        var plainBytes = Encoding.UTF8.GetBytes(JsonSerializer.Serialize(items));
        var protectedBytes = ProtectedData.Protect(plainBytes, null, DataProtectionScope.CurrentUser);
        File.WriteAllBytes(FilePath, protectedBytes);
    }

    public void Clear()
    {
        if (File.Exists(FilePath)) File.Delete(FilePath);
    }
}
