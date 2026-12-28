# Companion daemon

Turns your phone into a trackpad + keyboard for this PC. Works on KDE Plasma and
Hyprland (it injects through `/dev/uinput`, below the compositor).

## Install (CachyOS / Arch)

```fish
cd companion/daemon
python -m venv .venv
.venv/bin/pip install -r requirements.txt
```

Runtime tools: `libxkbcommon` (any Wayland desktop has it) and `wl-clipboard` for the
paste fallback.

## uinput permission and start at boot

The daemon starts with your user manager at boot, before anyone logs in, so the phone
works at the login screen too. That needs a dedicated `uinput` group (the default
`uaccess` ACL only covers a logged-in session) and lingering for your user:

```fish
sudo groupadd --system uinput
sudo usermod -aG uinput $USER
sudo install -m644 90-companion-uinput.rules /etc/udev/rules.d/
sudo install -m644 companion-uinput.conf /etc/modules-load.d/
sudo udevadm control --reload; and sudo udevadm trigger --sysname-match=uinput
loginctl enable-linger $USER
```

Then reboot. Don't add yourself to the `input` group: that would also give every process you
run read access to your physical keyboard. The `uinput` group only allows creating virtual
devices. Desktop-only tools (windows, apps, screenshots, typing tools) answer "no desktop session
yet" until you log in; the daemon notices logins and logouts by itself.

## Run

```fish
.venv/bin/python companion_daemon.py              # layout follows the compositor
.venv/bin/python companion_daemon.py --layout gb  # or force an XKB layout
.venv/bin/python companion_daemon.py --no-clipboard
```

It prints the LAN address and the pairing token (also stored in
`~/.config/companion/token`). Enter both in the phone app once.

## Typing

The daemon reads the keymap the compositor is using (Hyprland: `hyprctl devices`,
KDE: `~/.config/kxkbrc`, else `localectl`) on every connection and types through it.
Characters the layout can't produce (ŵ ŷ, emoji, etc.) are pasted: the daemon puts
them on the clipboard marked sensitive (so cliphist/Klipper skip them), sends Shift+Insert
(Ctrl+Shift+V for terminals on Hyprland), then restores your previous clipboard. Only
one format of the old clipboard is restored (e.g. plain text from a browser copy,
not its rich-text version).

## Autostart

```fish
systemctl --user enable ~/companion/daemon/companion.service   # links and enables (default.target)
systemctl --user start companion
```

Use `enable <full path>` rather than a hand-made symlink: `systemctl reenable`/`disable`
deletes a linked unit file, symlink included.

## Security notes

- The token never crosses the network: the phone proves it knows it with an
  HMAC over a one-time nonce.
- Traffic itself is plain `ws://`. Fine on your home LAN. Away from home, go over
  Tailscale/WireGuard rather than exposing port 8765 to the internet.
- Whoever has the token controls your mouse and keyboard. Keep the token file private
  (it is created `chmod 600`). Delete it and restart to rotate.
- Firewall: allow TCP 8765 from the LAN only, e.g. `sudo ufw allow from 192.168.1.0/24 to any port 8765 proto tcp`.

On KDE the unit also sets flat pointer acceleration for the virtual device only
(`kcminputrc`, group `[Libinput][4660][22136][companion-virtual-input]`), so KWin doesn't
apply its own acceleration on top of the app's.

## AI chat (optional)

Put an Anthropic API key in `~/.config/companion/ai.toml` (the daemon enforces mode 600)
and restart the service. Other settings are documented at the top of `ai.py`:

```toml
api_key = "sk-ant-..."
```

With no key, the daemon doesn't advertise `chat` and the app hides the chat UI. The key
never leaves the PC and is never logged. Set `daily_token_cap` to bound the spend.

Things the AI does that you might not want (typing, closing windows, opening links,
screenshots, reading the clipboard, running your saved commands) always show an
Allow/Deny card on the phone first, and no answer means no. To give it a few safe
commands, list them in `ai.toml`; it can only pick a name, never add arguments:

```toml
open_url_allow = ["youtube.com"]   # links to these open without a card

[commands.updates]
description = "Check for package updates"
argv = ["checkupdates"]
```

Routines are saved sequences it can run by name, with one Allow/Deny card if any step
needs approval. Steps use the tools' own arguments:

```toml
[routines.work]
description = "Start work: browser, quiet volume"
steps = [
  { tool = "launch_app", app = "firefox" },
  { tool = "set_volume", action = "set", percent = 30 },
]
```

Bad routines are skipped at startup with a line in `journalctl --user -u companion`.
Things you ask it to remember go in `~/.local/share/companion/memory.toml`, which you can
edit by hand. It refuses anything that looks like a password or key.

To let it read your homelab's stats (read-only, via Glances' web API, `glances -w`):

```toml
[homelab]
url = "http://192.168.1.10:61208"
api = "/api/4"        # "/api/3" if the homelab runs Glances 3
# user = "..."        # only if Glances was started with --password
# password = "..."
```

## Spend, audit log, token, Wake-on-LAN

- `daily_budget_usd` in ai.toml (default 1.0, 0 = off) caps estimated spend per day across chat
  and computer use; the phone shows "Spent today".
- Everything the AI does is logged to `~/.local/state/companion/audit.jsonl` (no screenshots,
  clipboard or command output; typed text cut to 40 chars). Ask the AI "what did you do?".
- `companion_daemon.py --rotate-token` makes a new pairing token (restart the service and
  re-pair the phone afterwards). Failed logins from one address are rate-limited.
- The phone's Wake PC button appears only once Wake-on-LAN is enabled on the wired NIC:
  `nmcli c modify "Wired connection 1" 802-3-ethernet.wake-on-lan magic`, reconnect, and enable
  wake-on-LAN / "Resume by PCI-E" (and disable ErP) in the BIOS.
- Wake PC is a LAN broadcast, which doesn't cross Tailscale or WireGuard. To use it away from home, run
  `tools/wol_relay.py --mac <PC MAC> --broadcast <LAN broadcast address>` on an always-on machine at home, let UDP
  40009 in from the VPN only, and put that machine's VPN address in the app under "Wake relay".
