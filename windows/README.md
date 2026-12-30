# CAT Windows — Foundation 0.1

This is the first independent Windows desktop companion for CAT. It is separate from the Android CAT CPN AIR web prototype.

## Requirements
- Windows 11
- .NET 10 SDK to build CAT

## Quick setup
1. Download the ZIP for the `feature/cat-windows-foundation` branch from GitHub and extract it.
2. Install the .NET 10 SDK for Windows.
3. Open PowerShell in the extracted repository folder.
4. Run:

```powershell
winget install Microsoft.DotNet.SDK.10
```

If WinGet is unavailable, use the official .NET Windows installer: https://dotnet.microsoft.com/download/dotnet/10.0

## Build and run in development
From the repository root:

```powershell
dotnet --version
dotnet build .\windows\CAT.Windows\CAT.Windows.csproj --configuration Release
dotnet run --project .\windows\CAT.Windows\CAT.Windows.csproj
```

## Create a portable Windows folder
From the repository root, run:

```powershell
powershell -ExecutionPolicy Bypass -File .\windows\build-cat.ps1
```

The script publishes a self-contained Windows x64 application into `windows\publish\win-x64`. Open that folder and run `CAT.exe`. The published folder can be copied to another Windows 11 PC; the .NET runtime does not need to be installed separately.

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
