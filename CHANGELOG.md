# Changelog

## 0.12.12

- No blank flash when full screen returns to the preview: the last picture stays until video resumes.
- Closing the floating window closes the app, and background refreshes no longer leave it running.

## 0.12.11

- Leaving full screen shows the whole home page at once, not the preview box first.

## 0.12.10

- On a phone held sideways the menu is laid out as it is upright: full spacing, with Search,
  Profiles and Settings at the bottom.

## 0.12.9

- **Faster cursor on TVs.** Guide cells take one press each, side menus open at once, and only the
  highlighted row shrinks or scrolls long text.
- Screen fit is always automatic; the setting is gone.
- Headset and media buttons, voice "pause" and now-playing controls work during playback.
- Switching between the preview and full screen carries on without repeating a few seconds.
- The Settings cog stays on screen when a phone is held sideways.
- The cursor no longer cuts into text or draws two outlines, and the player buttons fit one line.

## 0.12.8

- **TVs: the picture fits the screen.** Every TV size and resolution now draws the same layout,
  menus stay clear of the edges, and the cursor outline no longer spills past what it marks.
- **Screen fit setting** (Settings → Display) for TVs that crop more or less than usual.
- Poster grids are evenly spaced.
- Rounder cursor outline, and provider names no longer show codes such as `&amp;`.

- **Exit really closes the app.** Choosing Exit, or swiping OpenTV away, now ends it completely.
  A recording in progress carries on.
- No more false "OpenTV closed unexpectedly" screen after the phone or TV clears the app from the
  background.
- A channel that opens with sound but no picture now reconnects by itself.
- Leaving the app during a film closes the connection to your provider.
- The GitHub edition is now a separate app (still named OpenTV), so Google Play no longer tries to update it. Add your provider again after installing it.
- Channels show a picture sooner after you change channel.
- Channels whose sound the device can't decode (for example AC-3) are no longer silent.
- A `get.php` playlist link is now added as the Xtream account behind it, so movies and series load.
- Large catalogues are read one entry at a time, using much less memory.
- **Nothing is cut off.** Long text shrinks to fit, then scrolls; player buttons wrap onto a new line.
- **Vivid picture.** Optional richer colour and contrast in the full-screen player, off by default.
- After a crash, the next launch shows what went wrong. Nothing is sent anywhere.
- The TMDB metadata panel has been removed from Settings.
- **A new look.** Darker, rounded panels, clearer remote focus, a bigger Live TV preview, a line
  marking the current time in the guide, a featured title on Movies and Shows, and Settings in cards.
- **New app icon**, TV banner and themed-icon support.
- **Faster zapping.** A single channel up/down press tunes straight away, playback starts after a
  shorter buffer, and recently viewed groups show their channels right away.
- **Live TV keeps trying.** A frozen picture is spotted and reopened, and after an error the
  channel is retried until it returns.
- **Steadier playback.** Buffer memory is capped to suit the device and a stalled stream is retried
  more patiently. Pause and rewind on live TV now keeps about one minute.
- **Fewer freezes.** A stalled stream reconnects by itself, and if a channel still won't play,
  OpenTV tries another quality or provider copy and tells you.
- Films that drop mid-way resume from where they stopped.

- **Phones: turn upright to leave full screen.** Rotating from landscape to portrait during Live TV
  returns to the guide and previews the channel you were watching.
- A channel that is down now stops retrying after a few goes and shows an error.
- A live stream that ends unexpectedly is restarted instead of leaving a black screen.
- Flicking quickly through channels always lands on the last one you chose.
- Channel up/down keeps working after you pick a different quality.
- Leaving the app (without picture-in-picture) now stops live TV and pauses films.
- Your place in a film or episode is saved when you leave the player.
- Fixed a possible crash in Movies and Shows categories with two providers.
- Faster start-up and smoother Movies, Shows and TV guide screens, including while the guide updates.
- The guide preview no longer cuts off after five minutes.
- **Phones: swipe to change channel.** While watching Live TV full screen, swipe up or down to go
  to the previous or next channel.
- **Stream quality in the player banner.** Shows the resolution actually playing, plus the quality
  named by your provider.

## 0.12.4

- **You can always see where the remote is.** Some lists and settings — the channel groups, TV
  guide settings, App settings, Recording, Providers, Profiles, Parental controls and others —
  moved the cursor without showing it, because they used Android's standard focus effect, a faint
  tint invisible from the sofa. Every focusable item now gets a clear accent outline and fill.
- **Buttons show the cursor too.** Every button — including solid ones like *Fix*, which used to
  hide the cursor completely — gets a bright ring and grows slightly when selected. The − / +
  steppers in Recording settings light up and take one press each.
- **Settings with a switch light up as one row.** Press OK anywhere on the row to flip it, like
  Android TV's own settings, instead of hunting for a small switch.
- **About: a short licence notice** — free software under the GPL v3, no warranty, copyright and
  source-code link. The broken "Report a bug" link is gone.
- **Removed the Stremio add-ons feature** (Settings → Add-ons and the "Add-on sources" button on
  films). Movies and series from your provider work exactly as before.

## 0.12.3

- **Language picker works in the Google Play edition.** Play only installed the phone's own
  languages, so choosing another one in Settings did nothing. Every language is now included.
- **Phones: nothing hidden under the system bars.** The menu, Settings and screen titles no longer
  sit under the status bar, the gesture bar or a camera cut-out.
- **Phones: everything scaled to fit.** Each phone draws the screens in proportion to its own
  width, so labels are no longer cut off or overlapping, especially in portrait. TVs and tablets
  are unchanged.

## 0.12.2

- **Built for Android 16.** OpenTV now targets the latest Android version, as Google Play requires.

## 0.12.1

- **Google Play edition needs Android 7.0 or newer**, so Google Play can protect the app against
  tampering. The GitHub edition still runs on Android 6.0.

## 0.12.0

- **OpenTV on Google Play.** A Google Play edition is now built alongside the GitHub one. On Play,
  Live TV and the guide are free; **OpenTV Premium**, a one-off purchase, unlocks several
  providers, catch-up, recording, movies & series and profiles. Updates come through Play.
- **The GitHub edition is unchanged:** free for everyone, every feature unlocked, with the built-in
  updater and donation link.
- **Premium in 30 languages.** The Premium screens and messages are translated like the rest of
  the app.

## 0.11.9

- **Reminders no longer crash when notifications are off.** On Android 13 and newer you can turn
  off OpenTV's notifications; a programme reminder going off after that could crash the app in the
  background. It now checks first and skips quietly. Recording alerts check the same way.
- **Fully translated again.** The exit dialog, Edit provider, show/hide password, the support
  message and the live-recording warnings were still in English in every other language. They are
  now translated into all 30.

## 0.11.8

- **Edit a saved provider.** Settings → Providers now has an **Edit** button on each provider, so you
  can fix a server address, password, MAC or name in place instead of removing and re-adding it —
  your favourites, hidden channels and per-provider settings are kept.
- **Stalker portals: fewer dropped sessions.** A portal that occasionally rejected a call
  mid-session (channels loading only "sometimes") now gets one automatic re-handshake and retry, so
  an intermittent refusal becomes a silent re-auth rather than an empty channel list or a channel
  that won't tune.
- **Player controls stay clear of the system bar off-TV.** On phones and tablets the bottom control
  bar (subtitles, audio, quality, aspect ratio) could be drawn under the navigation bar and cut off;
  it's now inset above it. No change on Android TV.

## 0.11.7

- **Stalker portals: closer to a real box.** Building on v0.11.6, OpenTV now sends the rest of the
  identity a real MAG set-top box presents at login — the auth token in the session cookie (not just
  the header), a hardware-version hash, a timestamp and the box's API signature — and it probes a
  couple more portal paths. Some Ministra/Stalker panels only return the channel list when they see
  all of this, so lines that connected but showed no channels have a better chance of loading. If a
  portal still comes up empty, please open an issue and say which panel software it runs.

## 0.11.6

- **Stalker portals: full set-top-box identity.** OpenTV now authenticates to Stalker/Ministra
  portals the way a real MAG box does — sending the device serial, `device_id`, a signature and a
  metrics blob derived from your MAC, instead of the MAC on its own. Many portals won't hand over
  the channel list or stream links to a box that only presents a MAC, which is why some lines that
  worked in other apps came up empty in OpenTV. This lets those portals authorise OpenTV. If a
  portal still fails, please open an issue and say which one — it helps a lot.

## 0.11.5

- **Add a provider from your phone or laptop.** The "Manage on phone or laptop" web page now has an
  **Add a provider** section — pick Xtream, M3U or Stalker portal, fill it in with a real keyboard,
  then Test and Add. Channels load straight onto the TV, so you never have to type a server address
  or a MAC on the remote again.
- **Fixed the "camera won't scan it?" web address.** The manage screen was printing that link without
  its access token, so typing it into a browser hit a dead "Not found". It now shows the full working
  URL, and the token is short enough to type.


## 0.11.4

The big DVR release. Recordings behave like Sky Q, you can record straight to a NAS, watch a
recording while it's still taping, and the whole interface now speaks 30 languages.

### Recording & DVR

- **Watch a recording while it's still recording.** Start playing something the moment it begins
  taping — OpenTV reads the growing file straight off disk, so it costs **zero extra connections**
  to your provider. On a single-stream account that's the difference between "wait until it's
  finished" and "watch now". Fast-forward and rewind work within whatever's been taped so far.
- **Record straight to a NAS.** Point recordings at a network share over SMB (Settings →
  Recordings → NAS, or set it up from the phone/laptop web manager) so a cheap box isn't boxed in
  by its own storage — and every OpenTV in the house can reach the same recordings.
- **Single-connection auto-switch.** On a one-stream provider, if a recording is due to start on
  another channel, OpenTV moves the screen onto that recording as it begins — with a **30-second
  warning** first and a *Keep watching* button if you'd rather not. No more "why did my live stream
  just cut out?" (Recordings → Recording behaviour → *Auto-switch when recording starts*.)
- **Clash handling with multi-provider fallback.** Book two overlapping recordings and, if more
  than one of your providers carries that channel, OpenTV records each from a **different provider**
  so neither is cut. On a single provider it flags the clash instead.
- **Recording padding.** Start each recording a minute early and run a few minutes past the listed
  end, so a late kick-off or an overrun isn't clipped. Adjustable per side.
- **Series links show the next episode.** A series link now tells you exactly when it next records.
- **Storage readout.** See how much space recordings use and how much is left.

### Live TV

- **Pause & rewind live TV** *(experimental, opt-in).* Holds the last couple of minutes so you can
  pause and jump back. Off by default — it uses more memory.

### Languages

- **30 languages.** The whole interface is translated into Spanish, French, German, Italian,
  Portuguese, Dutch, Polish, Russian, Turkish, Arabic, Simplified Chinese, Japanese, Korean, Hindi,
  Swedish, Danish, Finnish, Norwegian, Czech, Greek, Romanian, Hungarian, Ukrainian, Indonesian,
  Thai, Vietnamese, Bulgarian, Slovak, Croatian and Persian. Settings → Language (each listed in
  its own name), or leave it on *System* to follow your device.

### Fixes & polish

- Smoother watch-while-recording, especially from a NAS: playback now keeps a buffer behind the
  live edge so a network share doesn't stutter at the write head.
- Back never lands you on a stray live channel or drops you out by accident — coming back from a
  recording returns to your recordings, and Back on the home screen asks before it exits.
- Password fields are masked, with a show/hide toggle.
- Recording stability: NAS write timeouts and reconnect handling, so a quiet network doesn't
  silently freeze a capture.

### Notes

- Everything stays on your device — provider logins never leave the box.
- Free and open source (GPL-3.0): https://github.com/suatsalih/opentv


## 0.10.0

- **Movies & Shows, redesigned.** A Plex-style layout with big artwork, cast & director, "more with
  this cast" rows, and cleaned-up titles (no more "NF -" / "(KR)" junk). Optional: add your own free
  TMDB key in Settings → Metadata and OpenTV fills in any posters, backdrops, cast or synopses your
  provider left blank — the key stays on your device.
- **No more stuck "Loading movies & shows".** The movies/series catalogue is cached, so it loads
  instantly on later launches instead of re-downloading every time — and the live preview no longer
  stutters while it loads.
- **Record to a USB / external drive.** Settings → Recordings → USB, pick a folder on a plugged-in
  drive, and recordings write straight there (no storage permission needed) and play back in-app.
- **Recordings screen overhaul.** Scheduled recordings show *when* they'll record and sit in their
  own "Scheduled" section; failed ones have a **Retry**; each is tagged to a profile; and bookings
  re-arm on every launch so a force-stop or app update can't quietly drop them.

## 0.9.0

- **Manage your channels from a phone or laptop.** A new "Manage on phone or laptop" screen in
  Settings shows a QR code and a link — open it on any device on your wifi and you get a proper web
  page to browse, **rename**, hide, favourite and **reorder** channels with a real keyboard and
  mouse. Changes apply to the TV instantly. Local-only: the TV is the server, nothing touches a
  cloud.
- **Recording keeps going when you leave the app or the box sleeps.** OpenTV can now ask Android to
  exempt it from battery optimisation (Settings → Recording → "Recording in the background"), which
  is what keeps recordings running in standby and when you switch away — swiping OpenTV out of
  recents no longer stops a recording either.
- **Rename channels.** Give a channel your own name; it sticks and survives a guide refresh (from
  the web manager for now).
- **Tidier update notes.** The "update available" prompt shows a clean summary of what's new instead
  of build metadata.

## 0.8.0

- **No more endless "Loading channels".** If a provider fails to load or comes back empty (a wrong
  login, a dead server), the guide now shows a clear error with **Retry** and **Provider setup**
  buttons instead of spinning forever.
- **Set up on a phone without the QR dance.** Installing on a phone now shows the login form
  directly so you can type your details in; the QR code is only offered on a TV, where typing is the
  painful part.
- **Paste into the setup fields.** The URL, username and password fields — and the on-screen
  keyboard — now have a **Paste** button, so a copied Xtream line drops straight in.
- **MPEG-TS or HLS, your choice.** Each Xtream provider now has a **Stream format** toggle. If your
  panel only serves `.ts` and channels wouldn't play, switch to MPEG-TS and they will. Defaults to
  HLS, so nothing changes unless you need it.
- **Parental controls scrolls.** The hidden-categories list is reachable to the bottom now, however
  many categories your provider has.
- **A real Channel Manager.** Settings → Channels is now a browsable, two-pane manager: pick a
  category on the left, see its channels on the right, hide or favourite each one — including
  hidden channels so you can bring them back. With more than one provider, a **source filter** keeps
  them separate instead of merged into one list.

## 0.3.0

- **Profiles.** Add local profiles (just a name — no accounts) from the person icon in the top
  menu, and switch between them. Each profile keeps its own resume points and watched state, so
  your half-watched film doesn't show as watched on someone else's profile. Existing resume points
  become the default "Me" profile's — nothing is lost.
- **Continue Watching.** Movies and Shows now open with a "Continue watching" shelf for the active
  profile — pick up your last film or episode where you left off, with a progress bar on each.
- **Local sync (no servers).** Settings → Sync copies your continue-watching between two OpenTV
  devices over your own wifi: one device shares behind a six-digit code, the other receives. It's
  local-only — nothing leaves the house — the household answer to the cloud sync that died with
  Viewella.

- **Proper player controls.** A single control bar slides up from the bottom with play/pause,
  rewind/forward (where the stream allows it), and pickers for **subtitles, audio track, quality
  and aspect ratio**. It hides after a few seconds and any remote button brings it back —
  nothing is ever left painted permanently over the picture.
- **Captions that actually show.** Subtitles are now chosen from the real tracks in the stream
  (and can be turned off), instead of a blind on/off that often left the renderer enabled but
  nothing on screen. Audio-track switching works the same way for multi-language streams.
- **Page through the guide.** Earlier / Now / Later buttons above the guide move the timeline
  forward and back, so you can see what's on later this evening with a remote.
- **Live preview in the guide.** The highlighted channel now plays, muted, inside the preview
  pane. It uses a single player that stops the instant you go full-screen or leave the guide —
  no second decoder — and it can be turned off in Display & playback for older boxes.
- **Channel manager.** Settings → Channels: search for a channel and hide it from the guide (or
  favourite it). Hidden channels drop out of Live TV and search but stay here, greyed, so you can
  bring them back. Hiding covers every quality variant of a channel at once.
- **Parental controls.** Set a 4-digit PIN and mark categories as hidden — they drop out of the
  guide, All channels and search until you unlock them (and with a PIN set, the parental screen
  itself is locked). In Settings → Parental controls.
- **Unified search with an on-screen keyboard.** Search now has its own screen with a d-pad
  keyboard (no more "type on your phone") and covers **channels, movies and shows** together, with
  live results as you type. Reachable from the top menu.
- **Loading indicators for Movies and Shows.** Both now show a spinner while the catalogue is
  syncing instead of a premature "nothing here".
- **Settings and Search in the top menu.** Both now live top-right, next to Live TV / Movies /
  Shows, instead of being buried behind the guide's icons.
- **A single Settings screen.** One Settings hub — Providers (add / remove / re-test sources), TV
  guide, Display & playback, Parental controls, and About (version, a manual update check,
  licence and links).
- **Dark / light / follow-system.** A new appearance setting. TV still defaults to dark; pick
  Dark or Light to force it on any device.
- **Quality picker only when there's a choice.** No more "Quality: Standard" on single-quality
  channels; the picker appears only when a channel actually has multiple qualities.
- New **Display & playback** settings screen (the sliders icon in the guide).

## 0.2.0

- **Guide detail pane** — highlighting a channel now shows its logo, what's on now with
  start/end times and a live progress bar, a synopsis when the guide carries one, and what's
  on next. Press to watch full-screen.
- **Live progress fill** on the current programme in the guide grid, and a focus highlight on
  the highlighted channel.
- **Fix: never asks for your provider again.** A cold launch could briefly decide "first run"
  before your saved sources had loaded and drop you on the setup screen — it now waits for the
  sources to load before deciding what to show.
- **Fix: no second video decoder on the guide**, which was locking up low-end boxes (a
  Chromecast could freeze). The detail pane is logo + guide info; the one decoder lives
  full-screen.

## 0.1.0

First public release.

- Xtream Codes and M3U/M3U8 sources
- Streaming XMLTV guide parsing with incremental, non-destructive sync
- Live TV playback on Media3/ExoPlayer with IPTV-tuned retry behaviour
- Movies and series catalogue
- Favourites, categories, search
- In-app self-update for sideloaded installs
- Single APK for Android TV, Fire TV, phones and tablets
