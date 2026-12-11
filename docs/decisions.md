# Decisions

Why the app is built the way it is. Things that were tried, rejected, or measured.

## Settings has a camera card and a device card

The Cameras card in Settings was doing two jobs. A row opened the camera's own page,
where its eight switches and its name live, and the same row carried a switch that
turned the camera off on this phone. Holding the row moved it in the list. A row
that opens a page and a row that sets something are read differently, and a chevron
beside a camera you had turned off said the row went somewhere you were not
thinking about.

So the work is split in two. **Camera Configuration** lists the server's cameras and
nothing else: a tap opens that camera, and the line under the name says what its
switches come to. **This device** lists the same cameras with a switch and a grip,
and no chevron, because nothing there opens. A camera turned off on this phone is
still a camera on the server, so it stays on both cards, its name read quietly on
the second.

Rejected: dimming the row of a camera that is off. Every one of those rows carries
the switch that turns it back on, so the thing you need and the thing dimmed sit in
the same row, and the row reads as broken. The Notifications card dims because the
Enable row it waits on is a different row. Also rejected: dropping the chevron and
keeping the tap, which is a row that opens with nothing saying so.

The two strings that point back here, `cam_none_shown` and
`alerts_all_cameras_hidden`, now say Settings, under This device.

## A clip's pinch is the camera's pinch, and the clip's bar is drawn by the app

The gesture lives in one place, `ui/components/Zoomable.kt`, which the live picture
and a clip both hand their own picture to. Pinch, drag and double tap then behave
the same on a camera and on a clip.

The player's own controls could not stay. `PlayerView` shows its controller on the
first finger down and gives it the rest of the touch, so a second finger never
reaches Compose and a pinch never starts. The controller is off, and the bar under
a clip is drawn in Compose: play or pause, a line to move through the clip, and the
clock. It hides while the clip plays and comes back on a tap; paused, it stays up.

Rejected: keeping the controller and putting a magnifier on the clip that opens it
across the page to pinch. It costs a tap before every look, and it is not needed: a
1920 wide clip in a 336dp frame on a 3x screen is still one source pixel per screen
pixel at 2x, so pinching in place is as sharp as the clip gets.

The clip's picture is a texture (`clip_video.xml`) rather than a surface, for the
same reason the live picture is: a surface is drawn over the page by the system,
and Compose cannot scale or clip it.

Show all sits on the corner of the picture rather than the corner of the frame,
because a clip is fitted inside a frame of its own shape and the two are not always
the same rectangle. It is drawn over the picture in a box the size of the picture,
so it stays on that corner while the picture is pinched.

## Sign-in is a JSON body and a cookie, which is what 0.18 wants

Frigate 0.18 takes the sign-in as JSON:

```
POST /api/login
{"user": "...", "password": "..."}
```

It answers with an empty body and the session as a JWT in a `Set-Cookie` header.
There is no `/api/refresh` endpoint, and the token lasts a day. `/api/auth`
lengthens a session only when the token arrives as a cookie, which a bearer token
never does, so nothing this app sends moves the clock; the kept password is what
gets past the end of it.

Rejected: a form post with `username` and `password`, which is what the app did
first. Frigate validates the body against a model, so a form posted to 0.18 comes
back as `422 Unprocessable Entity` with no hint about which field was wrong. That
is the error that showed up on a real server and could not show up against the
mock, because the mock had been written to match the client.

The JWT is read out of the cookie rather than from a field in the body, and its
name is left to the server, since `auth.cookie_name` is configurable. Any cookie
value shaped like a JWT (three parts, dots between) is taken.

That token then goes in an `Authorization: Bearer` header on every request.
Frigate's own nginx forwards that header to its auth subrequest, so the bearer
token works for the API, the stills and the MJPEG stream alike, without the app
holding a cookie jar.

## Reviews come from `/api/review`, and the list is asked for one kind at a time

Frigate 0.18 groups detections into a review: one stretch of time, from the moment
an object appears in a zone until it leaves, with everything it saw written in the
row. `GET /api/review` returns them, singular, while events live next door at
`/api/events`. That mismatch is not a typo in this file.

The app asks for alerts and for detections separately rather than fetching a mixed
list. The endpoint orders by severity first and time second (`ORDER BY severity,
start_time DESC`), so a mixed page is all the alerts followed by all the
detections. Paging that by `before = oldest start_time` skips every detection
newer than the oldest alert, which is the sort of hole nobody reports and everybody
half-notices. One severity per request keeps the order honest and gives the list
its two buttons.

`after` goes out as `0` on every request. Left out, the server fills it with a day
ago (`params.after or now - 24h`), so the window never moves and "load older"
brings back nothing at all.

A review's picture comes from its first detection's event thumbnail. Frigate keeps
`thumb_path` for the review as well, but that is a path under `/media/frigate`
served by its web server, not an API route, so it is not something the app can ask
for with a token. The event thumbnail is the same picture, and it goes through an
endpoint that is already known to work.

The event player and the review player share `ui/components/ClipViewer.kt`. Both
screens were showing the same dialog with different titles, and the second copy
would have drifted from the first.

## Reviews, checked against a real 0.18.2 server

The Reviews tab was built on the mock and then run against a real Frigate 0.18.2
through a proxy, signed in as a restricted user with two cameras. What it answered:

- `start_time` and `end_time` arrive as epoch seconds with fractions
  (`1793418289.280371`), the same as events, not as datetime text. The app's
  numeric parse is right.
- `data` carries more than the app reads: `verified_objects`, `thumb_time` and
  `metadata`, which is null here. Parsing is lenient, so those are ignored.
- A sub label turns up as a person's name in `data.sub_labels`, which is where
  "Person, Angie" in the list comes from.
- The first detection's event thumbnail answers with a JPEG, and
  `/api/review/<id>/clip.mp4` answers `200 video/mp4`. Both work with the bearer
  token the app already sends.
- A review stays open for as long as something keeps being seen, so one can cover
  three hours. Its clip is the whole stretch, cut from recordings on request, and
  the app fetches the whole thing, which is why it stops at 400 MB. That is
  Frigate's answer, not a bug in the app, but it is worth knowing before tapping an
  old review on a phone plan.

The mock now follows what the real server does here.

## A watched review is marked on the server, and hidden by default

Frigate keeps the watched flag itself, so the phone sends it rather than keeping a
copy: a post to `/api/reviews/viewed` with the id and `reviewed: true` answers 200
and the web page drops the review from its list too. Checked against a real
0.18.2 server:

- `reviewed=0` returns only the reviews still to watch, `reviewed=1` only the
  watched ones, and leaving the parameter out returns both, newest first.
- A review can be marked and unmarked again, so the flag is a switch rather than
  one way.

Past halfway is when Frigate's own page counts a review as watched, so the app
does the same. The clip player asks its position twice a second and marks once
the position is half the reported length, which means a clip watched for a few
seconds stays in the list.

The list asks for `reviewed=0` and leaves the parameter out when the switch is
on, so the server does the filtering and the paged list stays right as older
pages arrive.

Rejected: marking as soon as the clip opens, which would clear a review from the
list before it had been watched; and a separate Reviewed button, which asks for a
tap for something the server already counts.

## Explore filters, checked against a real 0.18.2 server

The events tab is called Explore now, which is the name the server's page has,
and it filters the way that page does. What the API accepts:

- `after` and `before` are epoch seconds, and either end cuts the list. A day is
  the first second of that day on the phone's calendar to the first second of the
  next.
- `labels` and `sub_labels` are sent as one comma-separated value. Repeating the
  parameter does not add up: `labels=person&labels=glass` answers with glass
  alone, because the server keeps the last one. `labels=glass,speech` answers
  with both.
- `/api/sub_labels` answers the names the model has learned: "Angie", "Diandra",
  "Fay" and "Matt" on this server. That is what the People filter lists.
- `/api/labels` includes the audio labels ("glass", "speech") beside "person", so
  the label list has things in it that no event of a camera will ever carry.

Rejected: a from and to date the way the server's page has them, which is two
calendar trips to look at one day. The chips offer today, yesterday, and a
calendar for anything else.

## A restricted user only sees their cameras

`/api/config` answers with every camera on the server whatever role is asking, so
the first build showed a restricted user the whole house and a grid of tiles that
answered 403. `/api/profile` is the endpoint that knows better: it carries
`allowed_cameras`, the list the role permits. The camera list is now the enabled
cameras from the config, narrowed to that list. A user who may see everything gets
no list, which is read as all of them.

Alerts come from the same feed for every user, so the app listens to everything it
is shown and filters as before, by the cameras and objects ticked in Settings.

## A certificate the phone doesn't trust says so

Frigate serves its own self-signed certificate on 8971 unless it has been given a
real one, and a phone refuses it. That used to come out as "Can't reach the server.
Check your connection", which sends you looking at the wrong thing.

`SSLHandshakeException` and `SSLPeerUnverifiedException` are both `IOException`s,
so they have to be caught before the general case. A handshake failure now says the
phone doesn't trust the certificate and points at the proxy's address; a name
mismatch says the address doesn't match the certificate.

The proxy's address is the one to type when the server's own address is refused:
the certificate there is issued by a real authority, and the app reaches the same
server through it.

## Alerts come from Frigate's message feed, not from polling

Frigate publishes every new event to a websocket at `/ws`, and its own web page
listens there. The app does the same: one socket, opened with the bearer token,
and each message is a JSON envelope of `topic` and `payload`. New events arrive on
`events` with `type` of `new`, `update` or `end`, and only `new` sets the phone
off, because `update` follows every time a detail changes and `end` is the object
leaving.

The topic name cost a bug. Frigate's MQTT topics carry a `frigate/` prefix, and
the socket sends the bare name: `events`, `reviews`, `stats`. The app looked for
`frigate/events`, and the mock sent that, so the mock agreed with the app and
neither agreed with the server. Nothing arrived, ever. Both names are accepted
now, and the mock sends what 0.18 sends. That is the second time a mock written
from the client's assumption hid a real incompatibility, after the login body.

Rejected: asking `/api/events` every few seconds. It would need the app awake to
poll, it would use battery all night, and it would arrive up to a poll interval
late. The socket is silent until something happens.

Rejected: Frigate's own notifications. 0.18 sends those over web push, which needs
a browser vendor's push service and a service worker; a native app cannot register
with it (`frigate/comms/webpush.py` builds those pushers from browser
subscriptions). The feed is the same source the web page reads, so the phone gets
the same thing without a vendor in between.

Events rather than reviews: a review carries `severity`, but an event carries
`label` and `camera` directly, which is what the filter needs.

## The watcher is a foreground service with the specialUse type

Android stops an app's network work once it goes into the background, so the
socket can only be held from a service, and a service can only run that long with
a notification on screen. That is the quiet "Watching for alerts" one.

The type is `specialUse`, with the reason written into the manifest: the app holds
a connection to a server the user runs. `dataSync` would have fit the shape of the
work, but on Android 15 and later it is capped at six hours a day, and an alert
that stops at six hours is not an alert.

Two consequences are handled: the service reads the saved sign-in from DataStore
itself, because after a phone restart it starts before any screen has run and the
in-memory copy is empty; and a `BOOT_COMPLETED` receiver starts it again, so the
switch means alerts keep working after a restart without opening the app.

## Twenty seconds of quiet per camera

Frigate starts a new event for the same visitor when they move between zones or
reappear after a gap, so a naive notification per event buzzes three times for one
person walking to the door. Twenty seconds per camera is long enough to swallow
those, short enough that a second person a moment later still gets through.

The cost is that a genuinely different person within twenty seconds of the first
on the same camera is silent. Sounding once for a visitor is better than sounding
three times.

## Each alert carries its own tap

`PendingIntent` identity ignores extras: two intents with the same action and
component are the same pending intent, and `FLAG_UPDATE_CURRENT` overwrites the
extras. Sharing one request code across alerts meant every alert in the shade
opened the newest camera. Each notification now takes the next id and uses it as
the request code too.

## An alert's camera sits on top of the grid

The app used to make the tapped camera the first screen, so there was nothing
behind it. The back arrow called `popBackStack()`, which had nothing to pop and
did nothing, and the only way out was to close the app. The grid is now always
the first screen and the camera is pushed on top, so back lands on the grid with
the tabs back.

Tapping an alert while the app is already open used to make a second copy of the
screen, which is the same bug wearing a different hat: the new copy also had
nothing behind it. `MainActivity` is `singleTop` and reads the camera in
`onNewIntent`, so the tap arrives as a new intent at the screen that is already
there. The camera is state rather than a value read once at startup, and it clears
itself once the app has opened it, because a leftover value would send you back to
that camera every time the screen was rebuilt.

## An event's clip is cut from recordings, not stored per event

Frigate 0.18's `/api/events/{id}/clip.mp4` looks up the recordings that cover the
event and cuts them with ffmpeg while it streams the result. It is not a file per
event, so three things follow:

- A clip needs recordings switched on in Frigate, and it disappears when the
  recordings age out. The still is kept separately and outlives it.
- An event with `has_clip` false answers 404 "Clip not available". A range with no
  recordings under it answers 400 "No recordings found for the specified time
  range". The app treats both as "no clip for this one" and shows the still, since
  nothing you could do in the app would bring it back.
- The encode happens on request, so the first frame takes a moment to arrive.

## The clip is fetched into a file, then played

Frigate cuts a clip out of your recordings while it sends it: no length, no support
for jumping about inside it, and the connection can go quiet for a while. Media3
calls a player that makes no progress for ten seconds stuck and stops it, with
`ERROR_CODE_TIMEOUT`. Over a home connection on a phone that was most clips.

So the clip is copied into `cacheDir/clips` by the app's own client and then handed
to ExoPlayer as a file. A download has no ten second watchdog, it reports how much
has arrived, closing the viewer stops it, and the player reads something complete:
it starts at once, seeking works, and a bad minute on the network costs a retry
rather than the clip. Files are kept for a day and reused, so watching one twice
costs one download. A file already on the phone is checked and repaired the same
way when it is opened, so a clip downloaded by an older version is fixed rather
than fetched again.

Frigate's ffmpeg can leave a response open long after the last byte has gone, a
minute or more, so a quiet response ends the copy rather than failing it. What
arrived is a clip and it plays to where the server got to. A clip Frigate never
finished writing plays to that point and then says so, without offering a retry:
fetching it again gives the same short file.

Measured on the real server: thirteen of the fourteen newest alert clips came down
in 0.2 to 3 seconds over both the local network and the proxy, sizes from 0.3 MB to
32 MB, at up to 10 MB a second. The fourteenth, `1793420629.779106-0xx4wx`, stops
at 278 KB every time and holds the connection for another 90 seconds without
sending anything. Its first fragment declares 289 KB, so the file it would have been
is short by that much. It reads the same over the local network, so the proxy is not
the cause. The player gets one decoded frame out of it and then reaches the end.

Rejected: playing the stream as it arrives. That was the first version, and the ten
second watchdog is what it cost. It cannot be turned off, and it is the right rule
for a live stream that has gone quiet.

Rejected: the platform `MediaPlayer` and `VideoView`. `VideoView` cannot set a
request header, and `MediaPlayer` only reports failure as an integer, which is not
enough to tell "your session expired" from "the clip is gone".

The client used for the download has its own timeouts: fifteen seconds to connect
and thirty for a read. The read timeout is what ends a response that has gone quiet,
and thirty seconds is long enough that a slow fragment is not mistaken for the end.

Seeking is free now. The player has the whole file, so a jump is a jump inside it
rather than a new request that starts the encode over.

## A clip that fails says why

"That clip wouldn't play" was the branch the player fell into whenever it didn't
recognise the reason, and a report of that sentence alone can't be acted on. The
phone a clip fails on is not the one the app is developed against, so the failure
now carries its reason on screen.

The player looks down the whole chain of causes rather than at the first one, since
a proxy's answer and a decoder's complaint sit at different depths. What shows is
the player's own name for the failure, the status a server answered if there was
one, and the first thing said further down the chain, cut to ninety characters. It
sits under the sentence in small grey text, to be read out in a report.

The failures are also named rather than lumped together now: a decoder that won't
take the video, a proxy that answered a request with a page instead of a clip, a
request for the middle of a file that came back as the whole file, and a clip that
took too long to start.

The video matters here. A clip keeps whatever the camera recorded, because Frigate
copies the stream instead of converting it, so an H.265 camera gives H.265 clips and
a phone without a decoder for them can't play any of them. Every clip checked on
this server is H.265, Main profile, level 5.0.

Cost: Media3 takes the release APK from 1.6 MB to 2.4 MB.

## A clip's timings are rewritten so it plays

A clip Frigate cuts with `-c copy` keeps the recordings' timing rather than getting
new timing. On this server that timing is broken in three ways, and together they
stop a player.

- A sample can declare a length that is not a frame. One clip's first video sample
  claims 842,800,096 ticks, which at 90,000 a second is two hours and thirty-six
  minutes for a clip with five seconds of picture in it.
- Every fragment restarts its decode time at zero, so a player reading the file in
  order sees the same time arrive again and again.
- A track that declares no sample lengths, here the audio, leaves the length to its
  `tfhd` default, and that default stands for the whole clip. One is 74,915,565 at
  8,000 a second, which is two hours and thirty-six minutes.

The player takes the movie's length from its longest track, so the audio default
alone was enough to make a five second clip a two and a half hour one. ExoPlayer
held the first frame, then the phone gave up waiting: `Input dispatching timed out`.

So the app repairs the file after the download and before the player sees it. A
sample claiming more than two seconds, or more than four times the track's median
sample, is given the median instead. Each fragment is laid at the end of the one
before it on its own track.

A `trun` can leave the lengths out and leave them to the `tfhd` default. That
default is worth believing only when it is a believable length: the sound track's
1024 ticks at 8,000 a second is right, and the two-hour ones are not. A default
that is believable is used as it stands. One that isn't gets the span of the other
tracks in the same fragment, and the default is rewritten to match. Then `mdhd`,
`tkhd`, `mvhd` and `mehd` are given the lengths that result, so the scrub bar tells
the truth. A clip whose samples already say the right thing but whose header says
it is no length at all gets only those header numbers filled in.

No picture or sound is touched: only the numbers that say when to show it. The
whole file is read and understood before anything is written, so a clip the walk
does not follow, such as one cut short mid-fragment, is left exactly as it arrived.
Reading a 25 MB clip takes about ten milliseconds.

Measured over eleven clips from this server: four had sample lengths and clocks that
needed changing, all eleven said nothing about their own length, and every one kept
its picture and sound byte for byte. `beeeva` declared 2:36:09 for 5.05 seconds of
content and now says 00:00:05. `7zytxv` declared 1:04:41 and now says 1:53.
`9sopxg` declared 17:01:51 and now says 00:57, which is the review it came from.
`opxb12` is 40 seconds long and plays as 00:40.

The first version of this got `opxb12` wrong, and it is worth recording why. Three
of its sound fragments leave their sample lengths to the default of 1024 ticks. The
repair read those as unknown, fell back to the video's span of two seconds, and
gave every sample in them two seconds: 39.8 seconds of sound became 104.4, and the
fragments after the third were laid thirty seconds into the future. The sound's
clock jumped ahead of the picture's, so the player dropped every frame whose time
had passed: the picture stopped while the sound went on. The clip plays correctly
on a desktop because a desktop never sees that file; it is ours.

Rejected: remuxing the clip with ffmpeg. It writes a correct file, but ffmpeg is
between 15 and 40 MB in an APK and takes seconds per clip on a phone. Rewriting the
numbers in place does the same job to the same file in milliseconds.

## Zoom scales the frame the phone already has

The pinch is a scale and a translation on the picture, done by the GPU. The
stream is untouched: it keeps sending the same frames at the size the menu asked
for.

Rejected: asking the server for a cropped region of the camera as you pinch. It
would mean a request per gesture, the stream would restart at each one, and
Frigate's MJPEG endpoint has no crop parameter anyway.

The zoom belongs to the screen rather than to a frame. A new frame arrives every
moment, so state held per frame would be thrown away once a second, and the view
would jump back to the whole picture while you were still pinching.

The picture can be dragged only until its edge meets the edge of the screen. Any
further and you are looking at black, which looks like the app broke rather than
like the edge of the camera.

The cost is softness: these are 720p frames, so a 4x zoom is 180 pixels stretched
across the screen. That is what the player's 1080p option is for.

## The stream takes `height`, not `h`

Frigate 0.18 names the query parameter `height` on both `/{camera}/latest.jpg`
and `/{camera}`. The app used `h`, which FastAPI ignores, so the server quietly
served 360 pixels at 3 frames a second whatever the menu said. Found by reading
the query models rather than by noticing the picture looked soft.

## Live view is MJPEG, not WebRTC as the default

Frigate's own docs make the argument: MSE is their default because it runs over
TCP and every frame arrives, while WebRTC drops late frames, which on cellular
shows up as frozen or corrupt video. An Android app cannot use MSE, so the
closest thing with the same guarantee is Frigate's JPEG stream on
`/api/<camera>`.

Rejected: WebRTC first, MJPEG as the fallback. It would have needed port 8555
forwarded before the app showed anything, and the failure mode is a black screen
that looks like a bug.

Open: a WebRTC toggle in the player. The server side is already prepared
(`webrtc.candidates: stun:8555` in the user's config), so it is only the client
that is missing.

## Live view goes through the existing HTTPS proxy

Measured on the user's setup: `/api/north_cam?h=720&fps=5` plays through Nginx
Proxy Manager and Cloudflare on mobile data. That means no second entry point
into the house, no extra DNS record, and nothing to configure in Cloudflare.

The cost is bandwidth, since every frame is a whole JPEG. The player offers 1080p
down to 480p and 2 to 15 frames a second, and the grid asks for 360p stills once
a second.

## OkHttp 4, not 5

OkHttp 5.5.1 requires compileSdk 37. This project is on AGP 8.12.0, which tops
out at 36. The API differences did not matter for four endpoints.

## No image loading library

Coil would be the usual choice. Instead `ImageCache` is an `LruCache` of decoded
bitmaps, filled by a coroutine, because the app also hand-writes the MJPEG frame
reader and the JPEG decode path either way. One less dependency and no version
guess.

## Polling stops when the app is not in front

The camera grid and the player run their loops inside
`repeatOnLifecycle(RESUMED)`. Without that, a grid of four cameras would keep
requesting a frame a second while the app sits in the background.

## Toolchain is pinned to the one on this machine

Gradle 8.13, AGP 8.12.0, Kotlin 2.2.10, compileSdk 36, and the Gradle daemon on
JDK 23 (set in `~/.gradle/gradle.properties`, not in the repo). The JDK this
machine has on `PATH` is newer than Gradle 8.13 supports.

## Package name

`nz.mckenzie.frigo`, matching the other Android project on this machine. The
repository is `cqrt/frigo`.

## Releases are built on GitHub, from a tag

The phone has no Android SDK on it, and a release you can install has to be
signed with the same key every time or Android refuses to update it. Both point
the same way: the build belongs on a runner, and the key belongs in a secret.

Rejected: building releases on this machine and uploading the APK by hand. It
works, but the version code is then whatever was typed, and the release notes
come from nowhere.

The version code is derived from the version in the tag (`0.7.3` -> 703) rather
than from the workflow's run number. Run numbers start at 1 and climb, so a
runner number would sit below APKs already built locally, which Android treats
as a downgrade.

The last number counts up to 99 before the middle one moves, so a run of small
releases stays inside one minor version. The code gives each part two decimal
places, so `0.7.100` and `0.8.0` are both 800, and the workflow refuses a part
above 99 rather than publish a release with another one's code.

The signing key was generated on this machine and copied to the repository's
secrets. `~/.frigo/frigo-release.jks` and the gitignored `keystore.properties`
are the only copies outside GitHub. There is no second chance to sign an update
with a lost key: an APK signed with a new key will not install over the old one.

## CI builds both APKs

`ci.yml` runs `assembleDebug assembleRelease` on every push and pull request. The
release build is minified, so the shrinker rules are tested on a runner rather
than on the phone.

## The quiet notification follows what you tick

The notification under "Watching for alerts" counts the cameras you ticked. Two
things were wrong with it. It only changed when the connection changed, so
ticking a camera left the old words up. And after a phone restart the service
started before any screen had run, so it had no choices in memory at all: it said
nothing was ticked and nothing buzzed.

It now reads the saved choices when it starts and redraws itself whenever they
change. It also names the list that is empty, cameras or objects, rather than
blaming the cameras every time.

## Two camera layouts, one button

The home page has two looks behind one button: two to a row, and one picture
filling the width with its name on a dark fade. The fade is there because a
camera pointed at a bright wall would leave white text unreadable.

The icon shows the look you get next, not the one you're in, so a tap always
moves you somewhere you can see coming. The choice is kept on the phone.

There was a third look, one camera to a line with a small picture and its name
beside it. It went because nobody used it: the line spent the width on the name
and left the picture the size of a thumbnail, and the grid already reads the
same at a glance. With two looks the button is a plain swap, so a tap never
goes through a look you didn't want.

The wide look keeps the number 2 that it was saved under, so a phone that was
on it stays on it. Anything else saved reads as the grid.

Material's own icon set has no play mark in a box, no magnifying glass with room
for a label, and no wide frame, so Reviews, Explore, the grid and the wide marks
are vectors drawn in `ui/Icons.kt`. The depth in the Reviews mark is one path at
22% opacity, tinted along with everything else.

## Pulling the list down instead of a refresh button

The pictures already come in about once a second, so the button had almost
nothing to do while it only reloaded the list of cameras. It now makes every
camera fetch a picture at once, which matters on a slow link where the one on
screen is a while old. Counted against the mock: four cameras, one request each,
as the button is pressed.

That button is gone. Pulling the list down does the same thing, and the same
gesture is used for the same purpose on Review and Explore, where there was a
button that did it too. The bar keeps only what changes the screen you are
looking at, which on Cameras is the layout button.

Counted against the mock after the change: one pull on Cameras costs one
`/api/config` and one `/api/profile`; one pull on Review costs one `/api/review`;
one pull on Explore costs one `/api/events`. Nothing else goes out, so the
gesture refreshes the list and does not restart the pictures' own second.

"Try again" buttons stay where they are. They appear when there is nothing on
screen and the request failed, which is a different job from pulling a list that
is already there.

## Fullscreen means the phone on its side

Filling the screen first meant hiding the bars in portrait, which leaves the
picture in a letterbox with black above and below it. A camera picture is wide,
so fullscreen now turns the phone to landscape as well: the bars go, the picture
reaches every edge, and the whole screen is the camera.

Two calls do it. `HideSystemBars` takes the status and navigation bars away and
puts them back on the way out. `Landscape` asks for a landscape orientation and
hands the phone back afterwards.

The inset controller comes from the view rather than the activity, because a clip
plays in a dialog with a window of its own and the activity's controller would
hide the wrong bars. `ViewCompat.getWindowInsetsController(view)` is deprecated in
core 1.17 in favour of a call that takes the window, and it is kept on purpose
with a note. Below API 30 it falls back to the activity's bars, which leaves a
dialog's bars up rather than breaking anything.

The manifest already declares `configChanges="orientation|screenSize|screenLayout|
keyboardHidden|uiMode"`, so the rotation is handled in place. The screen is not
rebuilt, the stream is not reopened, and nothing flickers.

The exit mark floats in the top right over the picture, because the bar it would
have sat in is gone. Back leaves fullscreen first on the live player and closes
the clip on a clip, so Back never does two things at once.

Checked on the emulator both ways, portrait to landscape and back, on the live
player and on a clip: bars away, picture edge to edge, exit mark reachable, Back
returning to portrait. The system's "Viewing full screen" notice appeared once
and was dismissed; it shows again only after the app has been away for a while.

## Live pictures on the home page

The tiles take one picture a second, which is cheap enough to leave on all day.
That is also slow: someone walking past appears a second late, and the picture
jumps.

There is now a switch in Settings, off to begin with, that plays each tile from
the same MJPEG stream the player uses, at five frames a second and 360p. Five
frames a second is enough to follow a person and far short of what a tile a
quarter of the screen wide can show at that height.

The choice is a boolean in DataStore read as a flow, so the tiles change as soon
as the switch moves rather than at the next launch.

A camera the server will not stream falls back to a picture a second. Two failed
attempts in a row is enough to know, and a still always works, so a tile that
cannot stream shows something rather than staying grey.

It is a switch rather than the default because four open streams cost a great
deal more of both the phone's data and its battery than four pictures a second.
It sits under "Live View" in Settings, which says one sentence about the cost.
Measured on the emulator: with the
switch on, all four tiles open `/api/<camera>?height=360&fps=5` and stop asking
for `latest.jpg`; with it off, `latest.jpg` comes round again.

## There is no live sound through Frigate's API

The web page has sound, so the assumption was that the app could have it too.
It cannot, and the reason is where the sound comes from.

`/api/openapi.json` lists all 167 routes on the server. Two of them mention
go2rtc, `/go2rtc/streams` and `/go2rtc/streams/{stream_name}`, and both report
stream state rather than carrying media. There is no audio, no talk, and no
media route at all. The web page gets its sound from go2rtc's own port (1984),
which Frigate's API does not proxy.

Making the account an admin does not change this. The admin role opens
`/api/go2rtc` itself, which turns out to be Frigate's path for a camera named
go2rtc, and it answers "Camera not found". Every media path under it, with or
without a dot, comes back `{"detail":"Not Found"}`, including `stream.mp4`,
`stream.aac`, `stream.m3u8` and `frame.jpeg`. The reverse proxy passes only
dot-free paths under `/api/go2rtc/`, so nothing on the go2rtc port is reachable
through the address the app uses.

So a sound toggle would be a switch that sometimes does nothing, which is worse
than no switch. Either the go2rtc port gets its own hostname through the proxy,
or live view stays silent and the app says nothing about sound.

## The sound reaches the app under one more path

The proxy now hands one path to go2rtc's port: `/api/stream.aac`. The app asks
for `/api/stream.aac?src=door_cam` on the address it already uses, and that path
goes to port 1984 untouched. Everything else still goes to Frigate.

That path rather than a tidier `/audio/` because a custom location in Nginx Proxy
Manager sends the path as it arrives. `/audio/api/stream.aac` would reach go2rtc
as a route it does not have. `/api/stream.aac` arrives as itself, needs no
rewrite, and cannot collide with a Frigate route because there is no such one.

Measured against the live server: `200`, `audio/aac`, 26 kB in six seconds, which
is about 34 kbit/s at 8 kHz mono. All four cameras answer, and the three real ones
carry sound; the printer has none, so its stream is silent.

The sound is played by a second ExoPlayer of its own, made when the switch goes on
and released when it goes off, so nothing is downloaded while it is silent. It
carries the token as well as the URL: go2rtc ignores it, but a proxy access list
later would not.

Checked on the emulator: the switch opens the stream once, an audio track goes
active in the mixer, the caption reads "MJPEG · 720p · 5 fps · sound", the switch
survives going into fullscreen, and turning it off logs the player's release.
Mocked as a server without the path, the switch falls back on its own and says
"No sound came through." That caption has since gone from the picture.

The sound sits behind the picture by however long go2rtc takes to fill its
buffer, which is small but not nothing, and the two streams drift apart for as
long as the view is open. Lip sync was never going to be right on a doorway
camera at 8 kHz, so the app does not try to correct it.




## Turning the phone is the way into fullscreen

The player had a frame button that turned the screen on its side. It was a button
for something the phone already does, and it forced the rotation the other way
when you left, which could leave the phone on its side while the rest of the app
was upright.

Now the layout follows the phone. On its side, the camera or the clip fills the
screen and the bars are gone; upright, the bar comes back. The button, the two
vectors it used and the back handler that left fullscreen are all deleted.

The first time it happens on a phone, Android itself says "Viewing full screen,
to exit swipe down from the top". That is the system's own notice about hidden
bars, shown once, and the app does not repeat it.

On its side there is no bar to hold the sound switch or the way out, so both sit
on the picture: sound at the top right for the camera, a close mark at the top
right for a clip. The caption about the picture stays portrait only, because it
is the sort of thing you read before you turn the phone, not after.

## Settings says what it does, in one sentence

Settings had paragraphs under its switches: three about battery, three about live
view, and a switch labelled "Tell me when something is seen". Clearing all of it
went too far the other way, so the page now gives each section one sentence and
nothing more.

"Notifications" and "Live View" are the two headings. Under each, a sentence says
what the switch does, then "Enable" and its switch. Cameras and Objects come as
chips, not a list of switches, because there are few of each and a chip reads at a
glance. The battery paragraph is about the phone's settings rather than this
screen, so it has to point somewhere, and the button under it does the pointing.

The words are the user's own, with "tap" where they had written "click", because
there is no mouse.

## Every still carries a different address

The home page tiles take a picture a second, and on the real server they stayed
on the same picture for as long as the page was open. Pulling made no difference,
which was the clue: the app was asking again, and getting the same bytes back.

Nothing in the app caches them. The address it asked for never changed, and the
server sits behind Cloudflare, which caches a .jpg under its address. The first
picture answered for every request after it.

So each still now carries a timestamp in its query string, ?height=360&t=....
Frigate ignores the parameter. Anything caching the picture no longer has an
address to cache it under, and the tile shows what the camera sees now.

## The colours follow a choice, not the wallpaper

The app used to take its colours from the phone and only from the phone. System,
Day and Night now sit under Appearance in Settings, and System is what it does
until you pick something else, so nothing changes for anyone who leaves it alone.

The choice is an ordinal in the existing preferences file, so it outlives a
restart and needs no migration: no key means System. The value is read in
Activity's setContent, above everything, because the sign-in page is themed too
and there is no point in a dark app with a white door.

Choosing Day while the phone is in night mode keeps the app light, which is the
whole reason the choice exists: a phone that dims with the sun is not much use
with a camera view you want lit.

## A sideways swipe moves to the next camera

Standing in one camera and wanting the next meant going back to the grid first.
So a swipe left or right in the player moved on, in the same order the grid shows,
and the last camera led round to the first so a swipe was never a dead end.

The player already has a pinch to zoom and a drag to move around the picture, and
a sideways drag is exactly what you do while zoomed in, so the swipe kept out of
the way when the picture was zoomed and only took the events once a drag was
clearly sideways and longer than the touch slop.

**It has gone.** The other cameras now sit under the picture, a fresh still of each,
on the live view the same as on a recording. A tap does the job the swipe did, and
does it better: you can see which camera you are going to before you go, you can
skip two at once, and on a recording you take the moment you are watching with you
rather than being dropped into the stream. One gesture on both screens also stops
the two from meaning different things, which the swipe did: a swipe went to the
stream, and a tap on a tile stayed on the recording.

A still rather than a small stream per camera: the stream you are watching is most
of what the connection carries, three more would have to share the rest, and a
picture that changes every couple of seconds is enough to see someone walk in.

Picking a camera still changes what the screen is showing rather than navigating, so
Back lands on the grid you came from, and each camera keeps its own zoom and its own
sound switch. The sound goes off with the camera, because the next one may have none
and a switch that says on while nothing plays is a lie.

## A day's recordings as a bar you drag along

Frigate keeps the footage and hands out any stretch of it, so the app does not
store or index recordings of its own. The clock in a camera's bar opens three
things: the days that camera kept, the stretches within a day, and a still of the
moment under your finger.

The days come from /{camera}/recordings/summary with the phone's timezone, so an
hour of 10 in the answer means ten o'clock where you are. The stretches come
from /{camera}/recordings?after=&before=, and only the stretches are drawn, so
gaps in the footage show as grey rather than a bar that claims to cover the day.
Frigate reports the hours in the summary too, with how much motion and how many
objects were in each, but drawing the stretches is the honest shape of it: a
summary hour with 300 seconds of recording in it is a nearly empty hour, not a
full one.

The marker snaps to fifteen seconds. A day across the width of a phone is about
four minutes a pixel, so finer steps would be a lie about what a finger can pick,
and the time underneath says exactly where it landed.

Play asks for two minutes from where the marker is, less fifteen seconds of
lead-in, clamped to the day and to now, and hands it to the event viewer, which
already fetches a clip before playing it. Frigate cuts that clip on request, so
the first minute of a request is ffmpeg working: the still of that moment goes up
first, which is also what you look at while you drag.

The marker can sit in a gap. Rather than ask for a clip that comes back empty, the
screen says nothing was recorded then and leaves Play greyed out. The marker
starts at the last moment recorded that day, not at midnight, because the end of a
day reads as 00:00 on the clock and looks like tomorrow.

Checked on the emulator against the mock: three days of chips, stretches with two
gaps, the marker following a tap and a drag, the still arriving after the finger
settles rather than on every step, playback of a stretch, Play greyed over a gap,
Back returning to the live view with the tabs still hidden, and the screen's own
Try again recovering once the mock was back.

## The picture follows the finger, and so do the other cameras

A still that appears when the finger stops is not what the server's own page does:
there, dragging plays the day back like a film sped up. The screen now asks for a
new picture on every step, with the requests conflated: one is in flight per
camera, and when it lands the next asks for wherever the finger has got to. A slow
server therefore sets the pace, and a fast one cannot run away with it.

It can run away without a floor, which it did. The first version asked for 497
pictures in eight seconds against a mock that answers in a millisecond, and every
one of those is an ffmpeg job cutting a frame out of the recording on the server.
So there is now a gap of 120 ms under the big picture, eight a second at most, and
400 ms under the small ones, two and a half. On a real box the round trip is the
slower of the two anyway; the floor only bites when the answer is instant.

The pictures are not cached. A frame belongs to one moment, and the 16 MB image
cache is better spent on thumbnails you scroll back past.

The flow that feeds it took two goes to get right. Handing `rememberUpdatedState`
a lambda and reading it inside `snapshotFlow` re-emits on every recomposition,
because the lambda is a new object each time and a state holding it always looks
changed. Each emission started another fetch, each fetch recomposed, and the loop
fed itself. Holding the moment in the state instead means a value that only looks
new when it is new: nought requests while sitting still, ten a second while
dragging.

The three other cameras are drawn under the big one, a third of the width each,
with their names under them, all four at the same moment. They ask for a 360 line
rather than 720, since nobody is looking at them closely. A camera with nothing
recorded then comes back empty and shows as a blank tile, which is useful in
itself: it says which camera caught the thing.

The big picture is also blank when the moment falls in a gap of the camera you
opened, and it is not asked for at all then. The stretches for that one camera are
already known, so there is no reason to spend a request finding out what the
answer is, and no chance of an old frame sitting under a new time.

Checked on the emulator against the mock: the time and all four pictures changing
step by step through a drag, nought requests over ten idle seconds, a blank big
picture over a gap with the three small ones still showing, and Play greyed there.

## The day's bar moves onto the camera screen

The bar was a screen of its own, opened by a clock in the camera's bar. Every look
back meant leaving the live picture, and the live picture is where you start when
you want to see what just happened. So the bar now sits under the live view on the
camera screen, and the screen, the route and the clock icon are gone.

The picture the bar draws is the one the screen is about. Live video while you are
live, and the recording at the marker once you touch the bar. A pill on the picture
says Live and takes you back to the stream, which is the only way to get there
again. On its side the bar goes and the stream keeps running: there is nothing to
drag with the phone sideways, and leaving a still up that you could not move would
be worse than showing the camera.

While live the marker sits at now, stepped every fifteen seconds, and Play offers
the two minutes up to now. That keeps the time under the bar true and gives Play a
meaning in both states: what just happened while live, what led up to the marker
once you have dragged.

The height of the picture is whatever is left after the bar and the strip of other
cameras, and the picture is centred in it rather than top-aligned, which is what it
was doing before the bar arrived to make the leftover space obvious.

## Spikes, from the reviews the server already keeps

Frigate's own page marks a day with a coloured strip of what it flagged, and the
bar was saying only where the footage was, not where anything happened. The spikes
are Frigate's reviews for that one camera and that one day: /api/review with
cameras, after and before. Alerts are red and stand taller; detections are amber and
sit low, so a quiet hour of detections cannot bury an alert in it.

Reviewed and unreviewed both come back. The bar is a record of the day, not a list
of things still to watch, so marking a review watched does not rub it out of the
history.

No limit is sent. The endpoint takes one, and Frigate orders alert kinds first and
newest first inside each, so a limit would quietly drop part of the day rather than
the end of the list. A day's reviews on one camera is a small answer anyway.

The request sends whole seconds. A double put straight into a URL comes out as
1.7934444E9, and the digits that fall off are the edges of the day.

## A camera you tap into keeps the moment

Tapping one of the other cameras under the picture brings it up in the picture at
the same moment, so you can follow a person from the drive to the door without
going back to the grid and hunting for the time again. It is the only way to change
camera now: the sideways swipe that used to sit on the picture went with the arrival
of the tiles, so a tap means the same thing whether the picture is the stream or a
recording.

This needed the day, the marker and the live flag to stop being keyed on the
camera. Keyed, they were thrown away the moment the camera changed and came back at
their starting values, which put the marker at that camera's latest recording and
the picture back on the stream. They now live on the screen and are reset by the
fetch that follows a camera change, unless the change came from a tile.

A moment after now counts as a gap. The stretches can only be trusted as far as the
clock, and a marker dragged past it would otherwise offer a clip whose end is
before its start.

Checked on the emulator against the mock: the bar under the live picture with Today
on it, red and amber spikes, a drag that moved the marker and the picture together,
Live taking the picture back to the stream, the strip appearing with three named
cameras, a tap on one moving the main picture to that camera at the same moment,
another day's spikes loading on its chip, Play opening the clip of the stretch, the
phone on its side showing the stream with no bar, and nought requests over ten idle
seconds. The row is checked again on the live view: three named cameras under the
stream, a tap moving the picture to that camera and leaving it live, and no swipe
left on the picture.


## The bar scrolls an hour at a time

A day squeezed across the width of a phone is four minutes a point, so a half
minute detection is a tenth of a point: a spike you cannot see, which is the whole
reason for a bar with spikes on it. The day now runs off the edge of the screen and
the bar scrolls, with an hour across the width. That is twenty-four times closer,
which puts a half minute review at about three points, and a nine minute alert at
the width of a fingernail.

The playhead is fixed in the middle and the day slides under it, half an hour
either side, so you can see what is coming as well as what has passed. The bar
moves with your finger: drag left and later comes into the middle, drag right and
earlier does. A step is thirty seconds, the same as Frigate's own timeline, which
on this scale is three points of bar: fine enough that the picture looks like it is
following the drag rather than jumping, coarse enough that the server is not asked
for pictures nobody can tell apart.

The step has a second purpose. Frigate cuts every still out of the recording with
ffmpeg as it is asked, so the rate of requests during a drag is the load on the
server. A thirty second step means the number of requests a drag can ask for is
the number of steps it covers, whatever the speed of the finger.

Twenty-four screens of scrolling is too much for reaching a moment in the middle of
the day, so the whole day sits in a thin strip above the bar, with the hour on show
drawn as a box. Tap or drag along the strip to go anywhere at once. The two bars
share one moment, so a tap on the strip moves the hour, and a drag on the hour
moves the box.

Nothing is drawn that is not on screen: the ticks, the labels, the stretches and
the spikes are culled to the seconds the bar is showing, and the scroll position is
read inside the drawing rather than in the composition, so a drag redraws this one
bar instead of recomposing the screen.

## The picture holds instead of blinking

The blanks between pictures were the picture being set to nothing when a still did
not arrive. Frigate answers from the recording, so a server busy enough to miss one
has not unsaid the last one: the last picture now stays up until a new one replaces
it. A moment that is known to be in a gap still blanks, because that is the answer,
and an old frame under a new time would be a lie about when it was taken.

The last dozen stills are also kept, as the bytes Frigate sent rather than decoded.
A dozen is a couple of megabytes, where the same dozen pictures decoded would be
tens, and it makes going back over ground you have just dragged across instant
instead of another run of ffmpeg. Only the scrub stills use it, and only from the
thread the picture is drawn on.

The height the stills are cut at is one constant, ScrubLines, in Playback.kt. 720
is sharp on a phone. 480 is soft but comes back sooner and costs the server less,
and that is the first thing to turn if a slow server leaves the picture behind your
finger.

Checked on the emulator against the mock: an hour across the bar with a tick every
minute and the time every ten, the day's stretches and spikes in both bars, a drag
that slid the day under the playhead in thirty second steps with the picture
following it, the fixed playhead landing where the strip was tapped, a gap
blanking the picture with Play greyed out, Live putting the stream and the playhead
back at now, a tap between cameras keeping the moment and the bar, Yesterday
loading at its last recorded moment, the ends of the day stopping at the ends of
the day, Play opening the clip, the phone on its side and back, and nought requests
over ten idle seconds.

## The bar stops when the finger stops

The bar first coasted on after a drag, the way a scroll view does. On a list that
is helpful: the finger leaves and the list carries on to where you were heading. On
this bar it is not. You are reading a still off a particular second, and a bar that
moves under a finger that has stopped gives you a different second from the one you
stopped on.

The bar now uses a plain drag rather than a scroll. What the finger does is the only
thing that moves it: stop, and it stops. Crossing a day is what the strip above is
for, not a flick.

## The bar's own voice is not a request to move

Taking the coasting out did not stop the bar running away, because the coasting was
not the whole of it. The bar tells the screen where it has got to as a step: the
moment rounded down to thirty seconds. The screen holds that value and hands it back
to the bar, and the bar was treating any value that did not match its own position
as somebody else moving it, and moving to match. But the rounded value always lands
behind the playhead, by anywhere up to a step. So every step back dragged the bar
after it, which is a jump of nine points of bar for the thirty seconds.

At a step boundary the effect compounds: the bar lands exactly on a boundary, a
pixel of movement back rounds down another step, and that drags the bar another nine
points back, once for every event the finger sends. A slow drag back became a
stampede, and a drag forward was only quiet because the same pull was working
against the finger.

The bar now remembers the last moment it said, and the screen's value coming back
matching it is the bar's own voice, not an instruction. Anything else, from the
strip, a day chip, another camera or the clock while live, still moves it.

Checked on the emulator: a drag left and a drag right of the same distance moving the
same number of minutes, four ten point nudges back moving a couple of minutes and
stopping there, the strip still jumping the bar to the moment tapped, and Live still
putting the playhead back at now.


## A flick carries, and a finger stops it

The bar coasts again after a flick, because throwing the day along and watching it
settle is worth having, and because the runaways were never the coasting: they were
the bar reading its own rounded moment back as an instruction, and a finger landing
without stopping the coast. Both are fixed underneath, so the coast on top is safe.

A flick is a release with speed behind it. Let go with the finger still moving and
the day carries on: a hard throw is capped and covers about twenty minutes, a gentle
one a few. Let go with the hand at rest and nothing happens, whatever the last few
points of the drag looked like, so stopping on a second and lifting off keeps you on
that second. The coast dies out inside a second.

A finger anywhere on the bar takes the coast away at once, before it has moved far
enough to count as a drag, so a hand landing on a bar that is still gliding stops it
dead rather than joining in.

The speed of the drag is measured from the touch events, not from the clock, and the
emulator's injected move events carry no speed at all, so a flick has to be tried
with a swipe rather than with a held drag.

Checked on the emulator: a hard swipe forward carrying from twenty nine minutes past
one to forty nine minutes past one and settling there within a second, the same swipe
with a finger landing put down at thirteen oh one and holding there through two
seconds of waiting, a slow drag and release staying where it was let go, four ten
point nudges back moving a minute and no more, the strip still jumping the bar to the
moment tapped, and Live still putting the playhead back at now.

## The bar comes to rest and the recording plays

Letting go of the bar starts the recording from where it stopped, rather than showing
a still until Play is pressed. The still is still what you see while a piece is on its
way, and touching the bar again goes back to it.

Playback is downloaded pieces, not a stream. Frigate cuts a recording with ffmpeg
while it sends it, with no length and no support for ranges, so a player reading it
directly gives up after ten seconds of dribs. The app fetches a piece to a file first,
which is the same route an event's clip already takes, and hands the player the file.
Seeking inside a piece is free then, and the next piece is asked for while the current
one plays, so a join passes without a stop.

A piece is two minutes of what is left of a stretch. Frigate lists its recordings as
the ten second files they are, one touching the next while a camera records, so a
piece is a dozen of them, taken as one stretch where they touch and ended by a gap.
That is also why a request every ten seconds would not do: each piece is a request,
and at eight or sixteen times a piece that short cannot be cut and fetched fast enough,
which shows as a picture that stops and waits at every join. One piece is kept in hand,
not a pile: the next is only asked for once the player has started the one before, so
nothing downloads an afternoon that no finger ever reaches.

Both ends of a piece sit on the edges of those files. The end, so a piece stops where
a file stops; the start, so the next piece begins on a file's first frame and the
player can play it without seeking into the middle of a file to find where to begin.

An empty stretch is hopped rather than played as black. The next piece starts wherever
recording starts again, and the playhead jumps with it. An hour of a camera that
records on motion is mostly gaps, and stopping at every one would make the run useless.

The sound follows the speaker on the screen. On, and a recording is heard; off, and it
is silent, the same button that turns the live sound on and off. The stream's sound
and a recording's sound never run together: the stream is only asked for sound while
the stream is what you are watching. At sixteen times the sound is a chirp, which is
what the speaker is for.

Live puts the bar back on today and on now. Before, pressing Live over yesterday
left the bar sitting on yesterday while the picture showed the stream, which read as
the timeline being stuck.

Playback starts only for a moment you moved to. Opening a camera, picking a day or
coming back to it leaves the still up, and there is a wait of under half a second
after the bar is still before anything is fetched, so a drag on its way somewhere does
not start a download it will not use.

Two things went wrong on the way there. At sixteen times, the player can reach the end
of its list before the next piece has arrived, and a player left at the end of its
list does not pick up again when an item is added: it sat there while the screen
showed a moment that never moved. It is now moved on to the piece it has not played.
And a run that ran out of list was reporting the end of the last piece as its end
rather than the last moment actually shown, which put the bar back on a moment you had
already passed.

A third came from the join itself, and it was not only the number. Frigate does not
ask ffmpeg to seek to the moment it was given. It writes a list of the files it
recorded over the stretch and puts `inpoint` on the first, in whole seconds, and ffmpeg
begins the copy at the keyframe at or before that inpoint. A cut asked for from
anywhere past the first second of a file therefore comes back up to a keyframe early,
and that is a moment the piece before has just played: the picture and the clock burned
into it both go back a second at every join. Measured on a recording whose keyframes
are 1.42 s apart, `inpoint 4` came back 1.17 s early and `inpoint 9` about 1.4 s.

The app now asks for a moment inside the first second of the file a piece starts in, so
the inpoint is zero and the cut begins on that file's first frame. The player is then
given the piece rather than the whole cut: it begins at the piece's own moment inside
that file and stops at the piece's end, so the second and a half that was asked for
past the end is never played either.

The moment is sent to the millisecond for the same reason. Rounding it down to a whole
second pushed the start below the edge of the file the piece began at, and the cut then
began with the file before it.

The moment readout still only goes on within a run, because a reading four times a
second can come back a sample short across a join. That was a separate fault, though,
and fixing only the readout is what left the picture stepping back.

Tapping another camera while a run is playing carries the run on there, from the moment
the picture had reached. It used to come up on the moment the run had started at, held
still, which read as the timeline going back several minutes. The run on the new camera
starts once that camera's stretches have arrived, because those are the files its pieces
are cut from; until then the moment is on the bar with a still under it. The other
cameras' tiles follow the picture as it plays, in whole minutes: each tile is a still the
server cuts when it is asked, and the moment four times a second would be asked for far
more often than one a minute is worth.

The clips are the biggest thing the app keeps, so the folder is trimmed to 600 MB,
oldest first, on top of yesterday's going altogether.

Checked on the emulator: a drag and release starting the picture a moment later with
the still up until the first frame, the playhead walking along the bar, the speed
button stepping one, two, four, eight, sixteen, a run crossing the end of a recorded
stretch and carrying on at the next one two hours later, and Live stopping the picture
and returning to the stream. For the join: a run at normal speed and a run at eight
times each crossing five joins with the clock burned into the picture never going back,
and the first frame of a run showing the moment picked rather than the start of the
file it fell in. For the camera: a tap on another camera part way through a run, with
the clock burned into the picture carrying on unbroken across the change and the moment
on the bar holding where it was rather than going back to where the run began.


## What the picture is, said on the picture

A recording and the stream can look alike on a phone: both are a camera pointed at the
same thing. The bar was the only thing that said which, and on its side there is no bar.
So a pill sits in the bottom left of the picture, **Live** in red and **Playback** in
blue. Red because that is what says something is happening now, and blue because it is
the colour of everything you can go back over.

The dot brightens and dims rather than switching on and off. Hard blinking in the corner
of a picture you are watching for ten minutes is tiring, and a slow pulse still says the
phone is awake.

Bottom left, because the top left is the way back to the stream and the top right is the
speed. The `MJPEG · 720p · 5 fps` line that used to sit in that corner has gone. The menu
is where you set those two numbers, and it was there for the times you wanted to know
what you were asking for, not for every minute of watching. In the corner it was in the
way of the pill.

## The Play slot keeps the stretch instead of playing it

Play opened the two minutes around the bar in the viewer, back when the picture only
moved while you dragged the bar. Now the picture plays from wherever the bar stops, so on
a recording Play opened the same two minutes the picture was already showing: a button
that did nothing you could not do by waiting.

It still does something on the stream. There, Play opens the last two minutes with a
scrub bar, which is the one thing the live picture cannot do, and a viewer is what an
event opens in anyway.

So the slot keeps two jobs, one per mode: **Play** on the stream, **Save** on a
recording. Save takes the two minutes the caption beside it names, taken from the same
numbers that draw the caption, so the file and the words can never describe different
stretches.

The button is a pill with an arrow and the word rather than a round icon. A round icon
beside a caption about a stretch of time reads as another way to play it.

## Save asks first and fetches second

The phone's own save screen opens, which is the Storage Access Framework's
`CreateDocument("video/mp4")`, and you choose the folder. So the app asks for no storage
permission, nothing appears in the gallery, and the file lands wherever you said,
including a cloud folder the phone knows about. There is nothing to grant and nothing to
explain in Settings.

Nothing is fetched until a place is chosen. Backing out of the save screen costs a tap
and no data, which matters more on a metered connection than on a home one.

The name offered is the camera and the moment it starts, as
`frigo-door_cam-2026-10-31-12.50.mp4`. Dashes and a dot rather than colons, which a file
system will not have, and in an order that sorts by date and time in a folder listing.

Save asks for the same clip under the same name as the viewer, so a stretch just watched
is copied off the phone rather than downloaded a second time. A stretch you have not
watched is fetched, which is what the progress is for. Frigate sends no length with a
clip, so progress is bytes arrived and nothing else: a spinner, the word Saving, and the
megabytes, the same shape as the viewer's own.

A save that fails says so in the button rather than in the caption, for the same reason
the caption is left alone: it is busy naming the stretch, and a message that replaces it
takes the times away with it.

Frigate cuts from the nearest keyframe before the moment asked for, so a saved file can
begin up to a second early. In a file you keep, that is nothing to mind. The app already
works around the same fault in the picture by asking for a moment inside the file's first
second, which a saved file has no use for.

## The stream menu belongs to the stream

The menu sets the height and frame rate of the stream the app asks for. On a recording it
changed nothing at all, and a menu that does nothing is a puzzle. It is gone while a
recording is on screen. The speaker stays, because recordings have sound.

## Return to Live says what it does

The button over a recording carried a green dot and the word Live, which read as a
statement about where you were rather than a way to go somewhere. The pill now makes that
statement, and a second dot saying something slightly different is one too many. The dot
went, and the words say what a tap does.

## The stream has nothing left to play

Play on the stream opened the two minutes up to now in the viewer, which was the only way
to scrub through a stretch back when the picture only moved while you dragged the bar.
Now the picture plays from wherever the bar stops, so the button was a second way to do
the one thing the screen already does. It has gone.

The viewer keeps its job. An event and a review open in it, and neither has a bar of its
own to scrub along.

The line under the time went with it on the stream. There it named the two minutes up to
now, the same pair Play would have opened, so with Play gone it named a window that leads
nowhere. On a recording the line stays, because Save writes exactly what it names.

That leaves the live screen with the day's bar, the other cameras and the big time, and
nothing in the bottom corner at all.

## The big readout carries the day

Dragging the bar across a day only told you the time, and the only other clock on screen
was the one the camera burns into its own picture: small, in a corner the camera chose,
and missing altogether on a camera whose overlay is turned off. It is also a picture of a
moment, so it lags the bar while a still is on its way.

So the readout under the bar now reads the day as well as the time, `Sun 1 Nov 18:34`,
drawn by the phone as the bar moves rather than read off the picture. The pattern follows
the phone's own language, so a phone set to another language reads its own day and month
names.

## The camera screen is painted, not black

The camera screen was black whatever the theme: a video player's habit, and a page that
stopped matching the rest of the app the moment you opened a camera. In Night it read as
a hole beside the navy the other pages are made of, and in Day it stayed black while
everything around it went light.

It now takes the theme's own background and ink, in both the stream and a playback: the
top bar, the day pills, the hour bar and its ticks, the strip of the whole day, the other
camera's names, the line under the time and the Save button. The status bar's own icons
follow, dark on the light page and light on the dark one.

The pills that sit on the picture stay dark with white text, because they sit on a
picture: a light pill would vanish against a bright frame, and which mode you are in is
the one thing that has to read whatever the camera is looking at. The full screen clip
viewer stays black for the same reason, and because it is a clip and nothing else.

## Day is a grey blue, not white

The day theme was white with a hint of blue in it, which made the brightest thing on the
screen the page behind everything else. Outdoors in daylight that reads as a glare rather
than a surface, and the night theme had already shown that Frigo's colours are a grey
blue; the day side just went too far the other way.

The day page is now `#E5EAF1`, a light grey blue, with the ink a near-black blue at
`#19222E`. Cards and tiles lift out of the page rather than sink into it, a shade lighter,
which is how the Material colours were already arranged. The accent stays the app's own
blue, darkened to `#1E5C99` so a link still reads on a page that is no longer white.

The wash over the hours Frigate kept needed a value of its own. A light band on the night
page reads as a solid block on a light one, so the kept hours are drawn lighter in Day and
left as they were at night.

Warm off-white and a green-grey were drawn as alternatives. The grey blue won because it
is the night page's own colour taken up to daylight, so the two themes stay one app.

## The stream menu says what is on

The menu was seven identical lines, heights in a row and then rates in a row, with nothing
to say which two the stream was using, and "15 frames a second" written out under "1080p"
with no heading over either group. A menu you choose from should also be the place that
tells you where you are.

So it has two headings, Resolution and Frames per second, and the choice in use is tinted
and ticked. The panel has rounded corners, a hairline border and a shadow, and it is built
from the theme's own surfaces, so it follows Day and Night like everything else.

The list goes to 2160p and 30 frames a second, because a camera that sends more than 1080p
should not be capped by the app. Frigate cuts the picture down from what the camera sends,
so asking for more than the camera has simply gives the camera's own picture.

## The mode pill sits on the picture

The pill was pinned to the bottom of the box the picture lives in, and the picture is
fitted rather than stretched, so on a tall phone the box has a band above and below the
video. The pill sat in the bottom band, a little under the picture, looking like a label
for the page rather than a statement about what you are watching. Return to Live floated
above the video the same way.

Both now sit in a frame of the camera's own shape, 16:9, centred in that box, which is
exactly where a fitted picture is drawn. The pill takes the bottom left corner, Return to
Live the top left, and both are only there when they mean something: Return to Live is not
on the stream, where there is nowhere to go back to.

The pill's own black went from 60% to 35%, so the corner of the picture shows through it.
It still has a coloured ring and white text, which is what carries it over a bright frame.

## The picture gets no block behind it

A still arriving had a faint block behind it to show where the picture would be. On the
other cameras' tiles the block is the tile, so it stays. On the full screen picture the
block filled the whole box rather than the picture, which left a slab of nothing above and
below the video and made the mode pill look off centre. The full screen picture now sits
on the page with nothing behind it, and a stretch with no recording shows the page and the
line that says so.

## The date is the size of the day buttons

The line under the bar was set large, from when it was the only thing saying where you
were. With the day buttons right above it and the same kind of information in both, two
different sizes for one idea read as a mistake, so the date is now the same size as the
buttons. The gap between those buttons and the bar also grew: choosing a day and reading
the day's bar are two different things, and the space says so.

## Only the pill is on the picture

The mode pill moved onto the video's bottom corner, and Return to Live and the speed
button went with it. They don't belong there. The pill says what you are watching, which
is a fact about the picture itself; the two buttons are things to do, and they were
sitting over the part of the frame the camera is pointed at. They are back on the page,
in the top corners of the picture's area, where they were before.

## A camera that stops is called offline

Frigate keeps no flag that says a camera is offline. It counts the frames each camera
produces, so a camera that has stopped produces none, and its stream carries on handing
back the last frame it sent. That picture looks exactly like a live one, and it goes on
looking like one for as long as you watch.

So the app asks `/api/stats` every eight seconds while the stream is up and reads the
frame count for the camera in front of you. Two readings in a row with nothing arriving
turns the pill grey and it says Offline. The last frame stays where it is, because that
is still the last thing the camera saw. One reading alone is not enough: a camera can
drop a second of frames and carry on.

Nothing is said for the first two minutes after the server starts, when its counts mean
nothing yet. Nothing is said when the stats call itself fails either. That is about the
server rather than the camera, and calling a working camera offline on a guess is worse
than saying nothing.

The home page tiles are left alone: a tile is a still taken a moment ago anyway, so an
offline camera there is a still that happens to be old.

## Each camera keeps its own size and rate

The menu used to set the stream's height and frame rate for the session and forget it.
The choice is now written to the phone as each camera picks it, in the same place the
server and theme live, and read back when that camera opens. It is kept per camera
because a camera watched closely and one glanced at are not the same thing to spend
data on, and it is kept at all because a menu that forgets is a menu you set every day.

The stream is not opened until the saved choice has been read. Otherwise a camera would
start at the default and be replaced a moment later by the one you actually asked for,
which is two connections where one will do.

A size the camera was left at stays in the menu even after the camera grows past it. It was
left out, so a camera whose picture got bigger kept opening at the old small size with
nothing ticked in the menu, and there was no way back up. That happened for real when South
cam's detect stream was moved to the main stream: the menu read 1080p, 720p and 480p, none
of them ticked, while the picture was still 360p.

## The menu offers what the camera has, and no more

The menu offered 480p to 2160p and 2 to 30 frames a second whatever camera it was on, and
Frigate answers any of it. Asked for more than the camera sends, it scales each frame up
and sends it as often as asked. Nothing in the picture is new.

Measured on this server: North cam sends 640x360, and `/api/<camera>/latest.jpg?height=2160`
answers with a 3840x2160 picture. The stream at 2160p and 30 frames a second then delivered
11.4 frames a second of 402 KB frames, about 4.6 MB/s, and every other camera on the box
stalled while it did, because the machine was spending itself making pixels that came from
a 640 wide camera. The same camera at 360p and 5 frames a second delivered 4.7 frames a
second of 38 KB frames: a tenth of the data and a picture with the same detail in it.

So the app now asks the camera how big its picture is, by reading the height out of the
header of one still rather than decoding it, and asks `/api/stats` for the rate the camera
is set to send at (`expected_fps`, falling back to `camera_fps`). Those two numbers are
what the menu offers, and a saved choice outside them is brought inside before the stream
opens. A camera that cannot be asked opens at 1080p at most, which is about a phone screen
tall; 4K is four times the data for a picture shown at the same size. Both answers are
kept for thirty minutes per camera, and the stats answer is shared with the offline check
that asks the same endpoint every eight seconds, so opening a camera costs one small
request rather than two.

The stream effect is keyed on the choice itself rather than on the two numbers inside it.
Keyed on the numbers, a camera whose saved choice happened to equal the defaults it opens
at, 720p at five frames a second, never opened its stream and sat on Connecting.

## The live picture is the detect stream's picture

Frigate keeps one frame per camera, and it keeps it at the size of the stream it decodes
for detection, the one with the `detect` role. The MJPEG endpoint hands that frame out,
scaled to whatever height is asked for, and there is no parameter that picks another
source. So the app's live picture is the detect picture whoever asks, and the app has no
say in it. On this server that means North cam and South cam live at 640x360, Door cam at
1280x960 and Printer cam at 1280x720.

The two Tapo C320WS cameras fix their second stream at 640x360 and give no setting for it,
so nothing on the camera side raises those two. The only lever on the server side is
pointing the `detect` role at the main stream, which puts 2K frames through detection and
is the kind of cost the limits exist to keep the app from adding by accident.

That lever was measured rather than argued. South cam's detect role was moved to its main
stream for ten minutes and then put back. The whole box went from 29% to 52%, South cam's
detect process from 3.7% to 26.6% and its decoder from 1.2% to 10.1%, the detector ran 3.6
to 16.4 times a second because a sharp frame has more motion in it, and the phone's picture
at 1080 cost 2.8 MB/s. Doing the same to North cam would put the box near three quarters,
which is where the streams fell apart before.

So the live picture comes from go2rtc instead, which holds the main streams already and
hands them out without decoding: the camera's own 2560x1440 H.264 at 190 KB a second, with
the sound in the same stream.

The way in was half built. The proxy already handed `/api/stream.aac` to go2rtc's own port
for the sound, and go2rtc answered it without a Frigate login. Video needed one more
location of the same kind, for `/api/stream.mp4`, at the same port. Frigate could not have
been serving that path: asked for it with an admin token, it answered "Access denied. A
user with the admin role is required", which is what it says about a path it has no route
for.

That location was added and it works. `/api/stream.mp4?src=north_cam` answers `200` with
`video/mp4; codecs="avc1.4D0029,mp4a.40.2"`, chunked, fragmented MP4, one video track at
2560x1440 and one AAC track, at about 160 KB a second. No sign-in is needed or looked at;
the app sends its token anyway, because a proxy access list may want it.

## The live picture is the camera's own video

The player asks go2rtc first, over that one connection, and plays it with the media3
player it already had for recordings. Go2rtc's video is a texture view rather than a
surface view, because a surface is drawn over the page by the system and cannot be moved,
scaled or clipped by the app, and this picture is pinched and dragged like the stills were.

Two things about a stream with no end had to be dealt with, and both were found by
watching it rather than by reasoning.

**The buffer.** The player's default keeps tens of seconds of media in hand, which on a
live stream is tens of seconds of lag that never comes back. It now keeps three seconds
and starts with half a second, with the live offset set to half a second as well.

**Falling behind.** A stream with no end never says it has fallen behind. The player
watches the gap between what it is showing and now, and opens the stream again when the gap
has grown fifteen seconds since the best it managed. A picture that sits waiting for more
than twelve seconds is reopened the same way, and a stream that ends sends the screen back
to the stills.

On the emulator the picture falls behind steadily, because its H.264 decoder runs in
software: its position advanced 11 seconds over 18 seconds of clock, so the gap reached the
fifteen seconds and the stream was reopened, which is what that check is for. A phone
decodes this in hardware, so the gap stays where it started; that is worth checking on a
phone rather than taking on trust.

**The fallback.** The camera's own stream gets twelve seconds to put a picture up. Without
one, the screen switches to Frigate's stills and a line under the picture says so, because
the picture drops from 2K to 640x360 and that should not be left to be noticed. The size
and rate menu is only offered while the stills are playing, since it changes nothing about
the camera's own stream. A player error, a stream that ends, or a picture that never
arrives all end on the stills rather than on a spinner.

**The sound.** Go2rtc's stream carries its own AAC track, so the speaker button turns the
volume of the video up and down, and the separate sound player on `/api/stream.aac` is only
used with the stills. That also means sound and picture arrive together rather than a
moment apart.

The measuring left to do on a phone: the picture's lag against the camera's own clock, an
hour of watching on mobile data, and battery. On the emulator the audio track reported
write errors, which is the emulator's audio hardware rather than the stream.

## A slow camera shows a still while it starts

Opening a camera could sit on "Connecting…" for ten seconds and then settle on the stills,
which is the one thing the change was meant to stop. Two faults were behind it, and both
are about a stream that is still on its way being treated as one that has failed.

**The player restarted a stream that was still filling.** A player that has not drawn a
frame yet reports itself as waiting for more, which is exactly what a stalled picture
reports, so the twelve second check reopened the stream and pushed the picture further
away. Nothing is measured now until the first frame is up. The stream still has the
twelve seconds before the screen settles for the stills, so a route that has stopped
working is caught the same as before.

**Nothing stood in for it.** The video can take a moment to arrive, and the screen was
empty until it did. After two and a half seconds Frigate's still is drawn in the same
place, and the video takes over the moment its first frame is drawn. The stills stop
there, so a camera that answers quickly never opens the second stream at all, and the
line about the small picture only appears once the stills are what the screen has settled
on rather than what it is waiting with.

The still had to be faded in rather than drawn on top: the player is a view, and a view is
drawn over everything the page draws around it, so a still placed beside it sits
underneath it and is never seen. The video is transparent until it has a frame instead,
which has the same effect as drawing the still over it and costs nothing.

Measured from the server, a cold stream hands over its first frame in one to two seconds.
On the emulator the first frame was drawn between one and four seconds after the camera
opened. One open of north took longer than the twelve seconds on an evening when the whole
emulator was slow, and the stills stayed with the line under them, which is what that
grace is for.

## The bar keeps up with the clock

While you watch the stream the day goes on being written: Frigate closes a recording file
every ten seconds and flags what it sees as it sees it. The bar was drawn once when the
camera opened and never asked again, so the filled hours stopped at that moment and the
spikes with them, with a growing grey gap between them and the playhead.

The stretches and the flags are now asked for again every twenty seconds, over the last
ten minutes, and joined onto what the bar already has. Only the tail is asked for: a day
of ten second files is thousands of rows, and fetching all of them again every twenty
seconds to learn about the last one is a large answer for very little. Stretches are
joined by their start, so a fresh answer replaces what the bar had at that moment; flags
are joined by their id, because one that is already on the bar can grow as it goes on.

The playhead follows now while the stream is up, so the bar shows what is happening.

## The app updates itself from the release page

There is no store listing, so a new version is an APK on the GitHub release page and
nothing was going to tell you one existed. Settings asks GitHub for the newest release,
offers to fetch it, and the Settings icon in the bar carries a small red dot while there
is something newer to install.

The dot is the reason the check moved. It used to run inside the Settings page, which was
fine when the page was the only thing that cared: the answer was wanted only while you
were looking at it. A dot on the bar is wanted everywhere, and a screen can only draw
what it can read, so the answer now belongs to the app. `UpdateWatch` holds it, the bar
draws the dot from it, and the Settings page reads the same answer instead of asking on
its own.

The check happens when the app opens, and again when you come back to it. Nothing runs in
the background. That is what the earlier version of this note argued against, and the
dot is what changed the argument: a release nobody mentions is a release nobody installs,
and a bar with a mark on it is quiet in a way a notification is not. There is no buzz and
no prompt, so a screen you opened to watch a camera is still a screen you opened to watch
a camera.

GitHub's unauthenticated allowance is 60 asks an hour for the address you are on, and a
launch check on every open would spend it. An answer therefore stands for an hour and is
kept on the phone, so ten opens in a morning is one ask and the dot is already right on
the first screen. A launch with no signal keeps the last answer rather than clearing it:
silence is not news, and a dot that comes and goes with the wind is worse than one that
lags a day. The button that says Check again always asks, because it is you asking.

Opening Settings clears the dot, and the version you saw is what is remembered. A later
release brings it back, because the dot means "there is something you have not seen".
Tapping Download does not clear it: fetching a file is not the same as being rid of the
news. Neither does looking at the page during a check, so a release that arrives while
you are on it never puts a dot on the tab under it.

The dot is drawn here rather than taken from Material's badge, which is fixed at 6dp. At
12dp it reads as a mark on the tab rather than a speck, and its middle sits on the corner
of the gear. It uses the theme's error red, which is the app's own red; in the night
colours that is a pale red, which is what Material's dark scheme calls for.

The APK is downloaded into the app's cache, beside the real name and renamed at the end, so
a download that stops half way cannot be mistaken for a whole one. A file already there is
kept rather than fetched again. It is handed to Android's installer through a file
provider, and the installer copies what it needs, so a cleared cache cannot break an
install that has already started.

Android keeps the switch that allows installing apps from a source, and no app can turn it
on itself. Tapping Install with it off opens that screen and says what to do; the note goes
away when you come back with the switch on.

Versions are compared as numbers rather than as text, so 0.7.100 counts as later than
0.7.99 instead of earlier. The release workflow derives the version code the same way, so
the phone agrees with the app about which version is newer.

## Coming back to the app is not carrying on

Leaving the app pauses the stream, which is right: watching is no reason to play on in the
background. Coming back resumed it from the paused moment, and the camera had gone on
without it. Two minutes away came back as a picture two minutes old, with the pill still
saying Live, and nothing to catch it up.

The watchdog should have caught it, and did not: it measures how far the picture is behind
the clock against the best the picture has managed since it was opened, and it starts again
every time the screen comes back. So the two minutes were taken as the new normal, and the
picture stayed put.

Coming back is now handled where the pause is: a stream left for more than three seconds is
opened again rather than played on. The best the picture has managed is also kept across the
pause, so anything lost while the screen was away still counts as lost. Reopening costs
about a second of picture, which is the same thing the watchdog already does when a stream
falls behind on its own.

## The bar draws a run, not its segments

The bar showed hundreds of hairlines across an hour of a camera that never stopped
recording. They were there in the data: over three hours, South cam came back as 1,073
rows, 915 of them with 0.03 seconds between one row's end and the next one's start, and 153
with about a second. North cam did the same, 785 slivers and 126 second-long ones. Every
segment ends a fraction of a second either side of the next one's start, so nothing is
missing from the recording; a segment of ten seconds is simply not cut on the same tick as
the one before it.

Two things then turn that into something you can see. Each row was drawn as its own block,
and an edge drawn with antialiasing is a partly covered pixel, so two blocks that touch
leave a lighter seam even with no gap at all. A second of gap at hour scale is a third of a
pixel, which is enough to read as a line.

So the rows are joined before they are drawn: anything less than two seconds apart is one
run. A second of nothing is not something you can watch, and neither the play button nor the
scrubber could land in it, so the bar saying the run is unbroken is the truthful reading.
Real holes, minutes of a camera that stopped, are wider than that and stay grey. The join
happens where the stretches are read, so the bar, the day strip and the pieces a playback is
cut from all agree, and it is done again after the twenty-second tail is stitched on,
because the two halves meet at a moment neither of them chose.

## Alerts and detections are edited through Frigate's settings API

The four settings behind Review are Frigate's own: whether alerts are made, which objects make
them, the same for detections. They are read from `/api/config`, which any signed-in account may
read, and written with `PUT /api/config/set`, which only an admin may call. The body is
`{requires_restart: 0, update_topic, config_data}`.

The topic chooses who hears about it. The review maintainer subscribes to
`CameraConfigUpdateEnum.review`, which is `config/cameras/<name>/review`, so a write to
`config/cameras/*/review` or to one camera's path is applied as Frigate saves it and nothing
restarts. `requires_restart` is left at 0 for the same reason; this is the one place the app writes
to the server at all.

Only the fields that changed go in the body. A camera with no review settings of its own follows the
top-level ones, and writing those same values back under the camera would end that: from then on the
camera would keep that copy and stop following. So flipping a switch sends `{"enabled": false}` and
nothing else, and the labels are written only when the labels changed.

A detection list sent as JSON `null` is a key deleted, which is how "everything else" is put back.
Frigate reads a missing `labels` under detections as every other object, and under alerts as the two
it starts with, so null is the right value there and an empty array is not.

A 403 is thrown as `NotAnAdminException`, not as `FrigateException`. The repository reads a 403 from
`FrigateException` as an aged-out token and retries after fetching a fresh one, which does nothing
for an account that simply isn't allowed to change anything.

The picker offers Frigate's own labels: bark, car, cat, fire_alarm, glass, person, scream, smash,
smoke_detector, speech and yell. Anything already tracked or already chosen is added to them, so a
label in use never falls out of the picker.

The two other places a list could come from both read wrong. `/api/labels` is the labels the server
has seen events for, four of them here, so most of what can be chosen would be missing from it. The
detector's `model.labelmap` is the ninety COCO names the model was trained on, which is what the
model can recognise rather than what Frigate acts on: it offered `airplan`, a misspelling in the
server's own map, `background`, the class numbered zero, and no sounds at all. Read on the emulator,
eleven names a person recognises against ninety they don't.

The picker will not let the alert list be emptied, because Frigate reads an empty list as no alert
labels and would stop making alerts without saying so; turning Alerts off is the honest way to do
that and it says so. An empty detection list is allowed, and means every other object.

What a change costs the server's file: the write leaves a block in `config.yml` where there was none
before, and the app has no way to take it back. Deleting the whole block with `{"review": null}` is
what restores the inherited values, and that also drops any other review setting under it, so the app
does not offer it. The settings page shows what Frigate resolved, which means a camera with its own
copy reads the same as one following the shared settings, and the app cannot tell which it is.

Both shapes were written against the real 0.18.2 server: a global write and a per-camera write each
answered 200 `{"success": true}`, the global one added a `review` block and no camera block, the
camera one left that camera's settings alone and its neighbours' unchanged, the detection labels came
back still absent, and the file was 331 lines again after the test block was deleted.

## A camera's switches are saved settings, not Frigate's quick toggles

Frigate has two ways to turn a camera's features off. `PUT /api/camera/<name>/set/<feature>` changes a
runtime toggle without touching the settings file, and `PUT /api/config/set` writes the setting down.

The quick toggle was the first choice and had to be given up: the server never says what one is set
to. `/api/config` goes on answering with the file's value. Birdseye was turned off through the runtime
endpoint and the config read three seconds and eight seconds later: `enabled` was still true, and the
same for motion. `/api/stats` carries `detection_enabled`, which covers object detection alone; the
other five have no read-back anywhere. A page of switches built on those would be showing guesses, and
a camera turned off in Frigate's own web page could show as on here.

So all eight are settings writes, which is also what Frigate's own camera page does. `requires_restart:
0` with the topic `config/cameras/<name>/<section>` publishes the change to whoever listens, and Frigate
applies it as it saves. Checked against the 0.18.2 source: all eight `enabled` fields are per-camera
fields Frigate itself marks as needing no restart, `detect` needing one only for its resolution and
tracking numbers.

The cost is a line in `config.yml` where the camera used to inherit, and `enabled: true` written where
there was nothing before. That is what makes the page honest: the value it shows is the value the
server will use. The write also drops any runtime override for the same key, so a stale override
cannot outlive a visit to the page.

Face recognition and license plate recognition have a switch for the whole server as well
(`face_recognition.enabled`, `lpr.enabled`). While that is off a camera's own switch does nothing,
which is why the row reads off, says so, and cannot be moved. This server has LPR off for everything
and face recognition on.

There is no "all cameras" scope. The four cameras here are not set the same, and one tap that stopped
recording everywhere would be a long way from what was meant.

Recording asks before it stops: it is the one switch where the next minutes are lost rather than the
next few events.

## Checked on the emulator


Against the mock: the Live pill under the stream with its dot dimming and brightening, no
MJPEG line, the menu on the stream; a tap on the bar turning the picture into a playback
with the Playback pill and no menu, Return to Live back to the stream, Save opening the
phone's save screen in Downloads with the camera and the moment filled in, the button
saying Saved and returning to Save, and the file on the phone playing for two minutes with
the clock burned into it starting where the caption said. Over a gap the caption says
nothing was recorded then and Save greys out. On its side, both pills show with the
picture filling the screen.

With Play gone: nothing in the bottom corner of the live screen, no line under the time
there, and `Sun 1 Nov 19:24` under the bar on the stream and `Sun 1 Nov 13:55` with
`13:55 to 13:57` under it once the bar has been dragged and Save is in the corner.

With the pill on the picture: it sits in the video's bottom corner on the stream and over a recording, in portrait, on its side and in both themes, Return to Live in the top corner only over a recording, the date under the bar the size of the day buttons and a wider gap below them, and no block behind the picture over a stretch with nothing recorded.

The stream menu, in both themes: two headings, the tick on 720p and 5, a tap on 1080p moving the tick and closing it, and the panel opening again with 1080p ticked.

In Day, the home grid, Review, Explore, Settings and the camera screen all read on the grey-blue page, with no white left in it, and the kept hours a light wash rather than a block.

With the two buttons off the picture: Return to Live back at the top left of the page and the speed button at the top right, both clear of the video, with only the mode pill on the picture.

With a camera that stops: the mock's Quiet cam reports no frames, and its pill reads Offline in grey with the dot holding still while the last frame it sent stays on the picture, in portrait and on its side, while a camera that is sending keeps its red Live pill.

With the choice kept: North cam on 1080p and 15 and Door cam on 720p and 5, both still ticked that way after `am force-stop` and a fresh launch, and each camera opened at its own.

With the bar keeping up: on the stream, screenshots a hundred seconds apart with the playhead on now, the filled hours reaching the playhead both times rather than stopping where the camera was opened, the day labels shifting with it, and the mock set to flag a moment every twenty seconds putting new spikes on the bar as they go by.

With updates: Settings opened on a build older than the newest release showing it as out, Download counting up to 100%, then Install opening Android's screen for allowing installs from Frigo, then the installer's own "Do you want to update this app?", with the fetched file the same size byte for byte as the one on the release page. On a build at the newest version it says so, with Check again beside it. With the airplane mode on, Check again says GitHub couldn't be reached, and turning the network back on and tapping it again settles the page. Opening Settings a second time offered the file already downloaded rather than fetching it again.

On the colours: both the stream and a playback opened in Day and in Night, and on its
side in both, with the page, the top bar, the day pills, the bar, the built-in day strip,
the other camera's names, the line under the time and Save all following the theme, the
status bar icons dark in Day and light in Night, and the Live and Playback pills still
dark on the picture either way.

With the menu inside the camera's limits: against the real server, North cam opened at
360p and 5 frames a second, having been saved at 720p by an older build, and its menu
offered 360p alone and 5 and 2 alone. The OSD clock in the picture went from 10:42:15 to
10:45:18 over three minutes of wall clock, which is the server's own four second buffer
and no drift on top of it, and the frame gaps sat at about 200 ms with 422 ms the worst,
over one stream opened and kept for four and a half minutes. Switching North cam to
Printer cam to North cam to South cam to Printer cam opened each in 510 to 720 ms.

With the app left: South cam opened and playing, the phone's home pressed at 16:06:48, the app
brought back at 16:09:18. The picture was on 16:09:33 against a clock at 16:09:43 rather than
the 16:06:31 it had paused on, the Live pill still up, and the bar and the line under it on
today and on now. The emulator decodes 1440p in software at about two thirds of real time, so
ten seconds behind is what it does while playing; the phone is a second to two.

With Alerts & Detections: the tune icon on Review opened the page on All cameras with Alerts
and Detections both on, Person and Car under Alerts, and Everything else under Detections, the
camera row running off the right edge and scrolling, and a sentence under each card saying what
it sets. The alert picker offered the eleven Frigate labels and nothing else, Car, Cat and Person
marked as tracked and in that order above the rest, Car and Person ticked, the search box
narrowing the list, and Done greyed out with a line saying to pick one or turn Alerts off once
nothing was ticked. Flipping Alerts off from the app took effect on the server with no error and
no restart, `/api/config` showing alerts off for every camera; flipping it back on did the same
in reverse.

With the camera switches, against the real server: Settings listed the four cameras under a
Cameras heading with a chevron each, and 3d printer opened with object detection, recording and
audio detection off, the other five on, and license plate recognition greyed out with "Off for
the whole server." under it. Turning Snapshots off showed it off at once and `/api/config` had
it false, with nothing else on the camera changed. Turning Recording on for 3d printer was refused
by the server with "Camera 3d_printer has record enabled, but record is not assigned to an
input." and that switch went back to off while the rest of the page stayed put. On North cam,
Recording off asked "Stop recording?", and Stop put it off on the server and back on again
without asking. Every camera read as it did before the test once the switches were put back.

## The Review list is narrowed by the server, not by the page

The three chips send their choices to `/api/review` as query parameters rather than filtering
the rows already on screen. Filtering the page would only cover what has been fetched so far,
and **Load older** would keep filling the list with the things the filter is meant to drop.

`cameras` and `labels` are each one comma-separated value. A repeated parameter is answered with
the last one alone, which was checked against 0.18.2 for `/api/events`; `/api/review` reads the
same way. A label matches a review that saw it anywhere in its data, not only the label that made
it an alert, so narrowing Alerts by car keeps a review where a person was seen beside one.

The labels on offer come from Frigate's own review settings, read from `/api/config`, because
Frigate alone decides what can make an alert or a detection. A camera that names no lists of its
own follows the shared ones. A detection list that names none means every other object, so the
chip offers the rest of the names Frigate has: the tracked ones first, then the eleven it flags
by itself. That is wider than a camera can strictly produce, and the empty state says so plainly
when a choice brings nothing back.

The day chip is the one Explore already had, moved to `ui/Period.kt` with its chips in
`ui/components/Filters.kt`, so both pages ask for a day the same way. A day picked in the
calendar is that day on the phone, and the two ends go to the server as whole seconds.

With the Review filters, against the real server: the chips sat under the tabs, and the Labels
chip on Alerts offered Person and Car, which is what that list holds. Picking Car left the one
car alert and put a Clear beside the chips. Picking North cam with Car left nothing and said
"Nothing for these filters." with a Clear filters button. On Detections the chip offered Cat,
Bark, Fire alarm, Glass, Scream, Smash, Smoke detector, Speech and Yell, Cat first because that
camera tracks it. Switching tabs dropped the label already chosen. Today, Yesterday and a day
from the calendar each came back with only that day's reviews, and a day in the future came back
empty. Clear put the list back as it started.

## Settings says what sits behind each camera

The camera rows were a name and a chevron, which gave no sign that eight switches were behind
them, and nothing to tell a camera that had recording off from one with everything on. Three
layouts were drawn: grouped cards, a two by two grid of camera tiles, and a flat list with no
cards. Grouped cards was picked.

Each group is a small heading over a card: Server, Notifications, Live view, Cameras, Appearance,
Updates, About. Rows carry a leading icon, and a divider between rows starts clear of it. The
camera row reads **Everything on**, or names what is off, in amber: "Recording off", "Object
detection and recording off", or "Object detection, recording and 2 more off". Past two the rest
are counted, so the line stays a line.

A switch the server holds off is left out of that line. License plate recognition is off for the
whole server here, so every camera would otherwise read as having something wrong with it. That is
why a camera with eight switches on can say **Everything on** and not **All eight on**: the row
counts only the switches that camera can actually move.

The summary comes from `/api/config` through `cameraSwitchPage()`, the same call the switches page
makes, so the two pages cannot disagree. The camera list and the switches now come from that one
trip rather than two.

Appearance is a single-choice segmented button instead of three filter chips, which is what
Material 3 uses for a choice of three that applies at once.

The icons are drawn in `ui/Icons.kt` beside the rest, because Material's core set has no server,
camera or bell that match the app's stroked weight.

With the new Settings, against the real server: Server showed the address and dev. Notifications
held the switch, the four cameras and the objects, with Fire alarm read as two words rather than an
underscore. Live view sat under it. Cameras listed 3d printer as "Object detection, recording and 1
more off" in amber, with the other three saying "Everything on", because license plate recognition
is off for the whole server and so is not counted. Appearance switched the whole app to Night, and
the amber line turned to a lighter orange that still read against the dark card. Updates said 0.9.2
was the newest, and About sat under it.

## The cards reach the rest of the app

The grouped cards were picked for Settings first, and the pages behind it were still a stack of
panels: the eight switches on a bare page, Alerts and Detections as two wide cards, Review and
Explore as a list under two rows of chips. They now use the same pieces, lifted into
`ui/components/Cards.kt` so one group of rows looks the same everywhere: a small heading, a card,
a leading icon per row, and a divider that starts clear of the icon.

The eight switches are grouped into detection, recording, live view and recognition. That is the
order Frigate itself uses, and it means the page can be read in four parts rather than eight lines.
A switch the server holds off still says **Off for the whole server.** under its name, with its
switch greyed.

Alerts and detections became two cards of two rows: the switch, then the objects with their names
underneath and a chevron. The **Change** button is gone, because the row that says what is picked is
the row you tap to pick it.

Review and Explore were first drawn with the filters as a card of rows, which took about 200 dp of a
700 dp screen and pushed four reviews off the bottom. Two smaller ways were drawn: one row of chips,
or a single Filters row opening a sheet. The row of chips was picked. It keeps every filter one tap
away, and the camera choice becomes a chip that names the camera instead of a chip per camera, which
is where the second row went. Show reviewed became a chip in the same row, so it stopped needing a
row of its own. The sheet was dropped because it would add a second tap and a pattern the rest of
the app doesn't use.

The chips now sit in one row: the camera, the labels, the person on Explore, the day, Show reviewed,
and Clear once anything is narrowed. The row scrolls sideways when it has to, the same as the chip
rows before it.

With the new pages, against the real server: North cam showed its eight switches in four cards, face
recognition on and license plate recognition saying it was off for the whole server. Alerts and
detections showed the camera chip, Person and Car under Alerts, and Everything else under Detections.
Review put All cameras, Labels, All time and Show reviewed on one line with the list filling the rest
of the screen, and Explore put People between Labels and All time.

## A clip is cut from a file, not from a run

The bar draws a spell of recording as one run. In 0.8.2 that joining moved into
`FrigoRepository.recordingSpans`, so it is joined before it reaches the screen and the bar is handed
runs and nothing else. The bar wanted that. Playback did not. A cut is asked for from the start of the
stretch the piece begins in, and a joined run starts at the beginning of the whole spell, so a camera
that had been recording since the evening was asked for a clip from then to now.

It showed as a bar that stopped the picture. The stretch asked for was 23:59:55 to 02:21:01, 8,466
seconds, and the cut was still arriving at 49 MB with no first frame, so the player had nothing to put
there and sat on the still.

The repository hands over Frigate's own rows again: the ten second files a cut is actually made from.
`PlayerScreen` keeps both, joins the rows into runs for the bar and for the caption, and gives playback
the rows. The same scrub now asks for 120 seconds, and the file arrives in a moment.

On the emulator, dragging the bar back to 02:22 and letting go fills the picture with the recording from
there, and it carries on at 1×: the clock burned into the picture reads 02:22:37 on the first frame and
02:23:22 forty-five seconds later. `stamp()` shows minutes, so that is as close as the readout and the
picture can be held together, and the picture is not behind the bar by more than the minute it cannot
show.


## The count comes from the summary, and the list has to reach as far back

Review now says what is left, and one button clears it. Three things about the server had to be
settled first.

`/api/review/summary` answers a day at a time: `total_alert`, `reviewed_alert`, `total_detection`,
`reviewed_detection`, one entry per day plus `last24Hours`, which is not a day and is dropped. What is
left of a day is total minus reviewed. The period on screen decides which days are added up: one day,
yesterday, the day you picked, or all of them. It is asked with `timezone`, the phone's own, because
without it the server cuts days somewhere else and the numbers do not match the day buttons.

The two halves are counted separately, and only the summary can do that in one call. The tab on screen
is asked with its labels and its camera, so its number matches its list. The other tab is asked with
the camera alone, because its labels are its own. With no labels chosen the two answers are the same,
so one call serves both.

Then the numbers did not match the lists, and that turned out to be a bug of mine. The review list had
`after=0` sent for all time, on the reading that zero is the beginning. It is not: the endpoint treats
a falsy `after` as not given and falls back to the last day, so "All time" was only ever the last
twenty-four hours, and `Load older` could not reach past it either. The summary said 1,471 alerts were
left and the list showed fifteen. Sending one, the first second of 1970, lists all 1,471. A day's
alerts, and the count beside them, now agree.

Clearing happens in two requests' worth of work, however many reviews there are. The ids are collected
first, walking the same filters the list uses, two hundred at a time; then the whole set goes to
`/api/reviews/viewed` once. On this server that is eight small calls and 0.06 s each. The walk stops at
two thousand, which is more than a phone should ever clear in one tap.

There is no confirmation dialog. The list empties, the number goes, and `Put them back` sits in the
empty state with the ids that were cleared, so the mistake is one tap to undo. A dialog before every
clear would be noise on the days when clearing a morning's alerts is the whole point.

Checked on the emulator against the real server: 15 alerts for today, `Mark all as reviewed`, the two
numbers falling to nothing, `No alerts left to review.`, and `Put them back` returning all fifteen. The
four detections marked while testing were put back on the server afterwards.

## The calendar is one I drew, because the dots had to live on it

The day chip opened Material's own month. It draws a month well and there is no way to hang anything
off a day: `DatePicker` takes a selected day and nothing else, so a dot under the days with something
left was not going to happen inside it. Writing the month out is about a hundred lines: a grid of
seven columns, a header, two arrows, and a cell per day. In exchange each cell is mine to mark, to dim
and to close.

What is marked comes from the same summary the numbers use. `daysWithLeft` walks the day counts and
keeps the days where total minus reviewed is above nothing, so the dot under a day and the number
beside the tab are the same answer twice. The dots follow the tab: a day with three alerts and no
detections gets a dot on Alerts and none on Detections. Explore has no summary behind it, so it passes
no days and the calendar is only a calendar.

The weeks start where the phone says they start, through `WeekFields.of(Locale.getDefault())`, and
the letters along the top follow. Material's calendar does the same, and a calendar that begins on a
different day than the phone's own would read as a mistake.

Days ahead of today are dimmed and cannot be picked, and the arrow to the next month stops at this
one. Nothing has been recorded in a month that has not begun, so there is nothing to reach.

The month is worked out by `monthWeeks`, which turns a `YearMonth` into weeks of seven cells with
blanks at the edges. Seven unit tests cover it: a month starting on a Sunday leaves six blanks, a
month starting on the first day of the week starts at the first cell, a Sunday-first week puts Sunday
first, every day appears once and in order, every week is seven cells, a leap February keeps its
twenty-ninth, and the blanks never sit in the middle. Without those the grid is off by a day at some
month somewhere and only the eye would catch it.

One smaller thing on the same screen. The two numbers on the halves came out stacked on top of each
other inside `SegmentedButton`, so a button laid out its own children on top of the label it was
given. They are one `Text` holding an `AnnotatedString` now, which draws in one line and reads to a
screen reader as one label rather than two.

## A stretch goes to the phone or stays on the server

Save used to mean one thing: a file on the phone. It means two now, and the two are close enough in
sound that a pair of buttons side by side would need a sentence each for the difference to land.
One pill opens a sheet with two lines, each with its own sentence, and the sheet is where the answer
belongs. A second button under the picture would also have pushed the bar's own row about.

The export endpoints, checked against 0.18.2 with a real sixty second clip of `door_cam`:

- `POST /api/export/{camera}/start/{start}/end/{end}` with `{"source":"recordings","name":…,
  "image_path":""}` answers `{success, message, export_id, status}` and queues the work. A stretch
  the camera did not record is HTTP 400 with `{"success":false,"message":"No recordings found for time
  range"}`, which is put into words as "Frigate has no recording of that stretch."
- `GET /api/exports` lists them newest first, with `id, camera, name, date, video_path, thumb_path,
  in_progress, export_case`.
- `PATCH /api/export/{id}/rename` with `{"name":…}`, and `POST /api/exports/delete` with `{"ids":[…]}`.

The files sit under `/media/frigate`, and the addresses that serve them leave that folder off: the
video at `/exports/<basename>.mp4` (a real length, `Accept-Ranges: bytes`) and the picture at
`/clips/export/<id>.webp`. `servedPath` cuts the prefix where it is there and falls back to the folder
the file belongs in, so a server that reports the path differently still gets a working address.

`date` is when the stretch starts, not when it was kept. The field is documented as the time the
export was created, and the times say otherwise: a clip asked for at ten in the morning with a start
of 08:54 came back carrying 08:54, as did both of the server's own older exports against their file
names. So the list says the moment the footage is from. The first version of the row said "Kept 1 hr.
ago" for a clip kept a minute earlier, which is how the difference was found.

A clip the app kept is named after its camera and its moment, `Door cam Tue 3 Nov 08:54`, so the row
drops its own line for the moment when the name already ends with it. A clip named by hand keeps it.

Kept clips are fetched into the cache and played the way every other clip is, under `kept-<id>`. The
endpoint does support ranges, but a player on a home connection still benefits from the whole file,
and the code, the repair pass and the trim already exist.

## The clips list has its own tab

Five tabs is more than four, and the alternative was worse. Settings would have hidden a library
behind a page you go to for the switches, Explore mixes searching with a library, and reaching the
list only through the sheet means you can only look at what you have kept when you are keeping
something new. On the bottom bar it is one tap from anywhere, and the filmstrip says what is behind
it.

A row keeps the shape the rest of the app uses: `surfaceContainerLow`, sixteen corners, the picture
on the left. A clip still being cut has a spinner over its picture and does not open. The list asks
again every three seconds while one is in progress and stops when none is, so a clip is never left
saying it is being cut when it is done.

Delete takes the row away first and puts it back if the server turns it down, so a wrong tap is
visible rather than lost. Rename and delete both wait behind a dialog, delete because the file is
gone for good, rename because the name is typed.


## Sign out belongs to the server it signs out of

Sign out was a filled button across the width at the bottom of Settings. It read as the most
important thing on the page, and it sat right where a thumb comes to rest when the page is scrolled
to the end, so a wrong tap was easy.

It is a text button at the foot of the Server card instead, under the name it's signed in as. That
card already says which server you're on and who you are, so the way out of it belongs there, and a
text button is the size the rest of the cards use for a plain action.

## A first run that explains the two Android permissions

Frigo needs two things from Android that it cannot grant itself: permission to post a notification, and
being left out of battery optimisation. Both are easy to skip, and skipping them leaves an app that
looks broken. The first run says what each one is for, and opens the page that owns it.

The alerts page has four states, because the answer comes from Android and not from the app:

- Nothing ticked: the button is dim, and a line under it says a camera and an object are what it needs.
  Alerts start with nothing ticked, so nobody gets a buzz they did not ask for.
- Ticked: the button turns on, and a line says Android asks about notifications once.
- Allowed: a card with a tick and the picks, no camera list. It is done, so the page stops asking.
- Refused: an error card that says the phone's settings are where to change it, and a text button that
  opens them. The picks are kept, so allowing it there costs nothing but the one switch, and coming back
  to the app finds the new answer and moves the page on by itself.

The battery page is read again on every return for the same reason. Android's screen belongs to Android,
so a page that assumed its own answer would sit there saying On for Frigo after the fix.

## The walkthrough is remembered, and one flag decides

`onboarded` is a boolean in the same preferences as the server. Signing out does not clear it, so a phone
that signs out lands on the plain sign-in page rather than the tour again.

An install that predates the walkthrough never sees it. The flag starts absent, and the first launch
after the update reads it as "asked already" when a server is saved on the phone. The launch writes that
answer down, so the question is settled once instead of guessed at every start. A phone with nothing
saved writes false and keeps the walkthrough, including after it signs in half way through: the sign-in
happens inside the tour, so the saved server is no evidence of an old install.

The app holds the answer as a nullable flow and shows its own spinner until it is read. A new phone would
otherwise flash the tabs before the welcome, and an old one the welcome before the tabs.

Settings can ask for the walkthrough again with a text button in the About card. It is a text button
because it is a small occasional thing, which is the shape the rest of the cards use for one.

## The walkthrough draws its pictures instead of showing yours

The first run shows what a tab looks like, and the honest picture would be your own cameras. It is not
yours, so the pictures are drawn: a porch, a driveway, a back yard and a garage, in `SceneArt.kt`.

They are Compose vectors on a 160 by 100 box, scaled to whatever box they land in. Nothing to ship as an
image file, and the same drawing serves the welcome, the four tiles, the rows and the clip frame.

The box is wider or narrower than the drawing on most pages, so the drawing is cropped at the edges
rather than squashed, the way a camera picture is. That is why the clip frame is 16:9: a wider frame
crops a 160 by 100 drawing down to its middle, and the car fell off the bottom of it.

Daylight scenes, in both themes. A night version was drawn first and dropped: it is near black on a light
card, and at thumbnail size the four scenes look alike once the only light left is a lamp. A drawing does
not change with the theme, so one set reads the same in Day and Night, and the page around it is what
changes.

The bar under the Cameras page copies the real strip rather than approximating it: the kept hours as a
wash of the page ink, and the flags as slivers inside the band, in the same red and amber the timeline
uses.

## The sign-in form is a card of rows, so the first thing you see looks like the app

The three fields were outlined boxes on the page, which is a shape nothing else in the app uses. Every
other screen is filled cards with a low-contrast block for each line, so the form is now the same: one
filled block per line, an icon at the left of each, and the name of the field above what you type.

That costs the material text field's own container, so `SignInForm.kt` builds the line from a
`BasicTextField` inside a `Row`. The focused ring is two dp wide and always there, clear until the field
has the cursor, because a ring that appears on focus moves the text two dp sideways otherwise.

The password carries an eye at its end. It is the one field where what you typed is hidden from you,
which is what makes typing it wrong easy to do twice.

The words are the same as before, including the port hint, which sits under the address it belongs to
rather than loose between two boxes.

## The walkthrough splits the Cameras tab in two

One page was trying to describe two screens: the grid of four cameras, and one camera opened with the
day under it. The words had to serve both, so they served neither well.

The walkthrough is six pages now. The first is the grid on its own. The second is a camera open: the
picture with its Live tag, the day strip, and an hour of the bar with the playhead in the middle. Both
keep Cameras lit in the bar at the bottom, because the second is reached from the first. The dots go to
six, and the last page's button says Done.

The figures are drawn at the real bar's own heights, a minute a line and the bands at 20 to 36 dp and
the slivers to 52, so the small copy reads as the same thing as the bar it stands in for.

## The live picture keeps a camera's shape

The walkthrough's frame was one height for all six pages, 246 dp, so the page with the day strip and the
hour bar under the picture left the picture the rest of the room: about 2.5 to 1 on a wide phone. A
camera is not that shape, so the page taught the wrong picture.

The frame on that page is now worked out from the width: 16:9 inside the 12 dp of padding, then the strip,
the hour bar and the two gaps added on. About 305 dp on a 411 dp phone. The other pages keep the fixed
height, because a clip frame and a list of rows are the shapes they are.

The trade was one page with its own height. The alternative was dropping the hour bar so the frame stayed
short, which would have left the strip as the only thing under the picture.

## Every thumbnail wears the same corners

The 112 by 63 stills on the Review, Explore and Clips pages were square, while the small camera tiles
under a live picture have an 8 dp corner. Two shapes for the same kind of thing reads as an oversight,
so the three pages now use the 8 dp corner too: on the picture alone where there is no overlay, and on
the box around it where a play mark sits on top, so the mark cannot spill past the corner.

The Clips page is titled Saved clips. A clip there is on the server, and saving one to the phone is the
row's own action, so the title names where the clips are rather than what you did. The empty state
follows it: nothing saved yet.

## Alerts follow the server, not a list on the phone

The phone kept its own two lists: which cameras buzz, and which objects. They were convenient and they
were wrong. Frigate already knows which cameras may tell anyone anything, on its notifications page, and
which objects make an alert, on its alerts page. A phone with a third opinion needed both kept in step by
hand, and the usual failure was quiet: a camera turned on in a browser, the phone still silent, nothing
saying why.

Three answers now decide a buzz, all on the server: notifications on for the server, notifications on for
that camera, and that camera's alerts on with the object in its list. Turning any one of them off silences
the phone, which is the same rule Frigate applies to its own notifications.

The app keeps a copy of those answers rather than an opinion. The copy is refreshed when the app opens,
when the socket reconnects, and after a change made on the Review page. It is stored on the phone so a
restart with no signal still knows what to watch, and so the quiet notification can say what is happening
without asking first. A change made in a browser lands the next time the app looks, which is when you open
it.

The cost is that the phone cannot be quieter than the server. There is no per-phone narrowing any more: a
camera that buzzes in Frigate's own app buzzes here too, and the only place to change it is the server.
That is the trade the plan took, and it is worth saying out loud.

A camera with no alert list of its own follows the server-wide list, because that is what Frigate's own
config merge does. Reading a hardcoded `person, car` in that gap, which is what the code did before, meant
the phone could disagree with the server about a camera nobody had touched.

Two ways of buzzing are tried behind a switch in Settings, and one of them will be kept:

- Per event, on the `events` topic: a buzz for each thing the server tracks, held to one per camera every
  twenty seconds.
- Per happening, on the `reviews` topic: a buzz for each moment the server calls an alert. A review that
  starts as a detection buzzes when it turns into an alert, but only inside ten seconds of its own start,
  which is the window a zone needs. A review that changes twice buzzes once, because its id is kept for
  three minutes.

The review topic is the one that matches what the alerts page means by an alert. The event topic is what
the app shipped with, and it is cheaper to reason about, so both run until one has been tried on real
cameras.

Turning notifications off on the server, or off on every camera, would otherwise look like a broken app.
The quiet notification and the Settings row both say which switch is doing it.

## The settings pages read a copy when the server is away, and one phone holds several servers

Two things that arrived together. The settings pages had to open while a server wasn't answering, and a
phone with two servers needs that twice over.

Every settings page used to be a round trip: `/api/config` and `/api/profile`, or no page. The pages are
now built from those two answers, and the answers are kept on the phone as one block whenever they arrive.
A live answer is used as it is. The copy only stands in when the call failed in a way that means the server
was never reached: no network, a name that doesn't resolve, or a proxy saying 502, 503 or 504. Anything the
server actually answered is passed on as before, so an aged-out session still lands on the sign-in page and
a certificate the phone won't take still says what it is. Reading a copy in those two cases would hide a
problem with a stale page.

The copy is read-only. Each page says when it was read and turns its switches and rows off. Changing a
setting against a stale answer would be a guess about what the server has now, and sending that guess when
the server came back is how a phone ends up disagreeing with the box. Queuing the changes was the other
option and it was turned down for the same reason as the last release's per-phone alert list: a second
opinion about settings is the thing being removed, not added.

The page shapes are not new. `CameraSwitchPage` and `ReviewPage` are still what the screens read, built from
the copy instead of from a call, and each carries a `readAt` that is null when the answer is live. That is
what the banner and the disabled switches turn on, and it keeps the screens free of any knowledge of where
the answer came from.

Servers are a list with one active. Each entry keeps its own token, so a switch is one tap and no signing in
again. What a server decides for itself is keyed by its address in DataStore: its alerts switch, the copy of
its rules, its camera layout, and the cached settings. The theme, the live tile switch, the walkthrough and
the per-camera picture sizes stay with the phone, because they are about how this phone is used rather than
whose box it is looking at.

A phone from 0.10.4 has one server under keys of its own. The first read turns those into a list of one,
hands its alerts switch, rules and layout over to it, and removes the old keys.

Signing out forgets the server rather than only dropping its token. The alternative, leaving a row behind
for every server you signed out of, fills the list with servers you said goodbye to, and there is no second
use for that row.

Switching resets the tabs. `MainScaffold` is keyed on the active address, so the navigation controller and
the view models above it start again rather than showing what the last server answered. The alert socket is
restarted with an action of its own, because leaving a connection to the old server open while the settings
copy is the new one is the one state that would buzz about the wrong cameras.

## All Cameras is a batch, not a master switch

The app read the top switch on the server's notifications page as a gate: with it off, nothing on any
camera could buzz, and Settings said so in red. Someone running a server with that switch off and every
camera on got a phone that reported itself silent and a page telling them nothing would buzz.

The switch is a batch over the cameras. It turns them on and off together, and turning a camera on by
itself afterwards is the state the server keeps, which is how Frigate's own page describes it: enable
notifications for the desired cameras. So each camera's own answer decides a buzz, and the server-wide
value is no longer asked. It is still read from `/api/config`, because the file has it, but nothing
branches on it.

The two places that said "Notifications are off on your server" are gone. What is left is the one state
that really does silence every camera: every camera off. Both the banner on the settings page and the
quiet notification say that, and the copy is unchanged, because a buzz still follows the server.

## Quiet hours live on the phone

Everything else about a buzz is the server's. Quiet hours cannot be, because there is nothing for the server to
hold: Frigate publishes reviews whether or not any phone is listening, and what has to go quiet is one phone's
notifications. A Frigo-only key in Frigate's config would make the server the owner of a setting it cannot act
on, and Frigate's own page would neither show it nor keep it. So the window is kept in DataStore under the
server's address, the way that server's alerts switch is, and the server is never asked about it.

The rule that the phone cannot be louder than the server still holds. Quiet hours only ever take a buzz away.

An alert inside the window is dropped rather than posted silently. A silent notification still lights some
screens, still fills the shade, and still costs a thumbnail and a model call, and half the point is the night
going by without a pile of them. Review keeps what the server saw, so nothing is lost beyond what the server
had already lost. The review is marked as buzzed when it is dropped, so one that changes again does not get a
second chance the moment the window ends.

The window is half open: from the start minute up to it, and not the end minute itself. It wraps when the
start is later than the end, which is the usual night. Two equal times mean all day, the one reading that
makes a single pair of times mean a single stretch. A window with no camera picked silences nothing, so a
half-finished setup fails towards still buzzing.

The quiet notification has to say when it ends, for the same reason every other silence in this app says why:
going quiet without a word reads as a fault. It is redrawn from a wait inside the service rather than from an
alarm, because the service is already alive and a service Android has killed has nothing to redraw anyway. The
wait is until the next boundary - the window opening or closing, or a hush running out - which also lets a
clock change or a flight to another time zone correct itself within one boundary.

The hush is an hour over every camera. It is the "be quiet now" that does not edit the times, and keeping it
separate means a quick silence cannot quietly become the new schedule.

Coverage is per camera because that is the case worth a setting: the street going quiet overnight while the
front door still tells you. It also means a camera renamed on the server drops out of the set, which is why
the page lists every camera rather than only the picked ones.

## The app speaks five languages

Every word the app says now lives in `values/strings.xml`, with Spanish, French,
German and Portuguese beside it in `values-es`, `values-fr`, `values-de` and
`values-pt`. Nothing in the Kotlin says anything to a person.

**Why the standard files rather than a word list in the code.** A string file is
what Android, translators and every tool already understand. The picker reads the
same place it writes, so it agrees with Android's own per-app language screen on a
phone that has one.

**Why AppCompat.** Android 13 keeps a per-app language itself, and this app still
runs on Android 8. `AppCompatDelegate` does the same job from API 21 up, and on 13
and later it hands the choice to the platform rather than keeping a second copy.
That is the only reason the app depends on it; `MainActivity` is an
`AppCompatActivity` and the window theme is AppCompat's so it can be one.

AppCompat stores the choice (`autoStoreLocales`) and puts it on before the first
screen is built. Without that, a phone in French would open in English and turn
over a moment later.

`res/xml/locales_config.xml` is what puts Frigo in Android's own language list. It
is the same list the picker shows, in the same order.

**Dates follow the app, not the phone.** A screen in German with "Sun 1 Nov" under
it is a mistake you notice at once. The readout under a camera's bar, the day
chips, the calendar's month and weekday names, and "14 min ago" are all built with
the app's language. The 12- or 24-hour clock stays the phone's, because that is a
habit rather than a language.

**What stays in English.** Frigate's own object labels (person, car), the names of
your cameras, and anything the server sends back as a refusal. Frigate's web page
shows the same words, and a phone that invented its own names for them would
disagree with the server it is looking at. The question the app asks a model about
a picture stays English too: it is written for the model, not for a person, and
the sentence that comes back is the server's.

**The words that aren't on a screen.** The alert notification, the "Watching for
alerts" line and the messages the data layer builds are posted from a service,
which is handed the phone's context rather than the app's. `Context.words(...)`
and `Context.counted(...)` resolve a string in the app's language for those three
places. Without them a phone in French would have a French app and an English
buzz.

**The cost.** AppCompat is in the APK for one job. The translations were written
by the same hand as the English, so a wrong word is wrong in four languages at
once; the glossary of Frigate's terms is the thing to keep consistent.

**The tests.** Five of them read sentences that are now resources, so they run
under Robolectric with the real strings. That also means a missing key fails a
test rather than showing a blank line on a phone. It is a test-only dependency:
none of it is in the APK.

## The lock asks on a fresh start or a close, not on every return

A camera app is something you flick to for a look at the drive. Asking for a
fingerprint every time you come back is the thing people switch off after a week,
and then it is off for good.

Two things count as opening it again: the process starting, and the app being
closed rather than left. Swiping it out of the recent apps list, or backing out of
it, is a close, and the next open asks. Coming back from another app is neither.

The first version only looked at the process, and it was wrong in one direction.
Swiping the app away leaves the process alive for a while, so the next open went
straight to the cameras, and the lock only ever appeared after a force close.
The close is now said rather than waited for: `onDestroy` with `isFinishing` is
what tells a close from a screen being rebuilt.

The answer lives on the container rather than in the activity, because the
activity comes and goes with the screen. A turn of the phone never reaches it,
because the manifest hands that to the activity rather than rebuilding it.

Rejected: locking on every resume, and locking after a few minutes away. Both ask
at a moment you did not choose.

## The switch only turns on through the phone's own prompt

Turning it on runs the prompt first, and only a success writes the switch. A lock
you can switch on without being able to get back through is a brick with a
switch on it.

A phone with no screen lock at all cannot turn it on, and the row says why. If the
screen lock is removed later, the cover opens on a tap and says so. Trapping
someone out of their own app is worse than being unlocked for a while.

Turning it off never asks. You are already inside, which means you already got
through it.

## Android 11 draws one sheet, and older versions need two paths

The platform will not put a weak sensor and the PIN in one sheet before Android
11, and asking for `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` on Android 9 would
refuse a phone whose face unlock is weak. So there are two shapes:

- Android 11 and later: one sheet, `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`. It
  brings its own cancel and refuses a negative button, which is why there is none.
- Android 8 to 10: `BIOMETRIC_WEAK` alone, with "Use my PIN" as the negative
  button, opening `KeyguardManager`'s own credential screen.

Both end in the same place, so the cover does not care which one ran.

## The cover is drawn over the app, not instead of it

The app is built under the cover rather than after it, so unlocking lands on
cameras that have already loaded rather than on a spinner. The cost is a second
or two of camera traffic while the cover is up, which is the time it takes to
unlock.

The cover itself is opaque. The first version was the app's background at 88%,
which let the screen underneath read through: an error line and a Try again
button sat across the padlock, and a camera picture would have been a smudge of
the thing the lock exists to hide. What is left is the tab bar, drawn rather than
shown, at 30%, which says where you are about to land without saying anything
about what is behind.

Rejected: pausing the screens' loops while covered. It would mean threading a
flag through all five screens to save a second of traffic.

## FLAG_SECURE for as long as the switch is on

A lock that leaves the last camera picture in the recent apps card is half a
lock. With the switch on, the app is a blank card there and a screenshot comes
out blank.

It reaches further than that: no screen recording, no casting, and no screenshot
of anything in the app, camera views included. That is the same rule seen from
another angle, and it is worth knowing before it is reported as a bug.

Notifications keep their pictures. An alert's picture is the whole reason it is
useful, and it is already on the lock screen. Hiding it would mean the
notification says something happened without saying what.

## Hiding a camera is this phone's own

Frigate has two switches per camera that look like the same idea: `ui.dashboard` and
`ui.review`, which keep a camera off its dashboard and off its review page. Both are
the server's, both need an admin, and both change every phone and browser on the
account. Neither says anything about a buzz.

What is turned off here is this phone's screens and this phone's alerts. So the list
lives on the phone, in DataStore beside the quiet hours: which cameras are off, what
this phone calls them, and the order they appear in. It is one block per server, so
two servers on the phone keep two lists, and signing out forgets one.

A hidden camera leaves the five places this phone draws the server's cameras: the
Cameras tab, the strip of other cameras under a picture, the chips on Review and
Explore, and the camera list on Alerts and detections. It does not leave Review's
list, its counts or its days. A review is a thing the server already decided was
worth a look, and hiding a camera is about what the phone puts in front of you, not
about rewriting what happened. A hidden camera opened from an alert still works,
picture and bar, because the app has to be able to show you what it just told you
about.

Alerts and detections is on the list because it is a page about four cameras, one
at a time: what makes an alert and what makes a detection. A camera you have turned
off on this phone is one you have stopped watching, so it is not one to set up
either. Its settings stay on the server, and they are there again the day you turn
it back on. The page with all of them off says so and names Settings, Cameras,
rather than reading as a camera whose settings the app can't read.

The buzz is answered where it is decided. `ReviewBuzz.buzzes` takes the hidden set, and
a camera in it never buzzes, before the rules are read. The watching line counts only
the cameras this phone still tells you about, and with all of them off it says so and
names Settings, Cameras. Silence with no reason reads as a fault.

The name and the order are the phone's for the same reason. What a camera is called in
the app's own sentences, and where its tile sits, is about this phone. The server's key
is what every URL is built from, so the `name` in Frigate's config is never rewritten,
and the camera's own page still reads the server's name when you clear yours. A camera
hidden by name that the server later renames comes back into view, because the stored
key no longer matches, which is the right way round: a stale hide is worse than a
camera you have to hide twice.

Rejected: Frigate's `ui.dashboard` and `ui.review`. They need an admin, they change
every phone, and they stop at the web page.

## Only these objects: a list the phone keeps because the server won't hear it

What makes an alert is Frigate's: a camera's notifications switch, its alerts switch,
and the objects on its alerts page. A phone signed in as anyone but an admin cannot
change any of it. `/api/config/set` answers 403 rather than 401 for a role that isn't
allowed, which the app already tells apart as `NotAnAdminException`, so the save is
refused rather than lost silently.

That left the app telling a non-admin to go and change something they had no way to
change. Frigate has no per-user notification filter either: its own push sends every
alert for the cameras the account may see. So the phone keeps a short list of its own
and uses it to narrow what the server already sends. It never writes to the server, and
it can only take an alert away. The server's own pages and its other phones are
untouched, which is the same rule the quiet hours and the hidden cameras follow.

**Empty means everything.** A phone with no list behaves exactly as it did before, so
nothing changes for anyone who never opens the page. Tapping the last object off would
otherwise mean the whole lot, which is why the picker keeps a draft and Done needs at
least one tick. Everything is the row that means the lot, and it clears the list and
closes, so the empty list is only ever reached on purpose.

The picker offers the union of the alert objects of every camera this account may see,
built from the copy of the server's settings the phone already keeps. That means it
opens with the server away, and it lists anything ticked even when the server no longer
alerts on it, so a renamed label can be taken off rather than sitting there unseen.
With no answer at all, and no copy, it lists only what is ticked and says the server
can't be read. Unlike the server's own pages, it stays editable: nothing here is going
to the server.

The watching line had to learn the same list. It counts only cameras with an object
left after it, and names what is left. With the list leaving nothing, it says the list
is why nothing will buzz, after the server's own empty states and before the hidden
cameras, because the first thing that is true is the one worth fixing first.

**The page is the server's, so the icon is an admin's.** The tune icon on Review was a
way into a page a non-admin could only look at and be told off by. It is drawn only when
the settings answer says the account is an admin, and the page's own red line stays as a
guard. The role is kept by the repository in a flow: every settings answer already
carries it, and the copy on the phone has one, so this costs no extra call.

The two rows that belong to the server moved with it. Alerts and detections and AI
descriptions now sit in the Server card with System, and that card is shown only to an
admin. The Notifications card keeps what belongs to this phone: Enable, Only these
objects, Quiet times, and the battery note.

**The picker speaks the same language as every other settings page.** It was built
from the Review label picker, which is a bare list with an outlined search box, and
that reads as another app's page. It is now the same stack the rest of Settings uses:
a heading over a card, a row an icon and a checkbox, dividers clear of the icon, and
a filled search block with a ring while the cursor is in it. The rows are tapped
rather than the checkboxes, so a tap anywhere on a row counts and every row is the
same height.

**The chip sets a camera, so the list is kept per camera.** The first version had one
list for every camera and a chip that only narrowed what was on show. That read as a
filter but behaved as a scope, and it was wrong in two ways: unticking an object with
one camera picked unticked it everywhere, and a label the picked camera doesn't alert
on was still listed because another camera had it ticked. Both are the same mistake,
one list pretending to be several.

The list is now kept per camera, and one camera is set at a time: there is no
all-cameras scope on the page. A camera opens with every object it alerts on ticked,
and you untick what you don't want, so an unfiltered camera reads as what it is
rather than as a button called Everything. Leaving every object ticked is stored as
no list at all, which is how everything is kept: a label Frigate adds later is
included without opening the page again. Leaving a camera writes what was ticked for
it, so looking at another camera doesn't throw the first choice away. Done needs at
least one tick, so unticking the last object can't mean "everything" by accident;
ticking them all again is how you get back. The shared list and the camera lists are
one block on the phone, so a copy written by the version with a single list reads as
a shared list with no cameras of their own.

Rejected: an Everything row. It was indistinguishable from a camera nobody had set,
so choosing it on one camera looked like it had spread to the next, and it was a
second way to say what ticking every object already says.

Rejected: an all-cameras scope. It offered the union of every camera's alert objects,
so a tick could do nothing on some of the cameras it claimed to cover, and it hid the
one thing worth knowing: what this camera tells you about.

A camera with its Alerts switch off in Alerts and detections never makes one, and a
camera left off the alert list has no objects to make one from. Neither is offered:
there would be nothing for a tick to narrow. What is stored for such a camera stays
on the phone, so it applies again if alerts are turned back on.

## A named person can be left out, by waiting for the sentence

Frigate has no way to leave a recognised person out of an alert. `review.alerts` is
filtered by object and by zone, and the name Frigate's face recognition works out is
not one of the things that can be filtered: there is an open request for it on
Frigate's tracker, and the answer there is a separate notifier or nothing. Its own
web push sends every alert for the cameras an account may see, so the server can't
narrow it per phone either.

The name is on the alert the phone receives: in `data.sub_labels` when face
recognition has it, and in the sentence Frigate writes about the review. So the phone
keeps a short list of its own, of names to stay quiet about, beside the objects list.
It only ever takes a buzz away, and the server and its other phones are untouched.

**The first version waited four seconds and it was wrong.** It held an alert for four
seconds after the review started, assuming the name would arrive as a sub label by
then. On the owner's server it didn't: the alert buzzed with "Person walking", and
Frigate's description added "Matt walking" to the same notification twenty seconds
later. A name that arrives with the end of the review cannot be caught by waiting a
few seconds.

So an alert waits for the sentence. When this phone's list has anyone on it, a review
that qualifies is held until Frigate's description arrives, and the latest copy
decides: a name in the sub labels or one in the sentence is enough to drop it. A
review that ends with no description gets six more seconds, and one still open after a
minute is decided without either, so a description that never comes cannot swallow an
alert. With nobody on the list nothing is held, so a phone that never opens the page
behaves exactly as it did.

The cost is the delay: alerts arrive when the review ends, about twenty seconds later
for a person walking past. That is what the phone pays for the name. A server that
doesn't describe its alerts has no name to wait for, so the list does nothing there and
the page says so.

Rejected: buzzing at once and cancelling the notification when the name turns up. A
buzz that is taken back is worse than one that arrives twenty seconds later, and the
sound has already happened by then.

Rejected: four seconds, then decide without a name. It cannot work: the name is not
there yet.

The page offers the names from `/api/sub_labels`, the same endpoint Explore's People
filter uses, plus anything already ticked, so a name Frigate no longer recognises can
be put back. A name Frigate has verified carries a `-verified` suffix that the app has
never shown, and the tick matches it either way.

## Alerts and detections sets one camera at a time

The same reasoning reached the server's own page. Its All cameras scope wrote Frigate's
shared list, and its picker offered every object any camera could report, so a tick
there could do nothing on some of the cameras it claimed to cover. Frigate's own
settings screen sets one camera at a time for the same reason: a list that spans
cameras hides which camera does what.

So the chip lists cameras only, and the page opens on the first one. A camera that has
never been given a list of its own follows Frigate's shared list, and the page shows
that list; editing anything gives that camera a list of its own. The page no longer
writes `review.alerts.labels` itself, so the shared list stays exactly as the server
has it and keeps covering the cameras nobody has set. Frigate's own web page still
edits it, and a browser change is picked up the next time the app reads the settings.

## The label pages offer only what the server can report

Frigate tracks one object by default — person — and naming a label as an alert does
not make the server detect it. The app offered every label Frigate knows, eleven of
them, so an admin could tick cat on a server that has never tracked a cat and end up
with an alert that can never fire. Frigate's own docs say it plainly: setting labels
for alerts and detections does not enable detection of new objects.

The list is now what the server can actually report: the objects each camera tracks,
and the sounds a camera listens for when audio is on for it and for the server. A
camera that names no list of its own follows the shared one, which is how Frigate
merges them; with no cameras at all, the shared lists are the answer. Anything
already chosen stays listed even when it can't be reported, so a label set before
this change can be taken off rather than sitting there with no way out.

What the page doesn't do is turn tracking on: that is Frigate's own Objects page, and
the app has no page for it. The picker says in one line what it is showing, so a
missing cat reads as "not tracked" rather than "the app lost it".

The Detections tab reads the same list, so the "everything else" it offers is bounded
by what the server can report too.

Both pickers are the same stack every other settings page uses: a heading over a
card, a row with the tag icon and a checkbox, dividers clear of the icon, and the
same filled search block as the phone's own object list. The "Tracked" mark sits
beside the checkbox, on the rows it belongs to. They also keep the scaffold's
padding now, so the page no longer draws under the system bars.

The phone's own Only these objects page reads the same answer: it offers the alert
labels each camera can report, so a label the server can't detect isn't there to
tick. Anything already on the phone's list stays listed, so it can be taken off.


## A recognised face reads as `person-verified`, and the rule said `person`

Frigate labels the object under a person it has matched to a known face as
`person-verified`, while a camera's alert list names the object itself, `person`.
The phone compared the two as different things, so every review whose object was a
recognised face was dropped before it could buzz. That is why alerts stopped arriving
with Matt's name ticked or unticked: the people list was never the reason.

The fix is one place: a label is read as the object it stands for, with the mark
removed, before it is matched against the server's lists. The phone's own objects list
gets the same reading, and so do the notification title and Review's rows, which had
already learned to hide the mark.

The people page also had a trap. Done was greyed out while nothing was ticked, on the
reasoning that an empty list should not be written by accident. But unticking the last
name is exactly how you stop staying quiet about someone, and Everyone was the only
way to write it. Done now saves whatever is ticked, empty included, which is the same
state as Everyone.
## Only an admin moves the phone between servers

Adding a server from Settings, and switching to one already saved, are now an
admin's. A non-admin sees every server the phone holds, with the one they are on
ticked; the others are not taps and carry no chevron, and Add a server is not
drawn. Sign out stays, and so does what it does when another server is saved: the
next one takes over.

The reason is the shared phone. Saving a sign-in and choosing which box the app
points at are about this phone, but the choice decides what the phone shows
everyone holding it. Someone who is not trusted with the server should not be
able to move it onto another.

The role is the current server's, because there is nothing to ask before a server
is added. The account you are on is the only role the phone has.

The screen reads `repository.admin` rather than the camera switch page's answer.
It is the flow the rest of the app uses for the server's own pages, it is already
known when the page is drawn, and it does not flash the non-admin shape while a
network answer is on its way. No answer at all reads as not an admin, which hides
the rows until there is one.

The list keeps every saved server because it is the phone's record of what it
holds. A server that is listed but cannot be moved to says more than one that has
vanished.

Signing out and the sign-in page are left open. Signing out has to leave a way
back in, and that page is the same one a new phone starts on. Locking its address
would strand someone whose role changed on the server, with no way left to reach
it.

Rejected: hiding Sign out with the rest, which would leave a phone that cannot
leave a server; locking the address on the sign-in page; and a refusal in
`switchTo` as well, since the choice is offered in one place and nothing else
reaches the saved list.

The server's own pages moved up to sit under Servers, in a card called Frigate. A
second card called Server read as two servers, next to the Servers card above it.
The card is still an admin's.

## An Everyone row is a trap, so the people page has none

The page had a row called Everyone, which cleared the list. It was ticked while nobody
was on the list, so unticking the last person left it ticked, and it read as "everyone
is now left out" when it meant the opposite. Two mental models, one checkbox.

The same trap as All cameras on the alerts pages: a control that stands for "everything"
sits beside the things it stands for, and the two look alike. Those pages are set one
camera at a time, and this page is set one person at a time. With nobody ticked the list
is simply empty, which is everyone reaching you, and the page says that with no row at
all.

The Settings row below People to leave out said Everyone for the same empty list, which
had the same problem in a different shape. It says No one now.

## The card under a review's clip is Frigate's own words

Frigate hands out a title and a one-line summary about each review it looks at, and both
were written for a notification: 80 characters and 70 to 140. It also writes `scene`,
150 to 600 characters, which is the narrative its own page shows. The card reads the
scene, and falls back to the summary only because a server from before it existed still
writes one. The card holds neither the concerns nor the confidence: a person watching
the clip has already seen the thing the model is describing.

The row says the title Frigate wrote instead of the object names. It is a name for what
happened rather than a list of what was in the frame, and the row was already clipping
to one line. A review with no title keeps the object names, and "Motion" when it saw
nothing it can name.

Opening a review asks the server for it again rather than listening for the description
on the socket. The socket is where alerts are decided, and it is held by a service even
when no screen is open; making it also feed a screen would mean two paths for one
answer. `GET /api/review/<id>` is the same row the list sent, and it is one request
while you are already waiting for a clip.

Only `data` is taken from that answer. The server keeps `has_been_reviewed` per user and
joins it in on the list call alone, so the single-review answer never carries it. Taking
the whole row back would quietly un-watch a review that was marked watched a moment ago.
`withWordsFrom` is that rule in one place, so a test can hold it.

The card is not drawn on its side. Landscape is where the clip is meant to fill the
screen, and a card would take the height the picture needs. The viewer's tree stays the
same either way, so turning the phone neither fetches nor restarts the clip, and the
card comes back on the way round.

The card belongs to reviews alone. A clip kept on the server and an event in Explore
carry nothing Frigate wrote about them, and a card with nothing in it would be a frame
around a blank. `ClipViewer` takes the slot optionally and both of those pass nothing,
so their viewers are untouched.

Rejected: reading the summary instead of the scene, which is written for a notification
and stops before the story does; and polling the list for the description, which would
need a request on a timer for an answer the open call can bring once.

## A review opens as a page, not as a black box

The clip viewer was built for an event in Explore and for a clip kept on the server, and it fills the screen with black because it is a clip and nothing else. A review is more than a clip: the picture starts below the status bar rather than under it, the cameras that saw the same moment sit beneath it, and the card takes the rest. So `ClipViewer` has a sheet layout now, and only the review player asks for it. Explore and Clips keep the full screen one.

The line with the camera and the time moved out of the picture and onto the page above it, with the close mark. The picture is a rounded frame with a margin now, and a title over it would sit in a corner of its own. On its side the sheet becomes the full screen clip again: there is no room for a card or a strip. The picture keeps the same slot in the tree both ways, so turning the phone does not fetch or restart the clip.

The other cameras are stills of that moment, from `/{camera}/recordings/{moment}/snapshot.jpg`, the same request the camera screen makes for its strip. A clip each would be one cut and download per camera to answer a question a picture answers. A camera with nothing recorded then comes back blank, which is the answer.

The facts on the card are the server's own: objects and recognised names, zones, the kind of review, its length, `potential_threat_level` and `other_concerns`. Confidence is left out, because a percentage from a model reads as a fact and is only an opinion. The threat badge appears only when Frigate says suspicious or critical; a badge on every ordinary moment is noise.

Tapping a camera opens the player at the review's start, which meant a `startMoment` on `PlayerScreen` and an optional `at` on its route. It opens on the still of that moment with the bar there rather than on the stream, so what you tapped is what you get.

## Your settings are yours, whoever is holding the phone

The settings a person makes on a server were kept under the server's address alone, and
signing out dropped every one of them. Sign back in and the alerts switch, quiet hours,
the objects and people lists, the cameras you'd hidden, the names you'd given them and
their order were all gone, while the address and username were kept for the sign-in
page. Signing out also removed the server from the list, which was the written reason
for clearing the rest: the row had no second use.

Two things were wrong with that. Signing back in to the same server is the ordinary way
back, not a goodbye, so the screen asking you to type your password again is the last
place that should also ask you to redo your preferences. And the row a shared phone
needs is per username, not per address: two people who use one box are two answers to
the same question.

So signed-out settings stay. What you chose for yourself is named after the server and
your username together, and only what the server itself said - its rules and its copy of
its settings - stays named after the server, since that answer is the same for everyone.
`adopt` hands what an older version kept for the server alone to the account signing in
the first time, and removes the old copy, so updating doesn't cost anyone the settings
they already had.

Sign out takes the row and the address off the phone and leaves your settings where they
are. Nothing reads them until you sign back in, and nothing else on the phone can be
changed by them.

## A review's scene can arrive as a list

One review on the server carries its scene as a JSON list holding one sentence rather
than as the sentence. Frigate keeps what its model answered, and the model answered with
a list that time. The model here declared text, so the whole page of reviews failed to
read and the Review tab said `Unexpected JSON token at offset 76685`, which is where the
square bracket sits.

The list asks for thirty reviews at a time, so the one bad row sat beyond the first
screen and the tab looked fine. The walk behind "Mark these as read" asks for two hundred
at a time and reached it on the first page, which is how a broken row in the middle of
five days of alerts turned into a button that never worked.

`SceneText` reads the scene either way and joins a list into the sentence it was meant to
be. A field that arrives in the wrong shape should not take the page down with it, and
this one is Frigate's own writing, not something the phone asked for.

## Logs follow the server's own feed

Frigate's `/api/logs/{service}` answers the whole of the current file, and with
`?stream=true` it answers text and pushes each line as it is written. The page
reads the file once, then follows the feed. Asking again every few seconds would
copy a few hundred kilobytes for a handful of new lines, and the new lines would
arrive late.

The feed is closed when the page is left, when the service changes, and when the
response ends. Closing the response is what unblocks the read. A feed that fails
is opened again after five seconds. One that says nothing for a minute is opened
again at once: a rolling log can be replaced under an open feed, and the old file
stays quiet for ever.

Rejected: rereading the file on a timer. It costs a whole file for each look, and
a line written just after a read waits for the next one.

## Following is a switch, not a scroll

A list that stops following when you scroll up decides for you, and a small
movement would stop the page without saying so. The chip says Following or
Paused. While it is on, the newest line stays in view. Paused leaves the view
where it is while lines collect below, and turning it back on goes to the newest.

The cost is that scrolling up while Following is on does not keep you there: the
next line takes you back down. Pausing is one tap, and the chip says which way it
is set.

## The log page keeps five thousand lines

The first read is the whole file, and a busy Frigate writes a line a second or
more. Five thousand lines is long enough to scroll back through a day of noise at
a phone's width, and short enough that the list stays cheap to draw and to keep in
memory. Older lines go as newer ones arrive, and a note at the top says so. A log
that silently loses its beginning reads as a bug.

## The three services keep their server names

`frigate`, `go2rtc` and `nginx` are the names the server uses in the path. They
are not translated and not capitalised. A server answer, a log line and a search
on the web all use the same lower case word, so a translated name would be one
more thing to map back to what the server said.

## There is no copy on the log page

Copying a log is what you do to send it to someone. This page is for reading what
your own box is saying. A long press to copy would also fight the list's own
gestures, and a button would need somewhere to put the text and a way to say it
arrived. Neither is here.

## The television is a second app, not a mode in the phone app

A television is a different thing to use: it has no touch screen, its launcher
shows landscape banners, every press comes from a D-pad, and it is watched from
across a room. Folding that into the phone app would mean a landscape layout with
focus handling and a leanback launcher entry, all inside an app that is mostly
read with a thumb.

So `tv/` is its own application with its own id (`nz.mckenzie.frigo.tv`), built
from the same repository, signed with the same key and released under the same
version. The two install side by side and neither can break the other's update.

Rejected: one app that detects a television. The `leanback` feature can be
checked at runtime, but the launcher needs a different intent filter in the
manifest, so the manifest would carry both entries and the phone would download
the television's code and the other way round.

## The television shows the code, because it has no camera

Pairing needs one of the two devices to look at something, and a television set
top box has no camera. So the TV is the one that shows: a QR code with its address,
its port, a six-digit number and a one-time secret, and a line saying where in
Frigo to find the scanner.

The phone is the scanner. Settings, Link a TV, and the camera opens. It reads the
address and the secret out of the code and posts the server's address, the
username and the password to the television over the home network. The television
signs in to Frigate with them before it keeps anything, so a wrong password comes
back to the phone as a sentence.

Rejected: the phone showing the code. A television cannot read one, so it would
mean typing the credentials with a remote, which is the thing pairing exists to
avoid.

Rejected: a pairing held on Frigate. Frigate 0.18 has no endpoint that issues a
key for another device. Anything like it would mean storing a key in the server's
configuration that anyone with the address could use.

The six-digit number under the code is for saying which television is being
paired. The secret in the QR code is what the pairing server actually checks, and
it is good once. After the pairing is accepted the socket is closed, so nothing
is left listening in the room.

## The television keeps the password

Frigate's session is a JWT that lasts a day. There is no endpoint that makes
another one without a password, and `/api/auth` only lengthens a token that has
not expired. A television that kept only the token would show the pairing screen
every morning.

So the password is kept, in the app's own private storage, and the television
signs itself in again when a request comes back 401. Android's backup is off for
the app, as it is for the phone, so the file does not leave the box.

Rejected: pairing again each day. Finding the remote is already a step; finding
the phone and scanning a code every morning is the television app being a chore.

The password crosses the home network in a plain HTTP request to the television.
That is the same network the phone and the television already share, and the
message is accepted once, while the code is on the screen. Frigate itself may be
on HTTPS; that path is separate and unchanged.

## The big picture is go2rtc's video, the strip is MJPEG

The big picture asks for the camera's own H.264 (`/api/stream.mp4?src=<camera>`),
which is the stream the phone's live view plays: the whole picture, a fraction of
the data of a stream of stills, and about a second behind the clock.

The strip cannot afford that. Four or five cameras at full quality would be four
or five decoders and the network cost of a wall of televisions. It asks for
Frigate's MJPEG feed at 360p and two frames a second instead, which is enough to
see a person walk in and cheap enough that the strip costs less than the big
picture does.

Rejected: stills in the strip. A still a second is cheaper again, but a camera
that is live and obviously moving is what makes the strip worth glancing at.
Rejected: MJPEG for the big picture. Frigate's stills stream is one frame at a
time and costs about fifteen times what the camera's H.264 does for the same
picture.

## The strip is the sorted list with the chosen camera left out

A press moves a camera into the big picture and the camera it replaces goes back
into the strip. The strip is not a history of what was watched: it is the
cameras in the server's order, with the one you are watching removed. So a camera
returns to the place its name gives it, and the big picture is the only thing
that changes.

The focus is put back by position rather than by name. When a tile leaves the
list, Compose moves the focus to the first one, so the screen remembers which
place the press came from and asks for the tile that is there afterwards. Without
that, choosing the fourth camera and pressing Select lands the arrows back at the
top of the strip.

## The television asks the player whether the picture is up

The big picture is a view of its own over a still of the same camera, and the
still stands in until the video has a frame. The first version brought the view
out on Media3's first-frame callback. On the lounge box the picture was decoded
and playing, and the view stayed at nothing: the callback was not heard, or what
it set was lost, and the screen sat on a still saying Waiting for a picture.

So the view is shown because the player says so, asked four times a second: a
player that is ready, playing, and knows the picture's shape has a picture. Once
it is up it stays up, because a stream that rebuffers for a moment should not
blink back to the still and back again.

## A camera the television cannot play falls back to the feed

Not every camera sends H.264, and not every box decodes everything. If the
camera's own stream fails twice, the big picture asks Frigate's MJPEG feed for
720p at five frames a second instead: slower, but a moving picture, which is
more than a still passing for a live one.

The strip already plays that feed, so the fallback costs no new code on the
server side, and a camera whose own stream is refused is still one you can
watch. Two failures is the threshold because a stream that drops once is
usually a stream that came back; the reopen delay is three seconds.

## The full screen picture is the same picture, moved

Filling the screen could have been a second screen with its own player. That
would reopen the stream on every press, which shows as a second of black at the
moment you asked for the whole picture.

So there is one picture, at one place in the layout, and the screen around it
changes: the header, the name under it and the strip go, the padding goes to
nothing, and the box it is drawn in goes from a 16:9 tile to the whole screen.
The player is not told; it is only resized. The name moves onto the picture with
a scrim, and the Live pill stays where it was, because a full screen with no
word on it leaves you guessing which camera you are watching.

The picture is focusable, which is also how a mouse or an air remote works it.
Left from any camera in the strip finds it, and Select fills the screen; Select
again, or Back, gives the strip back. Up from the first camera in the strip is
Settings, which is the other thing the arrows have to reach.

## The Settings card keeps the arrows

While the card is up it is the only thing on the screen worth pressing, so an
arrow moves between its two answers and goes nowhere else. Any of the four
moves to the other answer, because there are only two; the card consumes the
press rather than letting focus walk out into cameras that are behind a scrim
and cannot be used. Back closes it.

Rejected: leaving the background focusable and letting the arrows find their
way back into the card. A press that lands on the strip behind the card looks
like the card ignoring you, and on a television there is no pointer to tell you
where the focus went.

The short lists inside it hold the arrows the same way, and for the same reason.
There is nothing beside a list, so left and right are taken rather than spent on
a focus search that ends behind the card; up and down walk the list and come round
at the ends. A row that is taken away when the list closes hands the arrows back
to the row that opened it, so a choice leaves you where you were rather than at
the top of the card.

## Alerts are a page, not a strip

The cameras screen is about now: one picture, and the rest of the cameras one
press away. An alerts strip along the side would take room from that picture for
something you look at occasionally, so alerts got a page of their own, reached
from the button beside Settings, with a dot when something has come in since the
page was last opened.

The page is the phone's Review cut down to the half a television wants: alerts
only, no day picker, no filters, no search. A remote is a poor keyboard, so the
only way in is the list. The list down the left is what has been flagged and not
watched; the right is the chosen one, large, with Frigate's own words under it.
Opening a clip marks it watched on the server, so the list is what is left to
see rather than a log, and the phone's list agrees.

Rejected: a filter row for cameras or days. It would be a row of chips to get
lost in with a remote, and the list is short by design: the last day, unwatched.

## The television fetches a clip before it plays

Frigate cuts a clip out of the recordings as it sends it. A player given that
directly can stall long enough to give up, which is why the phone fetches clips
whole first; the television does the same. The clip is kept in the television's
cache for a day, so a second look costs nothing, and the wait is drawn over the
alert's own picture rather than over black.

The clip counts as watched when it opens, not when it ends: the list is what is
left to see, and going back should find it shorter.

## A newcomer takes the picture for half a minute

The television switches the big picture to a camera that has just seen a person or
a car, and gives the screen back half a minute after the last thing it saw. It is
the one thing on the cameras page that happens without a press, so it has a
switch of its own in Settings and is easy to stop: a press on any camera takes the
choice back.

"Sees a person or a car" is Frigate's own alert reviews for those objects, not
every event. Frigate's zones already decide what is worth telling anyone about,
and a television that changed picture for every car in the street would be a
television you turn off. `person-verified` counts as a person: that is what
Frigate writes for a face it has named, and a list that only said `person` would
leave those visitors out.

The server is asked every eight seconds for reviews from the last few seconds.
Rejected: holding Frigate's message feed open for this. The feed is a whole
connection to keep alive on a small box that is already showing five cameras, and
a picture eight seconds later is not much later than now.

The arrows keep the place they had while the picture changes by itself, and the
camera that took over is not focused. A person pressing Select at that moment has
chosen for the room, so that ends the takeover rather than waiting out the half
minute.

## The television's settings are a list of rows

The card began as the pairing screen: the server, a sentence about it, and the two
things you could do. Sound and a default camera made it more than that, so it is a
list now: the server and its sentence at the top, then a row for each thing you
can change or do. A row carries its own switch, its value, or a chevron into a
short list, and the arrows wrap round the rows rather than stopping at an edge.

Rejected: a settings page of its own on the television. The camera screen is
behind the card, and a page would need its own way there and back; a card over the
picture is one press from both.

## The mute is in the corner, not on the picture

The picture is already a focusable thing, with Select for filling the screen. A
second control on it would be two focus targets in one place, and reaching the
small one with a D-pad is what a television is bad at. So the sound is a pill in
the corner beside Alerts, where the arrows already go, and the picture keeps one
action.

The mute belongs to the television and is remembered, so a box in a bedroom is
not loud again in the morning. It mutes the live picture rather than the app: a
clip you opened is something you asked for, and it carries its own sound.

## The default camera is the television's own

The phone has its own camera order and its own list, and neither travels to the
television: a television is a different place in the house. Default camera picks
the one the big picture opens on by Frigate's name. A camera that has since been
hidden or removed falls back to the first in the list, and so does a television
that has never picked one.

Rejected: opening on whatever the television was showing when it was last
switched off. A storm that left it on the door camera at midnight should not put
the street on the screen the next evening, and a default is worth only what it
keeps the same.

## The wall fits the cameras it has

A wall is for glancing at the whole house, so it is arranged from the count rather
than from a setting: the fewest columns that keep it near square. Three or four
cameras make a 2x2, six or nine make rows of three, and one camera on its own
fills the screen. A household does not buy a camera to round the grid off, and a
choice of "2 across or 3 across" would leave a hole in the wall on the evening it
is set and again on the evening a camera is added.

Rejected: two, three or four across as a setting. The empty slot is what a person
notices, and the count is the only thing that decides where it goes.

The wall keeps the strip's feed, 360p at two frames a second, rather than nine of
the big streams. The box is a small one, and a wall is watched the way a window is.

## Select on the wall fills the screen with that camera

Every camera is on the wall, so a press on a tile has to mean something else. It
fills the screen with that camera.

The first version opened it in the one-camera layout, picture and strip. That read
as a step sideways: the press asked for one camera and got the other three beside
it, and a strip is what the default layout has rather than something a wall leads
to. Back goes to the wall, on the tile that was pressed, so a wall is never more
than one press away from the camera you were watching.

Camera auto switch does nothing while the wall is up: the camera that saw someone
is already on the screen, and taking it over would shrink two others to make a
point. It carries on working once a camera has been opened from the wall.

## The doorbell is a door the television leaves open

Frigate has no idea a bell was pressed: it reports objects and sounds, and a
D235's button is not either of them. Home Assistant does know, from the Tapo
Cameras Control sensor it already makes for the camera. So the ring comes from
Home Assistant, and the television supplies one thing for it: a port.

The address carries a key made once and kept in the television's own settings,
which is quiet security rather than real security: it stops a neighbour's
automation on the same Wi-Fi, and it is read off the television's own screen by
the person who owns it. A password would need typing on a remote.

Rejected: a port picked fresh each start, the way the pairing code is. That is
right for a code good once, and wrong for an address pasted into an automation,
which would break every time the television was switched off.

Rejected: the television watching Home Assistant. It needs a token in the
television's settings, and a token typed on a remote is a worse afternoon than a
fixed address in a router. It is also a connection kept open in one direction for
days at a time, where a post is nothing until it happens.

## A bell is louder than the Camera auto switch

The bell fills the screen for the same half minute as a takeover, and it does not
ask the Camera auto switch first. That switch is about what Frigate notices on its
own; the doorbell automation was written on purpose, one press at a time, and is
already the household's answer to someone at the door.

It is the same half minute and the same return, so the two arrivals share the code
that puts the screen back. When the bell came in over a wall, the room gets the
wall back rather than a layout it did not ask for.

## A held alert was decided on a copy that predated the name

Frigate sends a review in several messages. A door_cam alert on 9 Nov arrived as
`new` with no name, then an `update` a second later with `sub_labels: ["Matt"]`,
then `end` with the name still on it, then `genai` two seconds after the end.

The hold only ever stored the message that started it. Every later message went
through the rule first, and a message naming someone on the list is exactly what the
rule turns down, so the update was dropped before it reached the hold. That left the
alert deciding on the name-less first copy, and it buzzed for a person the phone was
supposed to stay quiet about.

Now a review that is already held takes every later copy of itself whatever the rule
would make of that message, and the newest copy is what decides. Two of the handover
cases get simpler with the same change:

- An `end` carrying a name is the answer, so the alert is decided there rather than
  waiting for the sentence. Someone on the list is dropped at the end of the review,
  and anyone else buzzes then.
- Only an `end` with no name at all waits for the description, because that is the
  case where the sentence is the only place the name can turn up. That wait is
  fifteen seconds, and the sentence usually lands two seconds into it.

The settings are read when the buzz goes out rather than when the review arrived, so
ticking someone during a hold counts for the alert already waiting.
## Your settings, as a file you keep

Settings has a Backup group. **Save my settings** writes what this phone has chosen
to a file you pick with Android's own save screen, and **Restore from a file** puts
one back. The point of it is a new phone, or a reinstall.

What travels:

- The alerts switch, Only these objects, People to leave out, and the quiet hours.
- The camera list: which cameras are hidden here, what this phone calls them, their
  order.
- The layout, the colours, the language, live tiles, Show reviewed.
- Every camera's picture size.

What does not: the fingerprint lock, the welcome tour, the update answer, the
tokens, and the phone's copy of the server's settings. The lock has to be granted
on the new phone itself, the tour is about arriving, and the copy of the server's
settings is stale the moment it is written and is read again on the next launch.

Rejected: the sign-in in the file. A token saved today is stale by the time the
file is opened on a new phone, and a file that signs you in is a file you cannot
leave in a shared folder. The address is written as a label and never matched, so a
restore lands on whatever server you are signed in to, and a file from another
house says which address it came from rather than being refused.

The username is matched, and that is the one thing about the file that is checked.
Two people can share one phone, each with their own hidden cameras, their own names
for them and their own quiet hours. The file says who wrote it, so an admin's file
picked by someone else is turned down with a sentence rather than dropping one
person's choices onto another's account. A file that names nobody is one the app
cannot place, and is taken as yours. The name is compared without case, because a
sign-in that differs only in capitals is the same person.

The line under **Save my settings** is kept per account for the same reason: it is
about a file you made, and it should not be the other person's save read out to you.

Rejected: a merge. Replace is one answer every time, and a restore either gives you
the file's settings or asks you to pick again. Nothing is kept to undo it.

The groups are nullable so a file can leave one out, and this version always writes
all four. A group a file does not mention is left as it is, and keys it does not
know are ignored, so a file from a newer Frigo restores what this version
understands. A file that does not say `"app": "frigo"` is turned down rather than
half-read, because half of someone else's JSON in the settings is worse than none.

The hush from **Quiet for an hour** is left out of the file both ways. It is about
the next hour rather than about how the phone is set up, and a hush restored a week
later would mean nothing.

The restore re-reads the six account values by the same path the launch uses, so
the screens and the alert service move together rather than the app showing one
thing and holding another. The language is applied by the screen instead, because
it is Android's per-app language list rather than one of the app's stored keys, and
picking it redraws the app.

The file is plain JSON with the day in its name, so it can be opened and read on a
computer.

## The phone keeps the password too

Frigate's session is a JWT that lasts a day, and `/api/auth` lengthens a session
only when the token arrives as a cookie. The app sends a bearer token, so the
clock starts at the sign-in, stops a day later, and no amount of opening the app
moves it. Every day ended on the sign-in page.

The password is kept, as it is on the television, and the app signs in again with
it when a session has run out: at launch, on the first 401, and when the alert
service's socket is turned down, so alerts carry on overnight instead of stopping
until the app is next opened. The token is still what goes out on every request;
the password is only used to get another one.

It sits in DataStore beside the token, in the app's own storage, which no other
app can read. Backup is off in the manifest, and Settings, Backup does not write
it into the file, so it does not leave the phone that way either. It is not
encrypted on top of that, which is the same answer the television gives: the key
would have to live on the same phone, locked to the same app.

A password Frigate turns down is dropped along with the intent to keep it. It has
been changed on the server, and asking again at every launch would only be told
the same thing, while Frigate counts failed sign-ins. The sign-in page then says
the kept password was refused, rather than the vaguer line about an expired
session.

Stay signed in, under Settings, Servers, is the switch. Off deletes the password
and the intent, so a later sign-in by hand does not quietly put it back. On asks
for the password, because the phone cannot know one it never kept, and the
sign-in that checks it also starts a fresh day.

Rejected: sending the token as a cookie so Frigate lengthens it. It would work,
and needs no password on the phone, but it leans on a cookie name that
`auth.cookie_name` makes configurable and on a proxy that passes cookies through.
A session that stops being lengthened fails quietly, as a sign-in page the next
morning.

Rejected: a longer `auth.session_length` on the server. It is the one change that
needs no release, and docs say so for anyone who wants it, but it only makes the
walk to the sign-in page longer, and a token that leaks lives longer with it.

## The lens beside the name on the television

The television's header read FRIGO and nothing else. The app's icon is a lens, and the
banner is that lens with the name next to it, so the one screen you look at all evening
was the only place the mark was missing.

The mark is its own vector, written by `tools/make_art.ps1` along with the icons: the
ring, the glass and the six blades, at 26dp. That is the size of the name beside it
rather than a size the file is scaled down to, because a stroke scaled down with the
rest is what turns a small lens grey.

The ring and blades keep the brand cyan. The name keeps the theme's blue, so the mark
is the app and the name is the page it is on. Tinting the lens in the theme's blue was
the other way, and it lost the one colour the app is recognised by.

The opening in the glass is cut out of the fill rather than painted, so whatever is
behind the mark shows through. That is what lets the same file sit on the header and on
the pairing page without a plate around it.

Rejected: the banner's picture, cropped to the lens. It is a bitmap, so it would need a
size for every density and a lighter version for the pairing page, and it would be the
only photograph in an interface that is otherwise drawn.

## The television's loop keeps every stream open

A camera's stream takes a moment to put up a picture, and the still of that camera
stands in until it does. At three seconds a camera, a stream started fresh at each
change would spend most of its turn waiting, so the loop holds every camera's stream
open for as long as it runs. The picture that slides in is already playing, and the
one sliding out is still playing as it leaves.

The cost is bandwidth and decoders: four streams and four decoders at once, on a box
that may have hardware for two. What is left is the app's own fallback, which already
exists: a camera whose stream fails twice drops to the small JPEG feed, so a box that
cannot keep up shows a slower picture rather than a black one. The streams are opened
only while the loop runs and while the picture fills the screen, so the cost is paid
only by a television that has been asked to do it.

Rejected: one player moved from camera to camera. It is what the screen does with a
single picture today, and it is the cheapest thing to write, but at three seconds
every change would show a still and then a stream catching up.

The slide is a row of pictures moved sideways, with a copy of the last camera before
the first and a copy of the first after the last. Without the copies, going round the
end would sweep the row back across every camera in seven tenths of a second, which
reads as a fault rather than as a change. The two copies show a still rather than a
stream, since they are only in the frame while a slide passes them.

The three seconds is the still picture; the slide is added on top, so a camera is on
screen for about three and seven tenths. The alternative, counting the slide inside
the three, gives a rhythm that never varies but shortens the time the picture stands
still, which is what the eye is actually reading.

The rotation mark in the corner is the switch, and it is also the report: blue while
the picture moves, white while it holds. Every arrow press stops the loop, because a
press is the viewer taking over, and the mark is the way back on. That means the loop
turns itself off after a minute of flicking about, which is the cost of not having a
second kind of pause to explain.

Rejected: a pause that lasts while the screen is full. It reads better for one look,
but it is a second state that the row in Settings and the mark on the picture would
then have to agree about, and the two would drift.

The seventh row on the Settings card is one line, with no sentence under it, because
six rows were already as tall as the card could be. The list it opens says what the
loop does, which is where that sentence belongs once there is no room on the card for
it.

A camera whose stream will not play keeps its turn and shows Offline. Skipping it
would make the rhythm change at the one moment the viewer is trying to work out which
camera is out.

A person or a car still brings its camera up for half a minute, now in full screen as
well, and the loop carries on from that camera afterwards. The bell does the same. Both
were the reason the takeover exists, and a loop is no reason to stop answering them.

## A hidden camera is this television's own

The phone already has a list of cameras it leaves out, and it lives on the phone:
Frigate's own two switches for this, `ui.dashboard` and `ui.review`, need an admin
and change every phone and browser on the account. The television's list is its own
for the same reason, and for one more: a screen in a bedroom showing the street is
a different complaint from a phone showing it, and the two are set in different rooms.

So Settings has a **Cameras** row, under **Default camera**, with a switch on each
camera and a line above saying how many of the server's cameras this television
shows. A press on a switch takes the camera off the big picture, the strip, the
wall and the rotation. It stays in the alerts page, and the alert names it, because
an alert is something Frigate already decided was worth telling the house about,
and the page that answers it is not the page that hides things.

Hiding wins over the Camera auto switch. A camera turned off here never takes the
screen, however certain Frigate is that someone walked past it. That is what being
turned off means; a takeover that showed the camera anyway would make the switch a
decoration. The switch itself is untouched for the cameras that are shown.

The bell is the one that does not fall back. An address that names that camera
leaves the screen alone rather than ringing up the first camera instead, because
the automation named a picture and the house said no to it. An address that names
no camera still opens on the default camera, or the first one shown.

Every camera turned off is not a server with no cameras, and the page says so in
those words: the note names Settings, Cameras rather than reading as a server the
app cannot reach. Turning the last one off is allowed, because a television that
refused would be a switch that argues.

The list is kept by Frigate's name for a camera, so one the server renames comes
back into view rather than staying off for ever. A television that is paired again
forgets the list, the way the phone forgets its own on signing out: another server
or another account is a different set of cameras, and a name left behind would hide
whichever camera happened to share it.

Rejected: Frigate's `ui.dashboard` and `ui.review`. They need an admin, they change
every phone on the account, and they stop at the web page.

## The settings card is a page, so it scrolls

Eight rows and the server line are taller than a 1080p screen at the television's
type size, and the ninth row added next year would be off the glass without
anything on the screen saying so. The card now keeps the glass's height less a
margin and scrolls, with a bar down its right edge whenever the rows run past the
bottom: a faint track for the whole card and a solid thumb for the part that is
showing.

A television has no finger to flick, so the arrows are the scroll. A row only
brings the card up to meet itself when it is below the fold, which is why the card
opens on the first row rather than the last: a page that opens scrolled to its
bottom is a page whose title nobody sees.

Rejected: trimming the rows to fit. The list only grows from here, and a card that
has to be redesigned every time a row is added is a card that puts off the next row.

Rejected: a scrollbar that fades out. A person on a sofa looking for a setting does
not know the card scrolls until they have already missed the row they wanted.

## The auto switch follows Frigate's own object lists

The television used to keep a short list of its own: person and car, for every camera.
It could not be right. A house with one camera set to person and another set to person
and car has two answers, and a television that says car on all of them is telling the
person watching something the server will never send.

The list is read from the server now, one per camera, out of the same `/api/config`
answer the camera list already comes from. A camera that names its own alert labels
uses them, one that names none follows the list at the top of the settings, and one
whose alerts are off makes alerts for nothing, so it never takes the screen. Frigate
starts every server on person and car, and that is the list used when nothing is
named anywhere.

The cameras list in Settings says it back, camera by camera: Follows person, Follows
car, person, or Alerts are off on this camera. That is where the words under Camera
auto switch went: a single line could not name objects that differ per camera, so it
says followed objects, and the list below says which ones.

A face Frigate knows arrives as `person-verified` while the camera's list names the
object it is, `person`. Both count the same, the way the phone's own alert rules count
them.

Rejected: leaving person and car in the television and calling it a preference. It
is not a preference, it is a copy of one answer, and it goes stale the moment a camera
is set up differently.

## The floodlight belongs to Home Assistant

Frigate has no idea a camera has a floodlight. Its own switches go as far as recording,
snapshots, detection and birds eye, and there is nothing in its config for a lamp. The
lamp is real, though: a Tapo camera's floodlight is what makes the picture at night,
and turning it on from the phone is the thing you actually want at two in the morning.

Home Assistant already knows about it, because the Tapo Cameras Control integration
puts the floodlight in as light.<camera>_floodlight. So Frigo asks Home Assistant for
it, over its REST API: GET /api/states for the list of lights, GET /api/states/light.x
for whether one is on, and POST /api/services/light/turn_on and 	urn_off to change it.
A long-lived token is a bearer token, which is the same shape as the session Frigate
gives back, so the app asks a second box in the house the way it already asks the first.

The address and the token are asked for once, in Settings under Floodlights, and the
token is checked against /api/ before it is kept, so a wrong one is refused while you
are still looking at the field. The token is kept on the phone and nowhere else: it is
not sent to the server, and a settings file has no use for one because a backup goes on
another phone that would then hold a secret it never asked for.

The button sits in live view's top bar, left of the speaker, and it is one tap rather
than a menu. The speaker is the other control that is about the picture in front of you
rather than about where in the day you are, so the light sits beside it. It is tinted
the app's blue while the light is on, which is the whole of the state: no second icon,
no words under the picture. A camera with no light picked, and a phone with no Home
Assistant, get no button at all, because a button that can only say no is worse than no
button. Turning the phone on its side keeps the light beside the sound over the picture,
since a control that the turn of the phone hides is a control that looks broken.

Rejected: talking to the Tapo camera itself. That is the integration's job, it changes
with firmware, and it would mean a second set of camera credentials on the phone.

Rejected: a webhook in Home Assistant per camera. It is one secret less on the phone,
but a webhook only fires something: it cannot say whether the light is already on, so
the button could not be tinted and a second tap would have to guess.

The pick is kept with the phone's own list of cameras, beside what it calls each camera
and which ones it hides. It is the same kind of choice: this phone's, about this server,
and nothing the server or another phone is told about. What it stores is Home Assistant's
entity id, so renaming the light in Home Assistant keeps the pick working.

Nothing turns a light on by itself. Not an alert, not a review, not opening a camera. A
light that comes on when nobody asked is a light that starts an argument with the
neighbours, and the button is one tap away.

## The floodlight button reads the light, it does not remember it

The button started on the answer it got when the camera was opened, and turned over on
the tap, which is wrong the moment anybody else touches the lamp. A floodlight is the
most shared thing in the house: the Tapo app has a button for it, there is a wall switch,
and there is the other phone. Frigo showing a blue icon for a light that has been off for
an hour is worse than showing nothing, because it is a screen that lies about the house.

So the state is asked for again every five seconds while a camera is on screen. One state
read is a few hundred bytes against the video stream already running, and five seconds is
inside the time it takes to look back at the phone. The ask stops when the picture does:
the screen is the only place the button exists, and nothing here watches for a light in
the background.

A tap is still felt at once. The icon moves as the finger comes off, the call goes out,
and what the box says the light is doing afterwards is the answer that stays. Reads are
held back while that call is in flight, including one already on its way when the tap
lands, or the old state would flick back over the new one. Coming back to Frigo from
another app asks straight away, because the loop starts again when the screen does.

Rejected: subscribing to Home Assistant's WebSocket for state changes. It would be
instant and free of polling, but it is a second long-lived connection for the app to
hold and re-authenticate, with its own reconnection story, and its whole job here is a
tint on an icon that only exists while a camera is open.

Rejected: polling everywhere, so the tiles and the camera list agree too. Nothing else
shows whether a floodlight is on, so there is nothing to keep in step.
## Lights, not floodlights, and switches too

A floodlight was the first light Frigo knew about, so it is what the app called the
whole idea. Tapo Cameras Control makes one, and its entity id is
`light.<camera>_floodlight`, which is where the name came from. A house with a Reolink
camera has the same lamp in Home Assistant as a `switch` instead, and a lamp is a lamp:
the app says **Light** everywhere now, and offers both kinds in the same list.

The kind travels with the entity because the service call is named after it. Asking
Home Assistant for `light.turn_on` with a switch's entity id is a call the box turns
down, with a 400 that says little, and the lamp simply never comes on. So the action
path is built from the entity's own domain.

The Settings group is **Lights** rather than the camera row, which stays **Light**:
one is the house's box and its token, the other is this camera's lamp.

Two entities can share a name on the box, and two rows reading the same thing are no
list at all, so the kind is shown beside the name when that happens. It is not shown
otherwise, because `Door lamp (light)` reads like a database.

## A store listing is later work, and it costs the updater

Frigo is published as an APK on each GitHub release page, with the app updating itself.
A store listing would mean losing the self-updater and the install permission, because
the store builds and delivers the app instead. That is a later piece of work, and the
self-updater is what ships now.

## The oldest Frigate is 0.16

Frigo is written against 0.18. 0.16 is the first release with `/api/review`, which
Review and the alert feed both stand on, so it is the floor: below it there is no
Review page to open and nothing for the phone to buzz about that a browser would
call an alert.

The app asks a server what it can do once and keeps the answer. Each part added
after the floor is probed, and only a 404 means it isn't there, because a refusal
means the route exists. A version the server did give is compared part by part;
one it wouldn't give is not called old on a guess. A tab or a row for something
the server can't do is hidden, and Settings keeps one line saying why, rather than
an empty page or a screenful of "The server has no such endpoint".

## Trusting one certificate, per server

Frigate at home makes its own certificate, and both Android and iOS refuse one
from an authority they don't know. A browser lets you click through it; an app
can't, which leaves a stranger at a sign-in page that fails without saying why.

So the phone asks once, for that one address, and shows the certificate's
fingerprint first. Saying yes writes the fingerprint down and every request after
that is let through only while the server presents that same certificate. A
certificate that changes is refused rather than accepted quietly, and the sign-in
page offers the new one once. A server with a certificate a phone already trusts
never sees the question.

Rejected: a setting to trust any certificate. It is one switch away from being
left on, and the point is that one certificate was looked at.

Rejected: reading the certificate off the refused handshake. The chain isn't in
the exception, so it is asked for once more on purpose, and that is also the
certificate the dialog shows.

## A bare address tries one scheme, then the other

`192.168.0.99:5000` is what people type, and it was becoming `https://`, which a
Frigate at home doesn't answer. Now a private address is tried over http first and
a name out on the internet over https first, and the first one that answers
anything is kept. `/api/version` is the question, because it needs no sign-in and
an old server that lacks it still answers with a 404, which is an answer.

An address with a scheme in it is taken at its word: that is a choice, and trying
the other one could land on a different server.

## A server with sign-in turned off is a server with no account

Frigate with authentication disabled turns the login down and answers everything
else to anyone. The app asks `/api/config` without a token when the login is
refused, and if it answers it keeps the server with no username, no password and no
token. Every request after that sends no `Authorization` header, since a token the
server never issued is refused, and the Servers card says **No sign-in on this
server**. Stay signed in is not offered there: there is no session to keep.

## Detections buzz only when asked

A server built on detections never marks anything as an alert, so the phone stayed
silent and there was no switch to change it. **Buzz on detections too** is that
switch, and it is off until asked for: the server's alerts stay in charge of what
reaches you, which is where that decision belongs. With no camera alerting and the
switch off, the quiet notification names the switch rather than going silent.
