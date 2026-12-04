# wIRC 2.0 — Design

A modern, single-jar IRC client for the desktop. Complete rewrite of wIRC 1.0; nothing from 1.0 is kept
except the name, icon and license (GPL-3.0). No compatibility with 1.0 settings.

## Goals

- **One jar, no installer.** Double-click `wirc.jar`; needs Java 25+ installed. All state lives in `~/.wirc/`.
- **Discord/Fluxer-style layout**, tuned for IRC conventions.
- **Readable code.** Plain Java, few dependencies, our own IRC protocol layer.
- **Platforms:** Windows first, then macOS, then Linux.

## Non-goals (v1)

DCC (file transfer and chat), bouncer-specific features (`chathistory`, ZNC playback), scripting/plugins,
embedded database, OS keychain integration, collapsible channel categories, link/image previews.

---

## Tech stack

| Concern       | Choice                                                    |
|---------------|-----------------------------------------------------------|
| Language      | Java 25 (`--release 25`)                                  |
| UI            | Swing + FlatLaf, custom "wIRC Dark" theme                 |
| JSON          | Gson (small, no transitive dependencies)                  |
| Build         | Maven, `maven-shade-plugin` → single runnable jar         |
| Tests         | JUnit 5/6 (protocol parser, model, config)                |

### Old-Java launcher

`Main-Class` is `com.wisteso.wirc.launcher.Launcher`, compiled separately with `--release 8`. It checks
`java.specification.version`; on 25+ it starts the real app by reflection, otherwise it shows a dialog
("wIRC needs Java 25 or newer" + download link) instead of a cryptic `UnsupportedClassVersionError`.
It is the only class not compiled for Java 25 and must stay tiny and dependency-free.

---

## Layout

```
┌────┬──────────────┬──────────────────────────────────┬─────────────┐
│ ●  │ Network name │ # channel │ topic                │ OPS — 2     │
│ ●  │──────────────│──────────────────────────────────│  nick       │
│ ●  │ Status       │ nick  Today at 14:02             │ VOICED — 1  │
│    │              │       message                    │  nick       │
│ +  │ CHANNELS     │ 14:02 continuation (on hover)    │ MEMBERS — 4 │
│    │ # java       │                                  │  nick       │
│    │ # wirc       │                                  │  nick (away)│
│    │              │                                  │             │
│    │ DIRECT MSGS  │                                  │             │
│    │ kestrel      │ ┌──────────────────────────────┐ │             │
│    │ [me · TLS ⚙] │ │ Message #java                │ │             │
└────┴──────────────┴──────────────────────────────────┴─────────────┘
 rail   sidebar      chat                               user list
```

### Server rail (far left)
- One round node per network. Well-known networks get their logo, picked by server host
  (`*.libera.chat`, `*.freenode.net`, `*.undernet.org`, `*.hybridirc.com`, `*.skychatz.org`,
  `*.chatlife.net`); others show initials. Logos fade while disconnected. Later: a custom image per network.
  - Source art is in `art/servers`; `tools/MakeNetworkIcons.java` turns it into the 96 px icons the
    app ships. Steps for adding a logo are in `art/servers/README.md`.
- Active node morphs from circle to rounded square (hover too), Discord-style.
- Left-edge pill: short = unread activity, tall = selected.
- Badge with the count of unread mentions/DMs, in the accent colour.
- `+` node at the bottom adds a network. Nodes are drag-reorderable.

### Channel sidebar
- Header: network name. (Connect/disconnect, edit and remove are on the server node's right-click menu.)
- **Status** (the server console) is always the first entry.
- Group **Channels**: joined channels plus pinned channels. Pinned channels auto-join on connect.
  A pinned channel we're not in (kicked, parted, join failed) is shown dimmed; clicking it re-joins.
  Right-click: leave/join, pin/unpin. The header's `+` asks for a channel to join.
- Group **Direct messages**: open queries for this network. The header's `+` asks for a nick to message.
- Channel names show their leading `#`s faint: `# java`, `## chat` (Libera community channels).
- Groups are separated by spacing and small uppercase headers only — no divider lines.
- Unread = bold/brighter name; mention = accent badge with count.
- Footer: own nick, connection state (Connected · TLS), and a gear (a 32 px rounded square, centred)
  that opens Settings.

### Chat area
- Header bar: `#` + channel name, topic (single line, full text on hover / click).
- **Discord-style grouping**, no avatars: a header line (coloured nick + "Today at 14:02") starts a group;
  consecutive messages from the same nick within ~5 minutes are continuation lines.
- Hovering any message highlights its row slightly and shows its time in the left gutter
  (where Discord would put the avatar).
- Messages that mention you: faint accent tint + accent left bar.
- Joins/parts/quits/nick changes/modes: compact, muted single lines (optionally collapsed into one
  "3 joined, 1 left" line later).
- mIRC formatting (colours, bold, italic, underline, reverse, reset) rendered; option to strip.
- URLs clickable. No previews in v1.
- Input: rounded field, `/commands`, Tab nick completion, Up/Down history, confirm multi-line pastes.
- Under the input: "**kestrel** is typing…" with pulsing dots, from IRCv3 typing notifications
  (`TAGMSG` with `+typing`; "active" lapses after 6 s, "paused"/"done" or a message clears it). A typing
  notification never opens a direct message by itself.
  wIRC sends its own (`TAGMSG` with `+typing`) when the server has `message-tags`: "active" when typing starts
  and at most every 3 s after, "paused" after 5 s without keys, "done" when the text is cleared or you
  switch away; sending the message needs nothing. `/commands` and Status don't count.
  Both are settings: show others typing; let others see you typing.

**Rendering approach:** a custom `MessageView` component rather than `JTextPane`/HTML, because
per-message hover highlight, gutter timestamps and grouping are awkward in Swing's text components.
It lays out each message with `TextLayout`, only paints visible rows, and implements its own
selection/copy. More work up front, far easier to make look right.

### User list
- Grouped by highest prefix: Owners / Admins / Ops / Half-ops / Voiced / Members (empty groups hidden),
  header shows count. Alphabetical within a group (using the server's CASEMAPPING).
- Away users dimmed (via `away-notify`).
- Double-click opens a DM; right-click menu (whois, DM, op actions when permitted).

---

## Theme — "wIRC Dark"

FlatLaf custom theme: `WircDarkLaf extends FlatDarkLaf` with a `WircDarkLaf.properties` file overriding
colours and arcs. Darcula, One Dark, Nord and a light theme selectable in settings later.

| Token            | Value      | Use                                        |
|------------------|------------|--------------------------------------------|
| rail             | `#17181c`  | server rail                                |
| sidebar          | `#1f2126`  | channel sidebar, user list                 |
| chat             | `#26282e`  | chat area                                  |
| hover            | `#2c2f36`  | message hover, list hover                  |
| selected         | `#2f323a`  | selected channel, input field              |
| text             | `#dbdee1`  | normal text                                |
| text-muted       | `#8e939c`  | channel names, topic                       |
| text-faint       | `#7d828c`  | timestamps, group headers                  |
| **accent**       | `#F26B1D`  | hotrod orange: badges, active node, mention bar, focus |

Arcs: 6px list rows, 10px input/buttons, 14px active server node. Font: system UI font
(Segoe UI on Windows, SF on macOS) via FlatLaf defaults.

---

## Architecture

```
com.wisteso.wirc
├── launcher     Launcher (Java 8 bytecode) — version check, then starts App
├── App          bootstraps: config, theme, main window
├── irc          IRC itself — no Swing imports
│   ├── protocol  IrcMessage (parse/serialize @tags :source COMMAND params), Source, Numerics,
│   │             ISupport (005 tokens), CaseMapping, PrefixModes, ModeChange, Ctcp, Formatting
│   ├── net       IrcConnection (plain/TLS socket, reader + writer virtual threads, keep-alive PING),
│   │             FloodControl (token bucket), LineDecoder (UTF-8, Windows-1252 fallback), ServerAddress
│   └── session   IrcSession (registration, CAP, SASL PLAIN, nick fallback, PING, reconnect back-off),
│                 SessionConfig, SessionEvent (sealed: StateChanged, Info, Received, …), SessionState
├── core         EventRouter (session events → buffers, members, topics, CTCP replies, rejoin),
│                StatusFormatter, Highlighter (nick mentions), ClientInfo (name, version),
│                ServicesPasswords (masks passwords in messages to NickServ)
├── model        Network, Buffer (lines + unread/mentions), Channel (members, topic), Member, Line, LineKind
│                — data only, used on the EDT only
├── command      CommandLine (/name args), CommandDispatcher (runs what the user typed), MessageSplitter
├── config       NetworkSettings, NetworkStore (networks.json), Settings, SettingsStore (settings.json),
│                WircHome (~/.wirc or -Dwirc.home), PrivateFiles (owner-only, atomic writes)
├── log          ChatLogger (writes on a background thread, loads backlog), LogFormat, BacklogReader
└── ui           MainWindow: owns the networks and decides what each column shows
    ├── chat        ChatPanel (header, messages, input with Tab completion), MessageView, MessageRow, UrlFinder
    ├── sidebars    ServerRail, ChannelSidebar, UserListPanel
    ├── components  reusable widgets: Surface, HeaderBar, SidebarItem, GearIcon
    ├── dialogs     NetworkDialog (add/edit), SettingsDialog, PromptDialog (one line: channel to join,
    │               nick to message), Forms (shared form layout)
    └── theme       WircDarkLaf (+ .properties), Palette, NickColors
```

Packages are split into themed sub-packages (`core`, `net`, `ui`, …) once they collect classes that do
clearly different jobs.

### Threading
- Each connection's reader and writer run on **virtual threads**.
- The reader hands each line to `IrcSession`, which parses it, updates its own state under its lock
  and reports `SessionEvent`s through an `Executor` — the UI passes `SwingUtilities::invokeLater`,
  tests pass `Runnable::run`. **The model is only touched on the EDT**, so it needs no locking.
- Outgoing lines go through a queue with flood protection (token bucket: burst 5, then 1 line / 2 s).
  Registration lines skip the pacing; PONG and QUIT jump the queue.

### IRC v1 feature set
- TLS by default (port 6697), plain allowed (6667). Accept-invalid-cert option per network (off).
- Registration: `CAP LS 302`, `NICK`/`USER`, SASL PLAIN, nick-in-use fallback (`nick_`, `nick__`).
- Account login, per network (`AccountLogin.Method`):
  - **Automatic** (default): SASL PLAIN if the server offers it; otherwise, or if SASL fails,
    `PRIVMSG NickServ :IDENTIFY <account> <password>` right after registration.
  - **SASL only**, or **NickServ only**.
  - The automatic IDENTIFY is never shown (its echo-message echo is dropped); passwords the user types
    to NickServ are masked on screen. Registering a nick stays manual: services differ in how they confirm.
- IRCv3 caps when offered: `server-time`, `message-tags`, `multi-prefix`, `away-notify`,
  `account-notify`, `extended-join`, `chghost`, `echo-message`, `batch`, `cap-notify`, `sasl`.
- PING/PONG, auto-reconnect with backoff, re-join channels after reconnect.
- CTCP: ACTION, VERSION, PING, TIME. Others ignored.
- Commands: `/join /part /msg /query /me /nick /topic /mode /kick /ban /whois /away /quit /raw` (+ aliases).

---

## Files in `~/.wirc/`

```
~/.wirc/
├── settings.json      general preferences: chat (24-hour clock, time on every message), typing (show
│                      others, send mine), logging (on, backlog size), window bounds
├── networks.json      networks in rail order: server, nick, login, pinned channels, connect on startup
├── icons/             custom server node images
└── logs/<network>/<channel-or-nick>/YYYY-MM-DD.log
```

- Passwords are stored in plain text in `networks.json` in v1. Every save restricts the file to the
  current user (POSIX perms on macOS/Linux, ACL on Windows). Optional master password later.
- `networks.json` has a `version` field. Saves go to a temporary file that's then moved over the old one;
  a file that can't be parsed is renamed to `networks.json.broken-<time>` rather than overwritten.
- `settings.json` is read field by field: anything missing or of the wrong type takes its default, so
  older and newer files both load. Defaults: 24-hour clock, typing shown and sent, logging on with 100
  lines of backlog. The window's position is saved on exit and only restored if it's still on a screen.
- Chat logging is a setting, on by default. Channels and direct messages are logged; Status isn't.
  Logs are UTF-8 plain text, local time:
  `[2026-12-02T14:02:11] <kestrel> message`, `* kestrel waves`, `-ChanServ- notice`, `*** fen joined.`
  Writing happens on one background thread, so the UI never waits for the disk.
- `<network>` is the display name the user gave the network, else the server host: the name the server
  announces arrives only after connecting, and the folder must be the same before and after.
  Channel and nick folders are lowercased (IRC ignores case).
- When a channel or direct message opens (pinned channels open at startup), the last 100 messages
  (setting, 0–1000) are loaded from the log as backlog: messages only, no joins/parts, reading just
  the end of each day's file. Backlog isn't unread and isn't written again. Logging off also means
  no backlog.
- Channel/nick names in paths are sanitised (`/ \ : * ? " < > |` and leading dots replaced).

---

## Keyboard

| Keys               | Action                         |
|--------------------|--------------------------------|
| Ctrl+K             | quick switcher (fuzzy)         |
| Alt+↑ / Alt+↓      | previous / next buffer         |
| Ctrl+Alt+↑ / ↓     | previous / next network        |
| Alt+Shift+↑ / ↓    | previous / next unread buffer  |
| Tab                | nick completion                |
| ↑ / ↓ (in input)   | input history                  |
| Ctrl+W             | close/part current buffer      |

## Notifications

Desktop notification (system tray `TrayIcon.displayMessage` on Windows) and optional sound on mention or DM
while the window is unfocused. Optional minimise/close to tray.

---

## Milestones

1. **Skeleton** — Maven build, launcher, themed empty window with the four regions. *(done)*
2. **Protocol** — `IrcMessage` parser + tests, `IrcConnection`, registration, CAP/SASL, Status buffer. *(done)*
3. **Core UI** — server rail, sidebar, `MessageView`, input bar, user list, joining/chatting/DMs. *(done;
   pinned channels need saved settings and arrive with milestone 4)*
4. **Persistence** — networks.json, network editor, pinned channels, automatic login, join/DM
   buttons, settings.json and the Settings dialog, sending typing notifications, chat logs + backlog.
   *(done)*
5. **Comfort** — notifications, tray, quick switcher, keyboard shortcuts, mIRC formatting, unread tracking.
6. **Polish** — macOS pass, theme variants, server icon generation, release jar on GitHub.
