---
layout: default
title: Privacy Policy
---

# Privacy Policy

_Last updated: 10 December 2026_

Darts Scorer is an Android app that scores a darts visit from a photo of the board. This policy
describes what the app does with the information you give it. It is short because the app does
very little.

## The app collects nothing

Darts Scorer has no account, no sign-in, and no server. **It never connects to a server**, and
nothing you give it is sent to the developer or to anyone else. The only connections it makes are
the ones described under *The mounted camera* and *The hub and the remote* below: between your own
phones, on your own network, and only if you set them up.

Everything it keeps is stored **only in the app's private storage on your own phones**, and is
readable only by the app. If you choose a phone to keep your visits on, that phone, the hub, is one
of your own phones on your own network, not a server on the internet.

There is no analytics, no crash reporting, no advertising, and no third-party SDK that phones home.
The Google Play Billing library, which handles tips, carries usage logging of its own, and it has no
way to send it: the app leaves out the part of the library that would send the log.

## What the app keeps

- **On a single phone, nothing past the next visit.** The photo of a visit and its result stay until
  the next visit's photo arrives, then they are deleted. The app keeps no history, only its
  settings, such as the theme and the language.
- **On a hub, your visits, and their photos for 30 days.** See *The hub and the remote* below.

## What the app can access, and why

- **The photos of the board you take or choose**, and, once you set them up, the photos your mounted
  cameras take. Finding the board and the darts in them runs on your own phones, offline. The photos
  are never uploaded to a server or sent to anyone.
- **The camera.** On your own phone, to open your camera app when you tap *Take a Photo*: once an app
  can use the camera at all, Android requires the permission for that too. The app asks the first
  time; if you say no, you can still choose a photo already on your phone. On a phone you set up as a
  mounted camera, to show what it is aimed at, read the pairing code from your own phone, and take
  the photo when you ask for it from your own phone. Nothing the camera sees is stored on that phone.
  On a phone you set up as a remote, to scan the hub's pairing code when you tap *Scan the code*; if
  you say no, you can paste the code instead.
- **The local network.** Only to find your mounted cameras, your hub or your remote on your Wi-Fi
  and exchange photos and visits with them, never to reach the internet.
- **Google Play billing.** Lets the app ask the Google Play app for the price of a tip and open its
  payment sheet. It gives the app nothing about you.

## The mounted camera

Darts Scorer lets you mount a spare Android phone beside the board and run the app on it as a
**mounted camera**, up to three of them for your phone or for your hub. After a visit you tap
on the phone you hold; the mounted camera takes the photo and sends it to your phone, or to your hub
if you set one up, which scores it as it scores any other photo. This is what happens:

- **The photo goes only from the mounted camera to your own phone or your hub**, over your Wi-Fi, or
  over a phone's own hotspot. It is never sent to a server, to the developer, or to anyone else.
- **It travels encrypted, readable only by the two phones.** You pair them once: the mounted camera
  scans a QR code shown on your phone or your hub, or you paste its code into the mounted camera.
  From then on each phone talks only to the other, and a phone you have not paired can neither ask
  your mounted camera for a photo nor read one.
- **The mounted camera keeps nothing.** It sends the photo and forgets it, and stores no copy. The
  phone that receives the photo keeps it as it keeps any other photo it reads (*What the app keeps*).
- **What pairing remembers stays on each phone**: each phone's own key, which only it can use, and
  which phones it is paired with. None of it is part of Android's backup. Unpairing on either phone
  ends the pairing.
- **If you never set up a mounted camera, none of this happens.** The one change you will notice is
  the camera permission the first time you tap *Take a Photo* (above).

## The hub and the remote

Darts Scorer lets you share the work between two of your own phones. The **hub** stays by the board
on a charger, reads every photo and keeps your visits. The **remote** is the phone you hold: it takes
the photos, shows the result, takes your corrections and shows your history, which it reads from the
hub. This is what happens:

- **The hub is one of your own phones, on your own network.** It is not a server on the internet,
  and nothing it keeps is sent to the developer or to anyone else.
- **What goes between the two phones, and only between them**: a photo you take or choose on the
  remote goes to the hub to be read; the hub sends back the result and a copy of the photo to show;
  the records of your visits (the score, the darts, the date and time, your corrections, which camera
  took the photo) go between them as you play and when you open your history, with a photo from the
  history when you open one. If the remote cannot reach the hub, it reads the photo itself, and sends
  that visit with its photo to the hub when the hub is back.
- **It all travels encrypted, readable only by the two phones**, over your Wi-Fi, or over a phone's
  own hotspot. You pair them once: the remote scans a QR code shown on the hub, or you paste its code
  into the remote. A hub has one remote. A phone you have not paired can neither control your hub nor
  read anything from it.
- **What the hub keeps**: every visit, with its score, its darts, your corrections, the date and
  time, which camera took its photos and which version of the app read it, until you delete it; and
  the visit's photos for **30 days**, after which their files are deleted and the visit stays. The
  photos are stored without their location or other metadata, in the app's private storage.
- **What the remote keeps**: the visit on its screen, until the next one, as a single phone does;
  and a visit it read while the hub could not be reached, only until the hub has it.
- **What pairing remembers** stays on each phone and is not part of Android's backup, as for a
  mounted camera. Unpairing on either phone ends the pairing.
- **If you never set up a hub, none of this happens**: a single phone keeps nothing past the next
  visit, as before. If your version of the app has no *Hub and remote* row in Settings, it cannot do
  any of this yet.

## The Scoreboard on a second screen

If you turn on the Scoreboard, your last visit's score and darts are drawn on a second screen
connected to your phone; the photo is never shown there. Over a wireless display, your phone's own
system sends that picture to the screen; the app sends nothing. While the Scoreboard is off, what a
connected screen shows is the system's.

## The things that happen outside the app

These are done by the operating system or by Google, not by Darts Scorer, but they are the honest
answer to "where could my data be":

1. **Android's automatic backup.** If it is enabled on your phone, Android backs up the app's
   settings, such as the theme and the language, and, on a hub, the records of your visits (the
   scores, the darts, the dates), to your own Google Drive, in a space that does not count against
   your storage quota and that Google states apps cannot read, and copies them to a new phone when
   you move to one. A remote holding a visit for its hub backs that record up the same way. **Your
   photos are never part of it**, and neither is any pairing: a hub restored to a new phone has your
   visits, with a placeholder where each photo was. You can turn this off in your phone's settings.
2. **Google Play.** Installing and updating an app is a transaction between your phone and Google,
   with its own privacy policy. About installs, the developer of this app receives aggregate,
   anonymous statistics — install counts, crash rates, country-level breakdowns — and no information
   about individuals.

   **A tip, if you leave one, is paid to Google Play.** The app asks the Play app on your phone for
   the prices and opens Play's own payment sheet; your payment details go to Google and never to the
   app. Tips unlock nothing, so the app keeps no record of one. The developer receives the payment
   and Google's order reports, which show for each tip the product, the price, your country, state
   and postcode, and the model of your phone — and your city, in the few countries where the developer
   rather than Google is the seller — but not your name or payment details. The developer uses them
   only for accounting.

## Children

The app is not directed at children and collects nothing from anyone.

## Deleting your data

- **A visit**: open it in the history and tap *Delete Visit*. It is deleted from the hub with its
  photos.
- **Every photo**: on the hub, *Delete all Photos* in Settings deletes every photo it keeps; your
  visits and their scores stay.
- **Everything**: uninstalling the app removes everything it stored on that phone, a hub's visits and
  photos and any pairing included.

The only other copy is Android's backup of the app's settings and, from a hub, of your visits (and,
from a remote, of any visit still waiting for its hub), in your Google account, if backup is on;
turn backup off in your phone's settings, or delete the backup under Backups in Google Drive, to
remove it.

## Changes

If this policy changes, the date at the top changes with it, and the history of this file is public
in the repository.

## Contact

**darts-scorer.support@maksforge.com**
