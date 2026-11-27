# Screen flow

 What each screen does is in
[HOW_THE_APP_WORKS.md](HOW_THE_APP_WORKS.md) (the screens table); the app's own words are in [GLOSSARY.md](GLOSSARY.md).
A route's text key is in `code style` (the routes are in `core/.../controller/core/Route.kt`).

One rule shapes every screen: show the fewest things at a time, so the learner does not need to
scroll for more. Details live one tap away, in a sheet or a page of their own. Since nothing scrolls, the
cards included: a card that is too short folds its extras into "More" and turns pages like swapping cards; the one
exception is the practice talk on "Your talk".

Since the living stage every screen is a card floating over one scene, the Clay shelf, with
Gallito standing on the card's top edge. The changes below move the cards: a pushed screen rises as a new card over the
one under it, and Back lowers it again (with no tab bar, nothing slides sideways). The shelf's top edge
always follows the shown card's top edge. Gallito walks or hops to the new card's perch in step with the cards (one Gallito for the whole app). With
the phone's "Remove animations" every change is at once.

## 1. First launch

```mermaid
flowchart LR
    start([App opens]) --> welcome["Welcome"]
    subgraph onboarding ["First launch: onboarding, one question a page"]
        welcome --> own["I speak"]
        own --> target["I am learning"]
        target --> goals["Goals"]
        goals --> role["Your role (optional)"]
    end
    role -->|"Finish"| today["Today<br/>today"]
    role -->|"Finish, and no model can run yet"| setup["Set up Gallito<br/>setup<br/>Models, Internet, Key, Downloads"]
    setup -->|"Done or Skip for now"| today
```

- The first launch runs once (`AppSettings.onboarded`). "Delete everything" in My data starts it again.
- "Add a language" (from Settings > Languages) uses the same pages from "I am learning", then Goals.
- A language is chosen from chips, never typed: English, Spanish or Chinese, the only languages of this version, for I speak, I am learning and the app language.
- The setup opens on top of Today, so leaving it, done or skipped, shows Today. It can be opened again from Today's main
  button ("Set up" while no model can run), Settings > How Gallito thinks, or a step that is not ready.
- A saved file that cannot be read shows the start problem page instead of any screen ("Close" or "Start fresh").

## 2. Today, the one root

There is no tab bar. Today is the bottom
of the back stack (`TABS` in `Route.kt` holds only it); every other screen is pushed on top of it and has a back button.
Over Today's sky, the Review key (the Review icon, a stack of cards with a check) sits at the top left and the Settings
key at the top right. Talk and the Diary's screens went the same day: Today's main button
and shortcuts reach the check-in, the practice, the new phrases and a place ("Add a place" while there is none), and
Review practises the kept phrases.

## 3. The daily loop

```mermaid
flowchart TD
    today["Today<br/>today"]
    today -->|"Review key"| review["Review<br/>review"]

    today -->|"main button: Daily check-in or Continue"| checkin["Check-in<br/>checkin:voice / type<br/>Tell, Focus, Your talk, Practice"]
    today -->|"main button or shortcut: Practice these"| practice["Practice<br/>practice:id"]
    today -->|"shortcut: New phrases"| phrases["New phrases<br/>phrases:id"]
    today -->|"shortcut: Review N phrases"| round["Review round<br/>reviewround"]
    today -->|"shortcut: At the gym"| place["Phrases at a place<br/>place:type"]
    today -->|"settings key"| settings["Settings<br/>settings"]

    today -->|"shortcut: Add a place (none yet)"| addplace(["Add a place<br/>the kind of place"])

    checkin -->|"Done: Practice now"| practice
    checkin -->|"Done: See your new phrases"| phrases
    phrases -->|"Start practice"| practice

    review -->|"Start"| round
    review -->|"a phrase"| sheet(["Phrase sheet<br/>Hear it, I used it, Delete"])
```

How the loop reads, in words:

1. **Today** leads to the daily check-in. Gallito's one line in a speech bubble is new each time
   Today shows: before the day's check-in it is always about the check-in, after it a greeting, a hint for the next
   step or a light line. The one main button is always the check-in: "Start check-in" (no check-in yet), "Continue
   check-in" (one is open), "Set up" (no model can run), "Check in again" (checked in). At most two small shortcuts:
   after the check-in its new phrases or practice, then a place ("At the gym"; "Add a place" while there is none), then
   the phrases due. The Review key at the top left opens Review. The week strip
   and the real-use goal are flat: they only show the week.
2. The **check-in** asks "What did you try to say and couldn't?", may ask a follow-up, then the learner confirms the
   situation (Focus) and the practice conversation (Your talk). The done page's one main button is "See your phrases":
   the **New phrases**, where "Start practice" keeps them and opens **Practice** (the Figma order). "Start over" sits at the top right of the pages where the learner decides.
   When no model can write, the problem page offers "While we wait": a joke and three ready phrases for the situation.
   The microphone is tap to start, tap to stop; Gallito leaves the screen and comes back close and big to listen.
3. **Practice** is a chat: Gallito plays the other person, the learner answers, Gallito's soft tip shows under each
   answer. **New phrases** keeps or skips each phrase; kept phrases go to **Review**.
4. **Review** starts a **Review round** over the due phrases; a tap on a kept phrase opens its sheet.
5. A notification ("Practice ready", the daily reminder) opens its screen directly.

### Back, and leaving a task

The card's back key (and the back gesture) goes one stage back, also through a task: the
check-in's done page opens the new phrases over itself, and they open the practice over themselves, so Back from the
practice shows the phrases' summary, then the done page. A screen under a pushed one is shown again with the page it
had open (a group of Settings or of Developer options). The terminate key at the top left of the sky ends the whole task
and shows Today, asking first when unsaved progress would be lost; a done page's "Back to Today" does the same with
nothing to ask.


## 4. Settings

Settings opens from the settings key at the top right of the screen, over the sky: on Today the key opens Settings itself. On every other screen but Settings'
own pages, the first launch and the setup, it opens the quick sheet over the screen (Look, "Text, motion and voice",
"Hear it slower", All settings). All settings is pushed over the task, so Back returns to it as it was; the list then
starts with the line "Back returns to your practice" (or check-in, phrases, review).

```mermaid
flowchart LR
    settings["Settings<br/>settings<br/>tiles of groups"] --> languages["Languages"]
    settings --> lists["Goals and roles"]
    settings --> models["How Gallito thinks"]
    settings --> prefs["Reminder and sound"]
    settings --> placeprofile["Place profile<br/>placeprofile"]
    settings --> mydata["My data<br/>mydata"]
    settings -.->|"debug builds"| developer["Developer options<br/>developer<br/>a list of groups"]
    languages --> addlanguage["Add a language<br/>addlanguage"]
    models --> setup["Set up Gallito<br/>setup"]
    placeprofile --> mydata
```

Settings shows its groups as tiles, two to a row, each with a line of what is set. The first
five groups open on the Settings screen itself (back returns to the tiles); the others are screens of their own. How
Gallito thinks and Languages are tiles too, one level deeper. Languages: App language, I speak and I am learning (each
opens its own page; back returns to its tiles) and Add a language (its own screen). How Gallito thinks: Writer (a tap
opens the list of writers), Each step, Online keys, Model files and Use the internet (each opens its own page; back
returns to its tiles) and Set up Gallito (the setup). Look: the five themes as one-line tiles, Match the phone and
Highlight key words, with Gallito above the card carrying two of the app's keys in the theme shown.
My data has the same tiles: "What Localingo may use" (the
switches), "Saved on this phone" and "Export my data", each on a page of its own, with "Delete everything" on its first
page. Developer options is a list of four groups the same way (sample learner, prompts, simulate, model attempts).

## Where Gallito guides

On every step of the three tasks Gallito shows the step's main key when the learner makes no
progress: 4 s the first time on a step, 10 s afterwards, at once after a second tap on something that does nothing. He
peeks out from behind the key, and with still no progress lifts it twice (details in [DESIGN.md](DESIGN.md)).

| Screen | When | He goes to |
|---|---|---|
| Today | no check-in today, none open, a model ready (4 s after each time Today opens) | the main button, "Start check-in" |
| Check-in | the question, the focus, the talk, the done page wait for the learner | the microphone or Send, the yes, "See your phrases" |
| New phrases, Practice | phrases wait; the learner's turn; the end | "Start practice", Send, "Back to Today" |
| Phrases at a place | the choices, the overview, a phrase, the end | the choices, "Practice these", "Keep it", "Done" |
| Review | phrases are due | Start |
