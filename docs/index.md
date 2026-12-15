---
layout: default
title: Darts Scorer
---

# Darts Scorer

**Scores a darts visit from a photo of the board, so you don't have to tally the darts by hand.** The photos never leave your own phones: a mounted camera, a spare phone on a stand by the board, sends its photo only to your phone, over your Wi-Fi and encrypted, and you can choose to share one from version 1.0
(below). Finding the board and the darts runs on the device, offline. Free, no ads, no account.

Darts Scorer is still being built, and is not on Google Play yet.

## What it does

- **Scores a visit from one photo.** Take a photo of the board after your throws, or choose one
  already on your phone, and the app finds the darts, marks each one on the photo and adds up the
  score.
- **Lets you fix what it gets wrong.** A dart it is not sure of is marked *Check*: drag it to where
  it really is, or set it on the keypad. Add a dart it missed, or remove one it should not have
  found. If it finds no board at all, enter the score yourself.
- **Takes the photo from a mounted camera, if you have a spare phone.** Set up a spare Android
  phone running this app on a stand beside the board, and pair it with your phone once: it scans a
  QR code shown on your phone, or you paste that code into it. After a visit, tap on your phone; the
  mounted camera takes the photo and sends it to your phone, which scores it. The photo goes only
  between your two phones, encrypted, over your Wi-Fi or your phone's hotspot, never to a server.
- **Lets a second phone do the work, if you have one.** Leave it by the board on a charger as a
  hub, and the phone you hold becomes its remote: the hub reads every photo, from the remote or
  from your mounted cameras, and keeps the history of your visits, while the remote takes the
  photos and shows the result. If the hub cannot be reached, the remote reads the photo itself.
  Pair them once, like a mounted camera.
  Both phones need to be on the same network.
- **Shows your last visit on a second screen.** Turn on the Scoreboard in Settings, and a screen
  connected to your phone or your hub by an HDMI cable or wireless display shows your last visit
  large, its darts drawn on a board, never the photo. On a hub it shows every visit the hub reads,
  with your corrections from the remote. Not every phone can connect one.

## What it does not do

Darts Scorer reads a regulation steel-tip board. It is not built for soft-tip or electronic boards.

It reads one photo per visit, so a dart hidden behind another can be misread. Combining photos
taken from several sides, with the app asking for another angle only when it needs one, comes later.

It is new and still gets darts wrong, so check each dart before you trust the total. It scores one
visit at a time and does not keep a game score, such as 501.

## Your photos stay on your phone by default

Today there is no backend to send anything to. The photos are processed on your phone and are not
uploaded anywhere, and from version 1.0 one leaves only if you choose to share it (below). The
details are in the **[Privacy Policy](privacy-policy.md)**.

## Coming in version 1.0: help the model learn, if you want to

The model that finds the darts gets better with more real photos of real boards, from more angles
and in more kinds of light. Version 1.0 will let you **choose** to send a photo, with the score you
corrected, to help train it.

It is entirely optional. It will be off unless you turn it on, it will ask before each photo, and
the app will score your darts exactly the same whether you share or not. The privacy policy will
say what is sent, where it goes and how to have it deleted before the feature reaches anyone. The
app does not do this yet. For questions or wishes, write to darts-scorer.support@maksforge.com.

## Support

**darts-scorer.support@maksforge.com** — an ordinary mailbox that a person reads.

## The source

Built in the open at **[maks-sredniawa/darts-scorer](https://github.com/maks-sredniawa/darts-scorer)**.
