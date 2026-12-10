# Translator brief

Hand this to whoever translates the app — including yourself with a machine translator, which is a
legitimate first pass and never a last one.

**Sections 1 and 2 are this app's own.** Everything from section 3 on is craft that
transfers between apps unchanged, and is the reason this file is worth having rather than a one-line
"please translate `strings.xml`".

Translate from **English only**, never from another translation: every interpretation the first
translator made gets compounded, silently.

## 1. What the app is, in one paragraph

A darts player stands at the Board between throws, one hand free, and photographs it with the Darts
still in. The app reads the Photo on the phone, finds each Dart and adds up the Visit's Score; the
player looks at the result, corrects any Dart it got wrong, and throws again. The copy is read in
seconds, at arm's length, often by someone who has never used the app. **The app reads; the player
judges.** Every sentence about a Score is written so that the player stays the one who decides it is
right.

## 2. The rules that outrank fluency

1. **The app never says a Score is right.** It reads and it marks; the player checks. *The app still
   gets some wrong* stays exactly that plain: not *may occasionally*, not *rarely*, not *in some
   cases*. It protects the player who trusts a total the app misread, which today is most Visits
   (`docs/phase-W.md` R3, R6). Softening it is the one change that makes a translation dangerous.
2. **Check is an instruction to the player and a mark on a Dart, never a claim that the app checked
   anything.** *Check each Dart* tells the player to look; *Check* on a chip says the app was unsure
   of that Dart. A form that reads as *checked* or *verified* says the opposite. Wherever a sentence
   names the chip's word, it uses `visit_chip_check`'s exact text (`TranslationTest`'s `quotedPairs`).
3. **Steel-tip and soft-tip are the board types' names, never *tip* alone, which is the payment**
   (`CONTEXT.md`, *Words we deliberately avoid*). The Photo advice (`visit_how_to`, `visit_advice_*`)
   is advice, and never takes the payment's word either.

## 3. Register

Decide it once and write it down, because it is the thing a translator most needs told and most
often guesses.

- **Who the app addresses, and how formally.** Many languages force a choice English does not: `du`
  or `Sie`, `ty` or `Pan/Pani`, `tu` or `vous`. Pick one and hold it across every string.
- **Whether the app speaks as "we" or is invisible.** "We couldn't save that" and "That couldn't be
  saved" are different products.
- **Sentence case or title case** in buttons and headings. English tolerates both; most languages do
  not use title case at all, so a translated title-cased heading reads as a mistake.

## 4. Do not translate

Three kinds of string, marked `translatable="false"` in `strings.xml` so lint and the gate leave
them alone. If you find yourself wanting to translate one, that is worth a conversation rather than
an edit.

- **The app's own name.**
- **Language names in the switcher.** They are **endonyms** — each language named *in its own
  language*, in every locale — so someone who has landed in a language they cannot read can find
  their way out by a name they recognise. `settings_language_english` reads "English" in every file.
- **Brand names, and anything with a legal identity.** A product name that is the same in every
  market stays the same; translating it invents a different product.

### Things that look untranslatable and are not

- **Unit symbols.** SI symbols look invariant and are not: spacing, the decimal separator, and
  sometimes the symbol itself change by locale. Keep them in resources.
- **Numbers inside sentences.** Grouping and decimal separators are locale-specific. Never build a
  number into a string by hand.
- **Dates and times.** Format them through the platform, never by concatenating a resource.
- **Sample and debug data.** Not resources at all — they live in `src/debug/` and never ship.

## 5. Vocabulary

Keep a table here of **every English word that appears more than once**, with the target word for
each context. This is the single highest-value section of the file.

The trap it exists for: **one English word is often several target words.** English *Normal* covers
six different nouns in six different genders; a translator working string-by-string will produce a
different form each time, all of them defensible, and the app will look sloppy in a way no test
catches. Likewise *Name*: a person's given name and an organisation's name are different words in
most languages.

| English | Resource ids | Why they differ | Example |
| --- | --- | --- | --- |
| **Hub** (the phone by the Board that reads and keeps the Visits, `CONTEXT.md`) | phase H's role strings, from its checkpoint B | Polish **baza**, one word in every context, declined as a noun: *baza*, *bazy*, *bazie*, *bazę*, *bazą*. Not *hub*, an English loanword that Polish declines as *hubu*, *hubie*, and that reads as jargon beside *tarcza* and *pilot*; not *serwer*, which the privacy policy says the app has none of (`phase-H.md` D1); not *stacja*, which reads as a charging dock. *Base* is barred in English because it is vague beside *Board*; *baza* and *tarcza* are not confused | *Użyj tego telefonu jako bazy*; *Nie znaleziono bazy* |
| **Remote** (the phone the player holds, which controls the Hub) | phase H's role strings, from its checkpoint B | Polish **pilot**, as a TV's remote, one word in every context, declined as a device, so its accusative is *pilot*: *pilot*, *pilota*, *pilotowi*, *pilotem*, *pilocie*. The owner's own word for the role (`phase-H.md` D1). Never *zdalny*: *remote camera* is barred for the Mounted camera, so *zdalny aparat* is too | *Użyj tego telefonu jako pilota*; *Usunąć parowanie pilota?* |
| **Board** (the regulation steel-tip dartboard) | every `visit_*` string, `keypad_*` | Polish **tarcza**, in every context, declined: *tarcza*, *tarczy*, *tarczę*, *tarczą*. Never *dartboard* calqued, never *cel* | *Zmieść w kadrze całą tarczę* |
| **Dart** (one dart stuck in the Board) | every `visit_*` string, `keypad_title_*` | Polish **rzutka**, declined: *rzutka*, *rzutki*, *rzutkę*, *rzutek*. Never *lotka*, which is the flight, nor *strzałka* | *Sprawdź na zdjęciu każdą rzutkę* |
| **Visit** (a player's turn of usually three Darts, and its total) | `tab_visit`, `visit_empty_*`, `visit_score_label`, `visit_next` | Polish **podejście**, declined: *podejście*, *podejścia*, *podejściu*. Never *tura* or *runda* | *Policz podejście*; *Wynik podejścia* |
| **Photo** (one picture of the Board after a Visit) | every `visit_*` string that names it | Polish **zdjęcie**, declined: *zdjęcie*, *zdjęcia*, *zdjęciu*. Never *fotka* or *obraz* | *Jak zrobić zdjęcie* |
| **Sample Photo** (the bundled Photo a new player can try the app on) | `visit_try_sample`, `visit_sample_label` | Polish **przykładowe zdjęcie**, declined with its host: *Przykładowe zdjęcie* as the label, *na przykładowym zdjęciu* in the button. Never *demo* or *próbka* | *Wypróbuj na przykładowym zdjęciu* |
| **Check** (the mark on an unsure Dart, and the instruction to look) | `visit_chip_check`, `visit_check_dart`, `visit_how_to_check`, `visit_check_each` | Polish **Sprawdź**, an imperative, quoted by name where a sentence names the chip: *oznaczonych „Sprawdź”*. Never *sprawdzone* or *zweryfikowane* (§2, rule 2) | *Sprawdź rzutkę 2* |
| **Scoreboard** (the last Visit drawn large on a Second screen, `CONTEXT.md`) | `scoreboard_*` | Polish **tablica wyników**, declined on *tablica*: *tablica wyników*, *tablicy wyników*, *tablicę wyników*; feminine where a word agrees with it alone (*Wyłączona*, *Gotowa na podejście*). Never *scoreboard*, *tryb TV* or *duży ekran*, barred in English too | *Pokaż tablicę wyników*; *Tablica wyników na drugim ekranie* |
| **Second screen** (a screen connected to the phone, which Android offers the app) | `scoreboard_section`, `scoreboard_status_*`, `scoreboard_connected`, `scoreboard_disconnected` | Polish **drugi ekran**, declined: *drugi ekran*, *drugiego ekranu*, *drugim ekranie*. Never *telewizor*, *monitor* or *wyświetlacz*, and never *przesyłanie* for connecting one, which is Android's word for Cast. The help text's *wireless display* is the system's feature, *wyświetlanie bezprzewodowe*, and *screen mirroring* is *kopia lustrzana ekranu* | *Nie podłączono drugiego ekranu* |
| **Send**, **Sent Photo** (a Photo the player chose to send to help train the model, `CONTEXT.md`) | phase S's strings, from its checkpoint D | Polish **wysłać**, the verb Help and feedback already uses (*Nic nie zostanie wysłane, dopóki nie dotkniesz „Wyślij”*): *Wyślij*, *wysłane zdjęcie*, *Wysyłanie…*. Never *udostępnij*, which is Android's share sheet; never *prześlij* or *przekaż*, which read as *upload* and *donate*, both barred in English (ADR-0011) | *Wysłać to zdjęcie?*; *Wysłane przez ciebie zdjęcia* |
| **Help train the model** (the Settings row and the consent's title) and **Send for training** | phase S's strings, from its checkpoint D | Polish **trenować** for what the player helps do, and *uczyć się* only where the model is the subject (*model uczy się na prawdziwych zdjęciach*). Never *ulepszyć aplikację*: *Improve the app* is a wording `phase-S.md` D14 turned down | *Pomóż trenować model*; *Wyślij do trenowania* |
| **the terms** (what the player agrees to before sending anything) | phase S's consent strings, from its checkpoint D | Polish **warunki**, as `licences_open_terms`' *Otwórz warunki* already says of a licence. Never *regulamin*, which is *terms of service*, barred in English | *Przeczytaj warunki ponownie* |

Words that genuinely *are* one word everywhere — *Settings*, *Close*, *Edit*, *Delete* — belong in
the same table with a note saying so, otherwise someone will vary them for variety.

## 6. Traps

### 6.1 A substituted fragment has to fit its sentence

English composes freely because it barely inflects. `"in the last %1$s"` with `"30 days"` works;
the same substitution in an inflecting language needs the fragment in the right case, and the case
depends on the host sentence.

**Pre-inflect the fragment for its host, and say in a comment which host it belongs to.** If one
fragment is used by two hosts that need different cases, it needs to become two resources — that is a
code change, and it is cheaper to find now than after the translation.

### 6.2 The app knows nobody's gender

Not the user's, not the subject's, not any third party's. English hides this behind *they* and *you*.
Most other languages do not, and a translator forced to choose will pick one, producing copy that is
wrong for half the users and reads as an apology to the rest.

**Every string with a human doing something in it needs checking**, and the fix is usually to rewrite
the *English* into a form that does not need a gender — a noun phrase instead of a verb with a
subject. That is a change to the base language, made once, rather than a workaround in eight files.

### 6.3 Names the app cannot touch

Anything the user typed — a name, a label, a note — is substituted verbatim into a sentence. It
cannot be inflected, so the sentence has to be built so that it does not need to be. Watch for
possessives and for any preposition that would govern a case.

### 6.4 Plurals

**A count-dependent string is a `<plurals>`, never string concatenation, and never `if (n == 1)`.**

Which categories a language uses is **CLDR's** decision, not the translator's. English has `one` and
`other`; Polish has `one`, `few`, `many` and `other`; Arabic has six. Supplying only the English pair
in a language that needs four is a silently wrong app — `TranslationTest` fails the build on it,
which is the whole reason that test exists.

`%d` is not always the right placeholder either: some categories in some languages read better
without the number, and `quantity="one"` in Polish means *exactly* one, not "the singular".

### 6.5 Format arguments

- **Positional (`%1$s`), never bare (`%s`), whenever there is more than one.** Word order changes; a
  translator must be able to reorder the arguments, and bare placeholders make that impossible.
- **The same arguments must appear in every locale.** A missing one crashes at format time, on a
  screen you did not test in that language. `TranslationTest` checks this continuously.
- **A literal `%` must be escaped as `%%`.**

## 7. What happens to your draft

1. It goes into `res/values-<tag>/strings.xml`, or — while it is still a draft — into
   `translations/<tag>/` one directory up, which is staged and reported but **never shipped**.
2. `TranslationTest` checks it mechanically: format arguments, plural categories, orphans,
   untranslatable resources, array lengths. This runs on every build.
3. `scripts/translation-gate.py` checks it is *complete*, and that nothing has gone **stale** — the
   English changed and the translation did not. A stale translation is invisible to every other
   check: it parses, it carries its arguments, and it says something the app no longer means.
4. The language is offered to users only when its tag is added to `res/xml/locales_config.xml` and
   `AppLanguage`. Until then it exists and reaches nobody, which is the correct state for a draft.

## 8. What a language ships on

**An audit against §2, a look at it on a phone, and a route back — a native speaker's read-through
when you can get one, but not as the gate.** The first app built from this template promised a
native read-through per language and shipped nine languages; seven reviewers never materialised, and
the promise had one outcome — mechanically green drafts sitting unshipped while they rotted against
every English string added after them. A read-through was doing two jobs. *Fluency* needs a native
speaker; the rules that outrank fluency (§2) are a bounded checklist answerable from this brief and
the string. So the second half is the gate, and the first half gets a channel after shipping.

Before a language goes into `locales_config.xml`:

- **Every string that §2 governs is read against §2**, in that language. Nothing softened, sharpened
  or promised beyond what the app can know.
- **The §5 table is checked for consistency**, because a term translated two ways is the failure that
  makes an app look sloppy in a way no test catches.
- **Every string that names another — a button, a section header — uses that string's exact word.**
  Both halves read fluently on their own, so only the pairing is wrong. Once a pairing is found, add it
  to `quotedPairs` in `TranslationTest`, which holds it in every locale from then on.
- **It is compiled, installed and looked at.** A staged draft has never met `aapt2`: clipped labels and
  lint's plural warnings are invisible until it does, and neither needs a native speaker to see.

After it ships, a way to report a bad string is how fluency findings arrive, as ordinary bug
reports. **That route is already wired**: *Settings → Language → Something read wrong?* opens a mail
tagged `#language` with the resolved locale already in it (`ui/support/SupportHandoff.kt`), which is
the one fact such a report cannot do without and the one nobody should have to type. It sits beside
the picker rather than on the Support screen because that is where somebody is standing the moment a
translation reads wrong. **What a report must not do is talk
the app back across §2**: the reporter has the fluency, and this file has the reasoning.

If this is not your policy, replace this section *and* say so in ADR-0004 — `translation-gate.py`
cites it as the thing no script stands in for.
