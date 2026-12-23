# mytv design brief

Audience: non-technical people watching on a TV box with a remote. The app must be
beginner friendly, modern and polished. Layout familiar from IPTV Smarters, but with
our own clean design, colours and logo (no copied branding).

## Home (dashboard)
- Three big tiles across the screen: Live TV, Movies, Series. Icon + gradient each.
- Row of smaller buttons under them: TV Guide, Catch Up, Favourites, Search, Settings.
- Top bar: mytv logo, date and time, account name, "expires on" date.
- Under the tiles: "Continue watching" row and "Recently added" row with posters.
- Small "updated hh:mm" label and a refresh button.

## Live TV
- Three columns: categories (left), channels (middle: logo, number, name, what's on
  now), small preview player with now/next (right).
- OK on the preview -> full screen.
- Full screen: up/down changes channel, OK shows the channel info bar, left opens the
  channel list over the video.

## Movies
- Categories left (All, Recently added, Favourites, then provider categories), poster
  grid right.
- Details: big backdrop, poster, title, year, rating, length, plot, cast; big buttons
  Play / Resume, Trailer, Add to favourites.

## Series
- Same layout as Movies.
- Details: backdrop, plot, rating, season tabs, episode list (picture, name, length,
  watched tick). Big buttons: Play next episode / Resume, Add to favourites.
- New episodes must show up straight away (fresh data every time a series opens).

## TV guide
- Grid: channels down the left, times across the top, current programme highlighted.

## Look and feel
- Dark theme, one accent colour, big readable text from the sofa, rounded cards,
  smooth animations.
- Focused item is obvious: grows slightly, gets a glow or border.
- Loading placeholders instead of blank screens; friendly empty screens
  ("No favourites yet. Hold OK on any show to add it").

## Plain words only
- No tech words on screen: "TV guide" not EPG, "your provider login" not Xtream
  codes, "server address" not URL.
- Errors in plain language with one clear button: "Can't connect. Check the internet
  and try again." [Try again]

## Easy first setup
- Short welcome screen the first time the app opens.
- Login: big fields with an example under each.
- Fix typing mistakes automatically: extra spaces, missing http://, missing port,
  capital letters in the server address.
- After login go straight to Home. Never ask for the login again unless it stops
  working.

## Easy to use
- Up, down, left, right, OK and Back only.
- Small hints where useful: "Press OK to play", "Hold OK to add to favourites".
- Back always goes to the previous screen; Back on Home asks "Exit mytv?".

## Process
- Show screenshots of each screen (emulator or box) before moving to the next step,
  so the design can be checked.
