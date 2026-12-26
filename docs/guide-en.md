# SkyADB(CutePZY fork) User Guide

SkyADB(CutePZY fork) is an ADB debugging and device management tool that runs on an Android phone. It connects to and manages target Android devices (phones, tablets, TVs, boxes, etc.) via wireless ADB / wireless debugging pairing / USB OTG, with built-in screen mirroring, app management, file management, Shell, system status, and other common capabilities.

> This project is a fork of [CN-QiuWan/SkyADB-Pro](https://github.com/CN-QiuWan/SkyADB-Pro), whose upstream is [sky22333/skyadb](https://github.com/sky22333/skyadb). It is licensed under GPL-3.0.

This is the English edition of the SkyADB user guide ([Chinese version](guide.md) · [Traditional Chinese version](guide-zh-TW.md)). It can be viewed in the app under Settings → User guide (the app fetches the Simplified Chinese, Traditional Chinese, or English edition matching the app language, with a local cache). If the in-app edition is out of date, re-enter the page to refresh.

---

**Contents**

- [1. Installation and Updates](#1-installation-and-updates)
  - [Scope](#scope)
- [2. Connecting Devices](#2-connecting-devices)
- [3. Device Details](#3-device-details)
  - [3.1 Fastboot Actions](#31-fastboot-actions)
- [4. Screen Tools](#4-screen-tools)
- [5. App Management](#5-app-management)
- [6. File Management](#6-file-management)
  - [6.1 Browsing and Selection](#61-browsing-and-selection)
  - [6.2 Open With Dialog](#62-open-with-dialog)
  - [6.3 Upload and Download](#63-upload-and-download)
  - [6.4 Copy, Move, and Conflict Handling](#64-copy-move-and-conflict-handling)
  - [6.5 Properties and Permissions](#65-properties-and-permissions)
  - [6.6 Batch Rename](#66-batch-rename)
  - [6.7 Sharing and Other Operations](#67-sharing-and-other-operations)
- [7. System Tools](#7-system-tools)
  - [7.1 Enable ADB TCP Port](#71-enable-adb-tcp-port)
  - [7.2 Shell and ADB Shell](#72-shell-and-adb-shell)
  - [7.3 Other System Tools](#73-other-system-tools)
- [8. Settings](#8-settings)
  - [8.1 Connection and Display](#81-connection-and-display)
  - [8.2 Updates and Diagnostics](#82-updates-and-diagnostics)
  - [8.3 User Guide and About](#83-user-guide-and-about)
  - [8.4 GitHub Mirror](#84-github-mirror)
    - [Advanced Configuration](#advanced-configuration)
- [9. ADB Shell Command Reference](#9-adb-shell-command-reference)
- [10. FAQ](#10-faq)
- [11. Build and Development](#11-build-and-development)
- [12. Credits and License](#12-credits-and-license)

---
## 1. Installation and Updates

- Go to the [Releases page](https://github.com/ThePZY3473/SkyADB/releases/latest) to download the latest `SkyADB-{version}-release.apk` (universal package with arm64-v8a, armeabi-v7a, x86_64 and x86), or pick the smaller `SkyADB-{version}-release-{abi}.apk` matching your device ABI. After installation, the app is shown as `SkyADB(CutePZY fork)` on the home screen.
- Every release file (the universal package and the four ABI packages) comes with a matching `.sha256` file, and the checksums are also written in the Release notes. After downloading, run:

```bash
sha256sum -c SkyADB-{version}-release.apk.sha256
# Same for ABI packages, e.g. SkyADB-{version}-release-arm64-v8a.apk.sha256
```

- Releases from v1.0.2 onward include the checksum file.
- In-app updates: go to Settings → Check for updates to check for the latest version. When a new version is found, you can download and install it directly in the app; downloads match the ABI package in `Build.SUPPORTED_ABIS` order and fall back to the universal package when nothing matches.
- Update checks, APK downloads, and online fetching of this guide all use the GitHub mirror you configure in Settings (see section 8.4). When no mirror is configured, GitHub official addresses are accessed directly.

### Scope

- Supported devices: Android 7.0 (API 24) or later.
- Build target: compileSdk 37, targetSdk 37.
- Android 17 local network: `ACCESS_LOCAL_NETWORK` must be declared and requested at runtime for mDNS discovery, subnet scanning, and WiFi ADB connections.
- Target devices: depends on whether the target device supports ADB over TCP / Wireless Debugging.

---

## 2. Connecting Devices

You can connect using any of the following methods on the home screen:

1. **Manual connection**: enter the target device IP and ADB port (default 5555).
2. **Wireless pairing**: enter the pairing IP, pairing port, and 6-digit pairing code to pair via Kadb Pairing.
3. **QR code connection**: scan the QR code on the target device's Wireless debugging page to automatically parse the pairing address and code, then pair and connect in one tap.
4. **LAN discovery**: Android NSD / mDNS is preferred for automatic ADB service discovery; if nothing is found, TCP scanning falls back to the configured scan ranges.
5. **USB OTG**: detect ADB / Fastboot interfaces over USB and connect directly after authorization.
6. **Recent devices**: saved automatically after a successful connection; tap a record to quickly fill in the connection details.
7. **Connection sharing**: generate a QR code for the current connection address so other devices can scan it and run the corresponding `adb connect`.

> Tip: first enable Developer options → USB debugging / Wireless debugging on the target device. On Android 11 and later, wireless debugging pairing or QR code connection is recommended.

### USB OTG Authorization and Original Mode

- **Authorization flow**: the first time you connect an ADB or Fastboot device over USB OTG, the system shows a USB permission request. Check "always allow" and confirm, and later connections to the same device do not ask again. If no prompt appears or the connection fails, replug the cable, make sure Developer options → USB debugging is enabled on the target device and that this host is allowed, and accept the system dialog.
- **Original adb / fastboot mode** (enable it in Settings → ADB / Fastboot implementation): the app uses the bundled Termux `android-tools` 37.0.1 (AOSP platform-tools `adb` / `fastboot` and their dependency libraries). For USB OTG, the app opens the device with `UsbManager` and hands the fd to the bundled binaries; wireless connections use a local `adb server`. Switching the implementation disconnects the current device and clears running tasks, so reconnect afterward. Switching to original mode and launching the app in original mode start the adb server automatically.
- **Differences and limits**: original mode supports only the single current device; extra ADB sessions (such as the AI tool `adb_connect`) are disabled with a message. All ADB and Fastboot operations (connect/pair, shell, file management, app management, screenshots, screen mirroring and camera, Fastboot actions, AI tools) go through the external binaries; local firmware ZIP parsing still happens in the UI. Original fastboot does not support the in-house `upload` operation; use `fetch` for partition pulls in AI tools. Screen mirroring and camera rely on `adb shell`, `adb forward` and scrcpy-server, so connect a device over USB or wireless first.
- **Relationship with Termux**: the bundled binaries come from Termux's `android-tools` package, are downloaded and verified by the app at build time, and ship with their own dependency libraries. You do not need the Termux app installed or access to its private directories. If you already use Termux, you can still run adb manually with `termux-usb`; however, this app manages its connections and server lifecycle itself, and if it shares a port with Termux's adb server (default 5037) they may interfere with each other, so change the in-app ADB server port to avoid conflicts.

---

## 3. Device Details

After connecting, you enter the device details page. It shows the device name, connection state, and system information (brand, manufacturer, model, device code, Android version, SDK, ABI, build, security patch, resolution, battery; over USB Fastboot it shows product, serial number, bootloader version, current slot, and userspace mode instead), and provides grouped tools:

- **Screen**: Control mode (mirroring), Watch mode, Screenshot, Virtual remote.
- **Apps**: App management, Local apps, Install APK, Online download.
- **Files**: File management, Upload to device, Pull from device, Storage.
- **System**: Enable ADB TCP port, Camera viewer, Media gallery, System status, System logs, Shell, ADB Shell.

Tapping the Connected status badge opens a reboot menu with Normal system, Bootloader, Recovery, and fastbootd. After confirmation the app sends the matching reboot command and disconnects on success; reconnect from the home screen after the device switches mode.

### 3.1 Fastboot Actions

After connecting to a device in Bootloader / Fastboot mode over USB OTG, the device details page switches to the Fastboot view (the summary is shown under System information, and the quick action groups are replaced accordingly):

- **Device summary**: expand System information to see the product, serial number, bootloader version, current slot, and userspace mode (Bootloader / fastbootd) read over Fastboot; fields the device does not provide show "Not provided by device". Tap the refresh button in the top-right corner to read it again.
- **Image actions**:
  - **Flash image**: choose a local image file, enter a partition name (optionally choosing the default / slot A / slot B), and confirm to write the target partition with progress and speed; when slot A or B is selected, do not include a slot suffix in the partition name.
  - **Boot image**: choose a local image file and confirm to boot it temporarily without writing to device storage.
  - **Firmware ZIP**: choose a firmware archive and browse its files; each entry can flash an image, boot an image, or save to the local device. Flashing / booting lets you set the partition and slot in the same way, and saving asks for a destination.
- **Device actions**:
  - **Slot management**: view the current active slot, choose A or B, and confirm to switch the active slot; the summary refreshes automatically when done. It cannot run while nothing is selected or the selected slot is already active.
  - **Fastboot command**: opens the Shell page to run one Fastboot protocol command at a time; pasted desktop commands with a `fastboot` prefix are also accepted (see section 7.2).
- **Confirmation and cancellation**: flashing, booting, and slot switching ask for confirmation first. A transfer can be canceled while running, and chunks already sent may already have been written. If a firmware ZIP export (save to local device) is interrupted, the destination file may be incomplete.

---

## 4. Screen Tools

- **Control mode**: real-time target screen mirroring based on scrcpy, with remote multi-touch and a right-side button column (Back / Home / Recents / Power / Volume / Audio / Privacy screen).
- **Watch mode**: view the screen only, without sending control actions.
- **Screenshot**: run `screencap` to pull a screenshot to the local cache and preview it; the save location is chosen by the user when needed.
- **Virtual remote**: uses a physical-remote-style panel with 17 keys including Wake, Power, Sleep, D-pad and OK, Back, Home, Menu, volume, mute, and media controls; it shows a single column in portrait and switches to a two-column layout in landscape. Custom key combinations are managed from the keyboard button in the top bar. Suitable for TVs, boxes, and other devices without touch input.

---

## 5. App Management

- **App management**: read the target device's app list and show each app's real name and icon from the target device; supports user / system filters, search, launch, stop, freeze / unfreeze, uninstall, and export, plus multi-select batch uninstall / export. Names and icons are read by a temporary probe process on the target device (reusing the bundled scrcpy server runtime). If the probe is unavailable, the list falls back to package names automatically; check the connection and refresh to retry.
- **Local apps**: list the local device's user apps, export a single APK, and install it to the target device.
- **Install APK**: choose a local APK to install on the connected device.
- **Online download**: download APK or regular files from HTTP / HTTPS links with progress, cancellation, and resume support; after downloading, install the APK to the device or push the file to the device.

---

## 6. File Management

File management uses a two-pane layout: the left pane browses local files and the right pane browses ADB device files; both open `/sdcard` by default. On Android 11 and later, if "All files access" permission has not been granted when entering File management, the system authorization page opens automatically. If permission is still not granted after returning, the top authorization banner and Authorize button remain so you can go to system settings again.

### 6.1 Browsing and Selection

- **Tap a file**:
  - Local file: the in-app "Open with" panel appears; choose an app to open it.
  - ADB device file: a confirmation dialog appears first; after confirming, the file is downloaded to the app cache directory and opened automatically. If the cache already has a file with the same name and size, it is reused; otherwise it is overwritten.
- **Tap a folder**: enters the folder when nothing is selected.
- **Tap any entry while something is selected** (including folders): toggles that entry's selection state.
- **Swipe an entry horizontally**: selects it. Two consecutive horizontal swipes select all entries between the two swiped entries (range selection).
- **Swipe tracking and spring-back**: the entry content follows the horizontal drag and springs back to its original position on release; the list itself does not scroll horizontally.
- **Tap a pane area or swipe the list**: moves the active pane to that pane; the two panes keep independent selection states.
- **Refresh**: tap the Refresh button in the bottom bar or pull down from the top of the list past the threshold to refresh the current pane only. This clears that pane's selection, swipe anchor, and paste highlight, keeps the clipboard, and does not affect the other pane.
- **Top path**: tap the top bar title to enter a path to jump to; the top bar also provides task list, clear selection, and jump to storage root (`/sdcard`) buttons. When the clipboard has content, a Paste button appears in the top-right: the first tap highlights it and shows the target folder, and a second tap pastes into the current folder of the active pane. Tapping elsewhere, switching the active pane, or refreshing cancels the highlight.
- **Bottom toolbar**: five fixed buttons from left to right: Back, Forward, Select all, Refresh, and Up. Back / Forward keep independent history per pane (opening folders, going up, jumping to root, path jumps, etc.). New navigation clears forward history; Back / Forward restore the folder and clear that pane's selection; refreshing is not recorded in history.
- **Long-press menu**: long-pressing an entry shows a rounded, bordered two-column action menu. Long-pressing an unselected entry targets only that entry without changing the existing selection; long-pressing a selected entry targets all selected entries. Actions: Open (single selection only), Upload / Download, Delete, Rename, Properties, New folder (always in the current folder), Copy, Move, and Share (enabled only when every selected entry is a file). Long-pressing empty space does nothing.

### 6.2 Open With Dialog

When opening a file, the app queries available apps through system APIs and shows the in-app "Open with" panel:

- A three-column grid shows app icons and names.
- The search button in the top-right expands a search field that filters by app name.
- The bottom-left button initially reads "Share via system"; tapping it opens the system share sheet and changes the label to "Open via app list", and tapping again switches back to the in-app list. Cancel at the bottom closes the panel.
- Tap an app icon to open the file with that app; if no app is available, a hint is shown.

> Local files are granted read access to the target app through the app's built-in FileProvider; remote files must be downloaded to the cache directory (`cache/downloads/`) before they can be opened.

### 6.3 Upload and Download

Upload / Download is started from the long-press menu: it shows "Upload" when the active pane is local and "Download" when it is the device.

- Long-press a file or folder and tap Upload / Download (for multiple selections it applies to all selected entries) to create a transfer task; folders are processed recursively.
- Uploads go to the other pane's current directory; downloads also go to the other pane's current directory.
- **Progress dialog**: shown after a task is queued, displaying the percentage, speed, transferred / total size, file count, and current file name.
- **Hide to background**: tap "Hide (continue in background)" in the progress dialog; the transfer continues in the background and the dialog closes.
- **Top task entry**: whenever tasks exist (including finished ones), the File management top bar shows a task button with a badge for the number of active tasks; tap it to view all transfer tasks.
- **Task list**: shows queued, transferring, completed, failed, and canceled tasks; running tasks can show progress or be canceled, failed tasks can be retried, and "Clear finished" at the bottom clears completed / failed / canceled records.
- **Cancel**: a queued or transferring task can be canceled; files already transferred are kept and not deleted.
- **Failure handling**: when a task fails, a failure dialog pops up automatically showing the error reason and suggestion. Tap "Retry" to restart the task from the beginning (progress and state are reset).
- **Serial queue**: tasks run one by one in creation order; later tasks show "Waiting for previous task to finish…". Each task can be canceled individually without affecting other queued tasks.
- Task records are kept only for the current File management page session and are not kept after the app restarts or after leaving the page.

### 6.4 Copy, Move, and Conflict Handling

- **Copy / Move**: tapping Copy or Move in the long-press menu immediately enters the pending-paste state, closes the menu, and shows a Paste button in the top-right; the existing selection is not changed. The clipboard is in-memory and is cleared after leaving the page or restarting the app.
- **Paste**: both panes share the top-right Paste button, which pastes into the current folder of the active pane. The first tap highlights it and indicates the target folder; a second tap executes the paste. Pasting across panes is equivalent to upload / download.
- **Same pane vs. cross pane**: within the same pane, local files use file APIs and the device side uses `cp` / `mv`; for cross-pane moves the source is deleted only after every item succeeds, and failures or cancellation keep the source.
- **Conflict dialog**: when an entry with the same name already exists at the destination (including copying within the same folder), "File already exists" shows the conflicting file name, the modified time and size of both the incoming and existing entries, and offers "Copy and replace / Move and replace", "Skip this file", or "Copy and keep both / Move and keep both", plus "Apply the same action to later conflicts". Keeping both automatically adds a suffix such as "name (1)"; replacing a same-named folder merges it and overwrites same-named files while keeping other files in the destination.

### 6.5 Properties and Permissions

- **Properties**: tap Properties in the long-press menu to view name, directory, type, size, modified time, permissions, owner, and group. Folder size is calculated recursively and shows "-" while loading or on failure. Multiple selections show a summary (item count, file count, folder count, total size).
- **Editing**: tap Change next to permissions, owner, or group to edit. The permission dialog offers read, write, and execute checkboxes for Owner / Group / Others, special permissions "Set UID / Set GID / Sticky", and an editable octal value at the bottom (e.g. `600`); owner and group use text input. Changing owner or group is not supported for local files; failures are shown in the dialog instead of crashing.
- **Copy all**: copies the current property text (or summary) to the clipboard; Close dismisses the dialog.

### 6.6 Batch Rename

- Long-press an entry in a multi-selection, or tap Rename on multiple selected entries in the long-press menu, to open the batch rename dialog. The default template is `{P}{S}`.
- Template variables: `{P}` name prefix (e.g. `abc` for `abc.txt`), `{S}` extension (e.g. `.txt`), `{T}` modified time, `{N}` a counter starting at N (e.g. `{0}`, `{1}`), and `{zN}` a zero-padded counter starting at N (e.g. `{z8}` → `08`, `09`, `10`, growing naturally beyond two digits).
- The extension is split at the last dot (not at the first character); hidden files such as `.nomedia` and folders use the whole name as `{P}` with an empty `{S}`.
- Supports Find / Replace and the "Use regular expression for find and replace" switch; leaving Find empty disables replacement. Variables are expanded first, then Find / Replace is applied.
- The time pattern defaults to `yyyy-MM-dd_HH-mm-ss`; tap "Time pattern" to edit it with a live preview, and tap More for the in-app format guide (year, month, day, hour, minute, second, zone, quarter, single-quote escaping, etc.; replace characters not allowed in file names such as `/` and `:` with safe ones).
- Tap Preview to see each "old name > new name", then confirm with Rename. Empty or invalid names show a hint; target name conflicts show the conflict dialog with Replace, Skip, or Keep both (automatic suffix), applicable to later conflicts.

### 6.7 Sharing and Other Operations

- **Share**: Share at the end of the long-press menu is enabled only when every selected entry is a file. Local files open the system share sheet directly, using multi-file sharing for multiple selections. Remote files first prompt "Cache required"; after confirmation they are downloaded to the app cache and then shared via the system. Folders cannot be shared.
- **Delete**: tap Delete in the long-press menu and confirm; deletion removes only the deleted entries and does not clear other selected entries.
- **Upload to device / Pull from device**: separate shortcuts on the Device details page, used to push local files to the device and pull device files to the local Download directory.
- **Storage**: overview of partitions and category usage on the target device.

---

## 7. System Tools

### 7.1 Enable ADB TCP Port

"Enable ADB TCP port" in the System group on the Device details page opens a port input dialog:

- The default value is `5555`; it can be changed to any port between 1 and 65535.
- After confirmation, the app first gets the device IP, then asks the device adbd to switch to TCP mode and automatically waits to reconnect.
- A brief device disconnect is normal; keep the phone and the target device on the same LAN.
- If automatic reconnection fails, return to the home screen and connect manually using the displayed new port.

### 7.2 Shell and ADB Shell

There are two similarly named entries in the System group with different purposes. Both support **live output**, a **Stop button**, history, and favorite commands; ADB Shell and Shell keep separate history and favorites, stored independently.

- **Shell**: runs commands on the target device (for example `getprop ro.product.model`). In ADB mode the command is sent to the currently connected device; in USB Fastboot mode it runs Fastboot protocol commands (also reachable from the Fastboot command shortcut on the device details page).
- **ADB Shell**: the host-side command entry. In original ADB mode the command is passed directly to the built-in adb binary, supporting all original adb subcommands (see section 9); in built-in kadb mode it still maps commands to the app's existing kadb session capabilities (whitelist in section 9).

The regular Shell accepts pasted desktop-client commands directly:

- In ADB mode a leading `adb shell` is stripped (for example, `adb shell getprop ro.product.model` is treated as `getprop ro.product.model`); commands without `shell`, such as `adb reboot bootloader`, are also accepted;
- In USB Fastboot mode a leading `fastboot` is recognized and converted to a protocol command (for example `fastboot getvar product` → `getvar:product`, `fastboot erase cache` → `erase:cache`, `fastboot reboot bootloader` → `reboot-bootloader`), while raw protocol syntax and OEM commands are preserved;
- Commands whose prefix does not match the current connection mode (for example `fastboot ...` pasted in ADB mode), or target-device commands that are not supported here (such as `adb devices`, `adb install`, `adb push`, desktop options like `-s` / `-d`, and `fastboot flash` / `boot` / `update`), are not executed and show a specific hint instead;
- Fastboot accepts one command at a time and does not allow multiple commands separated by line breaks.

Running and stopping (all modes of Shell and ADB Shell):

- While a command is running, stdout and stderr are appended in real time, the input field is temporarily disabled, and the execute button is replaced by **Stop**; only one command can run at a time.
- Tapping **Stop** cancels the current execution and terminates the underlying operation (external adb/fastboot process, shell stream, or Fastboot operation), preserves output already produced, shows "Stopped", and records the command in history; stopping is never reported as a command failure.
- Output is limited to about 1,000,000 bytes; excess output is truncated with a notice. When execution ends (or is stopped/timed out), all output is kept and the exit code or status is shown.
- Interactive stdin is not supported: data cannot be written to a running process; use the Stop button for long-running commands.

Additional notes for ADB Shell:

- Both original and kadb modes accept commands with or without the leading `adb` (for example `devices` is equivalent to `adb devices`);
- In original mode the command is tokenized using shell quoting/escaping rules and executed directly without `sh -c`; for example, the whole quoted part of `adb shell "echo hi && ls"` is passed as one shell argument;
- The working directory for original direct commands is the app-private writable directory `files/original-adb/shell`; relative paths resolve against it, while device paths should use absolute paths such as `/sdcard/...`. If the app cannot access shared storage, adb's error is shown verbatim;
- Original direct commands have a safety timeout of about 120 seconds; on timeout the process is terminated, produced output is preserved, and a timeout notice is shown. Commands that do not exit automatically, such as bare `adb shell` or `adb logcat`, stream output live and can be stopped manually;
- Successful original `adb connect`, `adb disconnect`, and `adb tcpip` commands synchronize the app connection state (see section 9). Failed commands or non-zero exit codes show adb's verbatim stdout/stderr and exit code instead of a fixed suggestion.

The host-side ADB Shell entry is not affected by the regular Shell prefix parsing. Section 9 describes command differences and support in both modes.

### 7.3 Other System Tools

- **Camera viewer**: select the rear / front camera and view the target device's image.
- **Media gallery**: browse media files on the target device.
- **System status**: real-time view of network, battery, storage, CPU, memory, screen brightness, system time, current app, and process list.
- **System logs**: read the target device's system logs and copy them.
- **AI Assistant**: see 7.4.

### 7.4 AI Assistant

- Open the **AI** tab in the bottom bar to use the AI chat page (available in both Material3 and Miuix interfaces). In the top-right settings, enter an OpenAI-compatible Base URL, API Key, and model name, fetch the model list, choose the Chat Completions / Responses protocol and execution mode (confirm before actions / automatic execution), and optionally authorize a local directory for AI file access. The API Key is encrypted with Android Keystore and stored in app-private storage. Starting a new session after leaving the app begins with a blank conversation; previous conversations can be selected or deleted inside the app.
- Send text, image, and file attachments; answers stream in with Markdown and table rendering, and generation or a running tool can be stopped at any time. Multiple MCP servers (Streamable HTTP, with optional Bearer token) can be configured, tested, and called by the assistant.
- After confirmation, the AI can call device tools to read device info, list remote files, run shell commands, manage additional ADB environments, discover/connect USB devices, run Fastboot commands and image transfers or inspect firmware archives, download files from HTTP(S) URLs, export installed app APKs, and read/write files in shared storage or the authorized directory. High-risk actions show a confirmation dialog by default and can be denied or interrupted. Tools and transfers use the app's existing device connections and Android permissions and never bypass system permissions. The ADB host command tool can also run host-side commands supported by the current implementation: original adb mode runs them directly with the built-in adb client (subject to available commands and device permissions), while built-in kadb mode supports common commands such as version, devices, get-state, get-serialno, connect, disconnect, tcpip, shell, reboot, root, unroot, remount, install, uninstall, push, pull, pair, and logcat. Command output is also sent to the AI service, and long-running commands can be stopped and interrupted at any time; device shell commands time out after 120 seconds by default. Original adb mode supports only the active device: the AI cannot connect or switch other devices directly, so use the app home screen to change devices.
- AI downloads are saved in the app's dedicated downloads directory and can be exported or deleted from the downloads list in the chat page. All AI conversation history, drafts, and attachment references stay on this device.

---

## 8. Settings

### 8.1 Connection and Display

- Default port, connection timeout, command timeout, scan ranges.
- Status refresh interval.
- Theme mode (Follow system / Light / Dark), Language (Follow system / Simplified Chinese / Traditional Chinese / English).
- Interface style (Material3 / Miuix, Material3 by default): switch at any time; takes effect immediately, and both interfaces share all features and settings.
- Mirror quality (Smooth / Balanced / HD / Custom), Camera quality (resolution / frame rate / bitrate).
- **ADB / Fastboot implementation**: built-in kadb and the in-house Fastboot module are used by default. Turning on "Use original adb / fastboot" and confirming switches both ADB and Fastboot, disconnects the current device, and starts the adb server automatically; launching the app in original mode also starts the adb server automatically. Switching back to built-in stops the external adb server. If automatic startup fails, use the device-page status bar to start or restart it manually. Material3 and Miuix behave identically.
- **ADB server port** (original mode only): defaults to 5037 and accepts 1024–65535; invalid input is flagged immediately and not saved. Saving automatically stops the server on the old port and starts it on the new port, so all connections must be re-established; in built-in mode the field is disabled or hidden.
- **ADB server status bar on the Device page**: in original mode the top of the Device page shows "Running normally / Not running" live, with Restart, Stop and Start buttons from right to left. Stop disconnects all external connections, Restart equals stop then start, and the state refreshes periodically. Built-in mode only shows "Running normally".

### 8.2 Updates and Diagnostics

- **Check for updates**: read the latest Release; download and install updates.
- **Diagnostic logs**: view recent errors to troubleshoot connection and feature issues.
- **Clear recent devices**: clear saved recent connection records.

### 8.3 User Guide and About

- **User guide**: opens the online page for this guide, loading the Simplified Chinese (`guide.md`), Traditional Chinese (`guide-zh-TW.md`), or English (`guide-en.md`) edition according to the current app language, with scrollable reading; shows the local cache for that language first and refreshes in the background; retry is available if loading fails.
- **Project address**: opens the official repository `https://github.com/ThePZY3473/SkyADB` (not affected by the mirror setting).
- **Contact**: `CutePZY@qq.com`. Long-press to copy the email and show "Email copied"; tapping does nothing.

### 8.4 GitHub Mirror

Accelerates guide fetching and update checks; the app **does not include any built-in mirror**.

- Enter a mirror domain under Settings → GitHub mirror, for example `mirror.example.com`.
- Enter only the domain (a port is allowed), **without `http://` or `https://`**; a protocol prefix causes an error hint and is not corrected automatically.
- Leave it blank to use GitHub official addresses.
- When a mirror is configured, the following official addresses are rewritten according to the templates:
  - Normal links (repository pages, raw files, Release downloads, etc. under `github.com`)
  - API links (endpoints under `api.github.com`, such as update checks)
- If a mirror request fails, the app does not fall back to official addresses automatically; to fall back, clear the mirror setting and retry.

#### Advanced Configuration

Tap "Advanced configuration" to expand two editable URL templates:

| Template | Default value | Applies to |
| --- | --- | --- |
| Normal link template | `https://{mirror}/{path}` | `github.com/...` |
| API template | `https://{mirror}/api/{path}` | `api.github.com/...` |

Placeholders:

- `{mirror}`: the mirror domain you entered above (without protocol).
- `{path}`: the path after the domain in the original link (without the leading `/`). For example, for `https://github.com/ThePZY3473/SkyADB` the `{path}` is `ThePZY3473/SkyADB`; with `mirror.example.com` the result is `https://mirror.example.com/ThePZY3473/SkyADB`.

Templates must start with `http://` or `https://` and contain both `{mirror}` and `{path}`; otherwise an error is reported and the value is not saved. Tap "Reset" to restore both templates to their defaults. Links on other domains (for example the mirror itself or other websites) are not rewritten.

---

## 9. ADB Shell Command Reference

The ADB Shell page has the same layout as the regular Shell page: enter a command to execute, view live output, use the Stop button, and use history and favorite commands (not shared with regular Shell). The leading `adb` can be omitted or included; quotes and backslashes are parsed as shell-style arguments. The prefix parsing described in section 7.2 applies only to the regular Shell; host commands such as `adb devices` on this page follow the rules below.

### Original ADB mode

Original mode invokes the built-in adb binary directly and passes arguments through, supporting all original adb subcommands and options, for example:

- `adb devices`, `adb version`, `adb help`, `adb get-state`, `adb get-serialno`
- `adb install [-r] <APK path>`, `adb uninstall <package>`, `adb shell pm list packages`
- `adb push <local path> <device path>`, `adb pull <device path> <local path>`
- `adb shell <command>`, `adb logcat [options]`, `adb bugreport`, `adb forward` / `adb reverse`, `adb backup`, and more
- `adb reboot [mode]`, `adb root` / `adb unroot` / `adb remount`, `adb pair <host[:port]> <pairing code>`
- `adb connect <host[:port]>`, `adb disconnect [host[:port]]`, `adb tcpip <port>`

Notes:

- The working directory is the app-private directory `files/original-adb/shell`; relative local paths for `push` / `pull` / `install` resolve against it, and device paths should use absolute paths such as `/sdcard/...`. If shared storage is unavailable, adb's error is shown verbatim.
- Interactive stdin is not supported. Commands that may run for a long time, such as bare `adb shell` or `adb logcat`, stream output live and can be stopped with the Stop button. A single direct command has a safety timeout of about 120 seconds; on timeout the process is terminated and produced output is preserved.
- Single-device limit: `-s` is not parsed for multi-device takeover. After a successful `adb connect`, the target is adopted as the current device (existing sessions are replaced/disconnected according to the single-device rule). After a successful `adb disconnect` that removes all connections or the current WiFi connection, the app connection is cleared and mirroring/camera are stopped (USB/Fastboot sessions are not affected by `adb disconnect`). After a successful `adb tcpip`, the device is treated as disconnected, the app connection is cleared, and you need to reconnect later. Read-only commands such as `adb devices` do not connect devices automatically.
- Failed commands (including non-zero exit codes) still show adb's verbatim stdout/stderr and exit code; judge by the output. Stop and timeout are reported separately and are not treated as ordinary command failures.
- Output exceeding about 1,000,000 bytes is truncated with a notice.

### Built-in kadb mode

Built-in kadb mode still uses the whitelist mapping below and does not require an adb binary or adb server. Unsupported options/commands or missing arguments show a clear hint. In single-device mode, target selection options such as `-s <serial>`, `-d`, and `-e` are ignored. To avoid blocking, `adb logcat` automatically adds `-d` when options such as `-d`, `-c`, `-g`, or `-t` are not provided.

| Command | Description |
| --- | --- |
| `adb version` | Show the built-in host command runner version information |
| `adb devices` | Show the current connected session (`List of devices attached`) |
| `adb get-state` / `adb get-serialno` | View the current connection state / serial (connection address) |
| `adb connect <host[:port]>` | Connect to the specified address, port defaults to 5555; replaces the current ADB session |
| `adb disconnect` | Disconnect the current ADB connection |
| `adb tcpip <port>` | Switch the device adbd to the specified TCP port (1-65535); the device disconnects and needs to reconnect later |
| `adb shell <command>` | Run a command on the device, e.g. `adb shell getprop ro.product.model` |
| `adb reboot [mode]` | Reboot the device or enter `bootloader` / `recovery` / `fastboot` / `sideload` / `sideload-auto-reboot`; in a USB Fastboot session it is translated to the corresponding Fastboot reboot command |
| `adb root` / `adb unroot` / `adb remount` | Send the corresponding adbd host service command; subject to device support (usually requires a userdebug / eng build) |
| `adb install [-r] <absolute APK path>` | Install an APK from a local path (`-r` and similar options are ignored; overwrite behavior is determined by kadb) |
| `adb uninstall <package>` | Uninstall the specified app |
| `adb push <local path> <device path>` | Push a local file or folder to the device |
| `adb pull <device path> <local path>` | Pull a file or folder from the device to a local path; if the local path is an existing directory, the original file name is kept |
| `adb pair <host[:port]> <pairing code>` | Pair with the device using a pairing code (the port must be specified explicitly) |
| `adb logcat [options]` | Read device logs; `-d` is added automatically when options such as `-d`, `-c`, `-g`, or `-t` are not provided |

Notes:

- Local paths in `push` / `pull` / `install` refer to paths **on the phone running SkyADB**, not on the target device.
- Commands such as `adb reboot`, `adb root`, and `adb remount` may disconnect or reboot the device; make sure the operation is safe before running them.
- The app has no adb server; in kadb mode `adb devices` only reflects the current app session, while in original mode it reflects devices on the built-in adb server.

---

## 10. FAQ

**Connection succeeded but actions say not connected?**
The device may have restarted adbd or switched its wireless debugging port; return to the home screen and reconnect.

**The app did not reconnect automatically after enabling the ADB TCP port?**
Some devices are slow to switch ports or restart adbd, or the device IP cannot be obtained. Connect manually on the home screen using the new port.

**Opening a file says no app is available?**
The system really has no app that can handle this file type, or the system restricts app visibility. Install a suitable app and retry.

**Do remote files have to be downloaded every time?**
No. Downloaded files are kept in the app cache directory and reused when the name and size match; they are downloaded again when the system clears the cache or the file size changes.

**Upload / download failed; what should I do?**
On failure, the app automatically shows a failure dialog where you can tap "Retry" to restart the task from the beginning; also check the device connection, target directory permissions, and available space.

**Update checks or guide loading fail after configuring a mirror?**
Make sure the mirror domain is reachable and forwards both normal links and `/api/` paths. You can adjust the templates in Advanced configuration, or clear the mirror to use official addresses and retry.

**Should I use ADB Shell or Shell?**
Use Shell for commands on the target device such as `getprop`, `ls`, `pm`; use ADB Shell for host-side adb commands such as `adb tcpip 5555`, `adb install`, and `adb reboot`.

**Cannot reach the developer?**
Send an email to `CutePZY@qq.com`, or long-press Contact on the Settings page to copy the email address.

---

## 11. Build and Development

```bash
# Requires JDK 21, the Android SDK, Python 3, patchelf, CMake 3.22.1 and NDK 27.2.12479018
./gradlew assembleRelease                       # universal package (all four ABIs)
./gradlew assembleRelease -PskyAbi=arm64-v8a    # single-ABI arm64-v8a package
```

CI automatically runs unit tests, Lint, and a Debug build on push / PR. The build check reads the version from the GitHub latest Release automatically (for example `v1.0.2` maps to `versionName` 1.0.2 and `versionCode` 100029, and `v1.0.2-English-fix` maps to `versionName` 1.0.2-English-fix and `versionCode` 100029; if reading fails, it falls back to the latest git tag) and injects it into the build. When the repository secrets `SIGNING_KEY_BASE64`, `KEY_ALIAS`, `KEY_STORE_PASSWORD`, and `KEY_PASSWORD` are configured, the Debug APK is signed with the release signing key (PRs from forks that cannot read secrets fall back to the default Debug signature). Release and beta builds are triggered manually by maintainers through the release workflows: the tag format is `v<major>.<minor>.<patch>` with an optional `-custom-suffix` (for example `v1.0.2-English-fix`); do not include `-beta` for beta builds because the workflow appends it automatically. `versionName` includes the custom suffix, while `versionCode` is still calculated from the base version, so different tags sharing the same base version also share the same `versionCode`; increment the base version when an in-app upgrade is required.

Signing keys are injected through environment variables and never written to source files; the keystore must be in JKS format, and signing is not enabled unless all four variables are set:

```bash
export SIGNING_STORE_FILE=/path/to/keystore.jks
export KEY_ALIAS=alias
export KEY_STORE_PASSWORD=password
export KEY_PASSWORD=password
./gradlew assembleRelease
```

The repository contains two Gradle modules, `:app` and `:fastboot`. Tech stack: Kotlin, Jetpack Compose + Material 3, Navigation Compose, Lifecycle ViewModel + StateFlow, Kotlin Coroutines / Flow, DataStore Preferences, Kadb 2.1.5, kadb-mdns 2.1.4, embedded Termux android-tools 37.0.1 (AOSP platform-tools adb / fastboot), scrcpy-server 5.0.1, bundled `:fastboot` module (fastboot-kt v1.0.3, ported from the upstream USB OTG Fastboot implementation), OkHttp 5.5.0 / Okio 3.18.2, CameraX (QR scanning camera), ZXing (QR parsing), Timber, JUnit.

The target-device app name / icon probe `src/probe/java/SkyAppsProbe.java` is compiled and converted to `assets/probe/classes.dex` during the build (using the Android SDK's `d8`); no manual generation is required.

The bundled original adb / fastboot binaries are never committed to Git. The `fetchAndroidTools` build task reads `scripts/android-tools.lock.json` (pinned versions and SHA-256 for Termux `android-tools` 37.0.1 and its dependency closure), downloads and verifies packages from the official Termux repository, then uses `patchelf` to rename dependency libraries to `libskyadb_dep_*.so`, rewrite NEEDED/SONAME and RPATH, and writes them to `jniLibs/<abi>/` (`libskyadb_adb.so`, `libskyadb_fastboot.so` and dependencies) plus `assets/external-tools/LICENSE.txt`. Regenerate the lock file with `python3 scripts/update_android_tools_lock.py`; the download cache defaults to `~/.cache/skyadb-android-tools` (override with `-PskyToolsCache=...`). As long as the packages for the required ABIs are cached and pass SHA-256 verification, the build can run offline (the script will not download them again, though patchelf, CMake/NDK and other local tools are still required). The USB fd bootstrap library `libskyadb_usb_shim.so` is compiled from `app/src/main/cpp/usb_fd_shim.c` with CMake/NDK; it receives the USB device fd from the in-app `UsbFdBroker` and exports it as `TERMUX_USB_FD`. Without an NDK locally, pass `-PskyUsbShim=false` to skip this library (USB OTG in original mode will then be unavailable and report a message). Each Release publishes the universal `SkyADB-<version>-<channel>.apk` and the `SkyADB-<version>-<channel>-{arm64-v8a,armeabi-v7a,x86_64,x86}.apk` packages with matching `.sha256` files; in-app updates match ABI packages in `Build.SUPPORTED_ABIS` order and fall back to the universal package when nothing matches.

Declared file `scrcpy-server-v5.0.1` (`assets/scrcpy/`) SHA-256: `764eb6f79811d5211fe9df341120882ba9994c7a61b897d7bf3fb662e53bc536`.

---

## 12. Credits and License

- [Kadb](https://github.com/flyfishxu/Kadb)
- [scrcpy](https://github.com/Genymobile/scrcpy)
- [ZXing](https://github.com/zxing/zxing)
- [Termux packages (android-tools / AOSP platform-tools)](https://github.com/termux/termux-packages)
- [Android Open Source Project platform-tools](https://android.googlesource.com/platform/system/core/)

This project is released under the **GNU General Public License v3.0** (GPL-3.0), SPDX identifier: `GPL-3.0-only`.

- Copyright (C) 2026 github.com/sky22333 (SkyADB)
- Copyright (C) 2026 CN-QiuWan (SkyADB-Pro)
- Copyright (C) 2026 ThePZY3473 (SkyADB(CutePZY fork))

You may freely use, modify, and distribute this software; when distributing it, you must retain the copyright notices and the full license text; derivative works must be open-sourced under the same license; this project comes with no warranty. See [LICENSE](../LICENSE) in the repository root for the full terms.
