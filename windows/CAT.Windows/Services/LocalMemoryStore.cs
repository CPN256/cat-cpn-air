using System.Text.Json;

namespace CAT.Windows.Services;

public sealed class LocalMemoryStore
{
    private readonly string _directory = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CAT");
    private string FilePath => Path.Combine(_directory, "memory.json");

    public IReadOnlyList<string> GetAll()
    {
        try
        {
            if (!File.Exists(FilePath)) return [];
            return JsonSerializer.Deserialize<List<string>>(File.ReadAllText(FilePath)) ?? [];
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
        File.WriteAllText(FilePath, JsonSerializer.Serialize(items, new JsonSerializerOptions { WriteIndented = true }));
    }

    public void Clear()
    {
        if (File.Exists(FilePath)) File.Delete(FilePath);
    }
}
