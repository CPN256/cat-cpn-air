# CAT Windows — Foundation 0.1

This is the first independent Windows desktop companion for CAT. It is separate from the Android CAT CPN AIR web prototype.

## Requirements
- Windows 11, or a supported Windows 10 Enterprise/LTSC edition
- .NET 10 SDK

Microsoft lists .NET 10 as an active LTS release through November 14, 2028. Current .NET 10 support on Windows 10 is limited to Enterprise/LTSC editions; Windows 11 is supported. Confirm your exact Windows edition before installing the SDK.

## Build and run
Open PowerShell in the repository root and run:

```powershell
dotnet build .\windows\CAT.Windows\CAT.Windows.csproj
dotnet run --project .\windows\CAT.Windows\CAT.Windows.csproj
```

## Available in this foundation
- Native WPF desktop window
- Text conversation shell
- Local “remember that …” command
- Local “what do you remember about me?” command
- Memory review and clear control

## Local privacy
Memories are stored in:
`%LOCALAPPDATA%\CAT\memory.bin`

The file is protected using Windows DPAPI for the current Windows user account. The app does not upload these notes. If the Windows user profile is reset or moved to another account, the encrypted file may no longer be readable.

## Not connected yet
This first build does not connect to an online AI provider, web search, microphone, or Windows-wide automation yet. No API keys or personal data should be committed to the repository.

## Planned stages
1. Add configurable AI provider and safe conversation handling.
2. Add push-to-talk speech input and spoken responses.
3. Add web research with source citations.
4. Add Windows UI Automation with confirmation before consequential actions.
5. Add user-controlled startup/background options and settings.
