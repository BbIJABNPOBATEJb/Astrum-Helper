Astrum Helper — client-side Fabric mod for players of the Astrum Minecraft server (astrummc.net).
Source code, releases and full description: https://github.com/BbIJABNPOBATEJb/Astrum-Helper   License: MIT.
The code is not obfuscated; every release jar is built from the published sources.

WHAT IT DOES
  * Shows a notice when joining Astrum fails or its resource pack does not load, explains the likely cause and the fix.
  * Draws an optional performance HUD (FPS, frame graph, CPU/GPU/RAM load, ping).

WHAT IT CONNECTS TO (HTTPS only, nothing else)
  * https://helper.artembb.net:28950 and the fallback https://helper-ru.artembb.net:28950 — the Astrum receiver:
      GET  /kb      signed (Ed25519) database of known problems: plain JSON data, never code;
      POST /report  a problem report, only after the player's consent (asked every time by default).
    Its certificate is astrumhelper/receiver.crt inside this jar; certificate and host name checks are the standard Java ones.
  * Only while a diagnosis runs: the Astrum server the player was joining (DNS lookup, one TCP connection, ping),
    the Astrum resource pack address, and public DNS servers 77.88.8.8, 1.1.1.1, 8.8.8.8 ("is there internet at all").
  * When joined to Astrum, one empty plugin message astrum_helper:hello/<version>/<full|anon> (can be switched off).

WHAT IT NEVER DOES
  * never reads the access token, passwords, chat, cookies, browser or other programs' files;
  * never downloads or runs code, never starts programs, never edits other mods, never changes system settings;
  * never works on servers other than Astrum, never sends names of other players or addresses of other servers.

REPORTS
  Also included in every report: which important files (shaders, fonts) the enabled resource packs change and which mods
  patch the parts of the game that joining, the pack and the HUD depend on. File names only, never file contents.
  Anonymous by default: no nickname, UUID, IP, Windows user name. "Full information" is a separate switch, off by default:
  it adds nickname, UUID, IP, launcher, computer and Windows user name, disk sizes, mod file names and key bindings.
  "What's inside?" in the report window shows the exact text before it is sent. Details: README in the repository.

NATIVE CALLS (through JNA shipped with Minecraft, read-only, HUD only)
  nvml.dll / libnvidia-ml.so, pdh.dll — GPU load and temperature. Can be switched off with the GPU rows of the HUD.
  OSHI (shipped with Minecraft) — CPU load; during a diagnosis process names are compared with a short list of VPN and
  DPI-bypass programs that are known to break the connection; only matches from that list are used.
