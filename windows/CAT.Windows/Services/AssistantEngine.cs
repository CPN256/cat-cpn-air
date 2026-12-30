namespace CAT.Windows.Services;

public sealed class AssistantEngine(LocalMemoryStore memory)
{
    public Task<string> RespondAsync(string input)
    {
        var text = input.Trim();
        var lower = text.ToLowerInvariant();

        if (lower.StartsWith("remember that "))
        {
            var note = text["remember that ".Length..].Trim();
            if (note.Length == 0) return Task.FromResult("Tell me what you would like me to remember.");
            memory.Add(note);
            return Task.FromResult("I've saved that on this Windows device. You can review or clear local memories from Personal memory.");
        }

        if (lower.Contains("what do you remember") || lower.Contains("show my memories"))
        {
            var items = memory.GetAll();
            return Task.FromResult(items.Count == 0
                ? "I don't have any saved memories on this device yet. Try: “Remember that my project is called …”"
                : "Here is what you have asked me to remember on this device:\n\n• " + string.Join("\n• ", items));
        }

        if (lower is "hello" or "hi" or "hey cat" or "hello cat")
            return Task.FromResult("Hello. I'm CAT, your Windows assistant. I can currently save and retrieve notes locally. My AI research and computer-control services are not connected yet.");

        if (lower.Contains("help"))
            return Task.FromResult("You can try:\n• “Remember that my project is called CAT CPN.”\n• “What do you remember about me?”\n• “Show my memories.”\n\nWeb research, natural AI conversation, voice and Windows app control are planned for later development stages.");

        return Task.FromResult("I received your message. This first Windows build is the local foundation: its AI provider and web research are not connected yet. You can already save information with “Remember that …” and retrieve it by asking “What do you remember about me?”");
    }
}
