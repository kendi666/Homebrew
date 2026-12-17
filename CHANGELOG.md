# Changelog

All notable changes to BrewMaster are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- **Mahlkönig X64 SD** — in Ez Brew, the journal's grinder chips and Grind Convert, read as number.click (6.2 = number 6, click 2; 5 clicks per number). Fitted to five readings from two online converters (4.0 ≈ 500 µm, 5.3 ≈ 650, 6.2 ≈ 713 = K-Ultra 7.5, 6.4 ≈ 759, 10.2 ≈ 1059), all within 9 µm, on the same C40 bridge (759 µm ≈ C40 25). Typed settings like "6.2" are read the same way, and grind moves are given in clicks.
- **Mahlkönig X54** — in the Ez Brew grinder list, the journal's grinder chips and Grind Convert (dial 1–35). Calibrated from two brew anchors against the Comandante: 20 ≈ C40 25 (V60) and 30 ≈ C40 35 (French press), so pour-over lands around 17–25. Grind moves are given as 2–3 on the dial.
- **AI model in Settings** — pick the OpenAI model (gpt-4o-mini by default, or gpt-4o, gpt-4.1-mini, gpt-4.1, or any name typed) and Test it with your key. The request adapts to the model: reasoning models get max_completion_tokens and low reasoning effort instead of temperature, seed and max_tokens, and a rejected parameter is retried without it.
- **Ez Brew starts from the journal** — step 2 shows what the journal knows about these beans: the balanced (reference) brew, or the last brew and its taste. The AI is told the reference and up to three earlier brews, and starts from the reference unless the dripper, style, water, dose, taste target or a picked method differ; the recipe step can also repeat the reference as it was ("My reference brew"), with its grind converted to the grinder chosen now.
- **Roaster's notes as the target** — after a brew (and in the journal's result dialog) the roaster's tasting notes are chips to tick off; the journal keeps "Notes tasted: … Missed: …", the AI aims the next change at the missed notes (lost brights = over-extraction, lost sweetness = under-extraction, faint notes = strength), and the Ez Brew recipe is asked to bring those notes through.
- **Dose in Ez Brew** — − / + in half grams with 12/15/18/20 g presets, remembered between brews; the AI is told it, a dose outside the dripper's design range is flagged (SD1R 9–15 g, B75 12–15 g, Vector 10–18 g), ratios are shown for that dose, and the brew screen opens with it.
- **Ez Brew: prefer another method** — the recipe step lists every method the dripper and brew style can run (with each one's usual ratio). Pick one and the AI refits the grind, ratio and temperature to that method's pour pattern and ratio, and says in "why" what it changed; the card shows the differences against the AI's own pick in the grinder's unit. "AI's pick" goes back to the free choice. The on-device recipe uses the picked method's own grind and ratio.
- **Ez Brew brew style** — after the dripper, pick Percolation or Immersion / hybrid (only the styles that dripper can do; the Timemore Vector does both with its immersion base, the Hario Switch both, the Clever immersion only). The AI then chooses a method of that style only, and the on-device recipe does the same.
- **Brew water** — Settings → My gear has the usual water (Amidis, Cleo, Nestlé Pure Life, Aqua, Le Minerale, Pristine, filtered tap, or a ppm you measured), with the cheat sheet's ppm figures. Ez Brew starts from it and can change it per brew; the AI is told its minerals against the SCA 75–250 ppm range (very soft water tastes flat, very hard water mutes acidity), the on-device recipe nudges temperature by 1 °C for very soft or very hard water, and the water is saved in the journal (database v12), shown in dial-in changes and given to next-brew advice.
- **Calibrate by taste, like a calibration card** — next-brew advice no longer needs a refractometer: a taste note is enough (TDS and cup are now optional in the journal result, taken together). When a TDS reading is there, it is binding: extraction outside 18–22 % must be fixed with grind or temperature in the direction the numbers say, strength outside 1.15–1.45 % with ratio; the taste only picks between options that go the same way, or decides inside the target box. An OpenAI answer that goes against the reading is replaced by the measured rule, and each advice says what it was based on (measured TDS/EXT, or taste). The AI and the on-device rules read the cup the card's way: under-extracted (sour, sharp, thin) → finer, hotter or a shorter ratio; over-extracted (bitter, dry) → coarser, cooler or a longer ratio; weak or strong → ratio; bitter and sour together → fix the pour; balanced → keep. Grind and temperature move extraction, ratio moves intensity, one change at a time. The journal result has the same taste choices as the after-brew screen.
- **Balanced / just right** — a new after-brew choice (kept out of Troubleshoot). It keeps the recipe, and the latest balanced brew of a bean is marked as its reference recipe.
- **Dial-in by bean** — the journal can show one bean's brews; each card says what changed since the last brew of those beans (grind, temperature, ratio, dose, method, dripper) and how the cup moved (rating, extraction, time), and warns when more than one thing changed.
- **My gear · drippers** — Settings lists common drippers by shape (conical: Hario V60, Timemore Crystal Eye, Timemore Vector × Matt Winton, Origami, Cafec Flower, Kono Meimon, Hario Mugen, Chemex, Suji SD1R; flat-bottom: Kalita Wave, Orea, April, Fellow Stagg X, Timemore B75; wedge: Kalita 101/102, Melitta; with a valve: Hario Switch, Clever) plus an "Other" for each shape, so nothing is typed. Tick the ones you own.
- **Ez Brew dripper** — step 3 picks the dripper (from My gear, last one remembered). Only methods it can brew are offered to the AI (Switch recipes need a valve; a Clever only steeps), its shape and flow shape the grind, and it goes to the brew screen and the journal (database v11). The journal result can correct it, and next-brew advice is told the dripper.
- **Ez Brew water temperature** — "AI decides" or "I set it" with − / +. A roaster's temperature read from the bag (or typed) starts it at that value, and the recipe is built around it. The label scan also keeps any brewing recipe the roaster prints, and the AI is told it.
- **Real kettle temperature** — the after-brew screen has − / + for the temperature you actually used, starting from the recipe's, and the journal saves that instead of the middle of the recipe's range. It can still be corrected in the journal's result dialog.
- **Ez Brew, more precise** — six steps: bean photo (optional), the bag, roast + brew + taste target, grinder, recipe, ready.
  - **The bag**: scan the label (roaster, name, origin, process, variety, roast, tasting notes, roast date; copied, not guessed, and editable) or pick a saved bean. The process is matched to the app's presets (Anaerobic Natural, Infused, …). The photo and the bag are shown side by side when they disagree on the roast.
  - **Taste target**: Sweeter, Clean, Balanced, or Brighter / sour. It shapes the recipe and sets the brew screen's profile.
  - **One recipe call**: OpenAI returns the grind as Comandante C40 clicks, the method, temperature, ratio, why it fits these beans, and a pouring tip. With no key or a failed call, the on-device recipe uses the roast map, the process preset and the taste target, and the screen says why.
  - **Same grind on every grinder**: the Comandante number is converted with Grind Convert's bridge (K-Ultra, ZP6, C3, Guerrero; K-Pro on the K-Ultra scale), the brew screen's burr-travel model (X-Ultra, Encore, K6, MHW-3) or Timemore's own chart (Sculptor 078: dial 0–18 in half marks, about 50 µm per number). Switching grinders is instant and asks nothing.
  - **Ready to Brew** saves the beans to the bean list and opens the brew screen with the bean, process, taste profile, exact ratio, temperature and grind, so the journal's next-brew advice can follow the same beans.
- **Brew result and next-brew advice** — a journal entry takes the refractometer TDS and the weighed cup, and shows extraction (TDS × cup ÷ dose) with a verdict against 18–22 % extraction and 1.15–1.45 % strength. Grinder, setting, time, kettle temperature and taste can be corrected there (a grinder off the dial wheel, like Sculptor 078, is typed in). Next brew advice asks OpenAI for exactly one change (grind, ratio, temperature or pour) with why and what to expect, using up to three earlier entries of the same beans. With no key or a failed call, an on-device rule gives the change and the card says why (database v10).
- **Ez Brew** — photo, manual or espresso, then a grinder picked from a list (including Guerrero GR 64 Pro and Timemore Sculptor 078). A failed call shows the OpenAI status and message and does not keep the previous grinder's number. Then method and temperature. A light roast recommends manual. The grind is in that grinder's own dial, clicks or steps. Ready to Brew opens the brew screen with those choices still editable. An OpenAI key (sk-) sends the photo to OpenAI's vision chat API. A Cursor key (crsr_) cannot, and the screen says so. Any failed call shows the provider status and message, then the on-device roast map. No key is shipped in the app.
- **Edit a saved recipe** — My Recipes opens the saved cup, and Edit loads it back onto the brew screen. Update revises that recipe instead of saving another copy.
- **Ready countdown** — a new brew shows Be Ready and counts 3, 2, 1 with a beep before the clock starts. Those seconds are not part of the recipe.
- **Save to journal from the coach** — rate the cup 1–5 after Drawdown done and it goes to the journal with the bean, technique, grind, temperature, taste note, grinder dial, and the actual brew time.
- **Journal dial and time** — journal entries show the grinder and dial used and the brew time (database v9).
- **Step sound** — a speaker button on the timer turns a short beep on or off for each step and for the target time. The choice is remembered. Off by default.
- **Pour timeline** — the brew timer paints a block only while water is going in.
  Gaps are waits and drawdown, with a playhead on the current second.
- **George Peng 2025** — Brewers Cup recipe at 1:14, 96°C, medium-fine. On 15 g /
  210 g: bloom 30 g in 6s, wait 24s, circle-pour to 120 g in 10s, wait 30s,
  Melodrip the rest at 80°C, wait 25s. Finish 2:15. Other doses keep 30/90/90.
- **Selene** — card recipe at 1:19, 91–92°C, medium. On 10 g / 190 g: bloom 30 g
  for 1 minute, pour to 110 g and wait until the bed dries, then 40 g + 40 g the
  same way. Finish 3:30–3:45. Other doses keep that 30/80/40/40 split.
- **Ryan Wibawa** — double immersion on a Switch, 15 g / 220 g, medium. Closed
  bloom 100 g at 86°C, open 5 s, closed pour to 220 g at 92°C in 20 s, open
  through 2:00. Other doses keep 100/120. Valve-open steps are orange on the
  pour timeline; pours stay blue.
- **Devil's Recipe** — Kasuya's improved Switch version, 20 g / 300 g. Closed
  bloom 50 g at 92°C, open pours to 200 g, closed pour to 300 g at 70°C, open
  through 3:30. The last pour step says 70°C. Comandante start is 28 clicks.
- **Comandante C40 in Grind Convert** — 30 per click on the bridge, so 28 clicks
  is 840 and lands near K-Ultra 7.9. That number is the converter unit, not a
  measured particle size.
- **Micron to dial** — Grind Convert can start from a bridge micron and show the
  dial for a chosen grinder, as well as grinder to grinder.
- **ZP6 Special** — lined up with its factory chart (pour-over about 4.0–4.6,
  French press about 5.0–6.0) on the same bridge as K-Ultra 8.5 and 9.5. The
  22 µm burr step is not used.
- **Brew water** — the cheat sheet shows the SCAA 2009 TDS target (150 ppm,
  acceptable 75–250). Amidis 0 ppm and Cleo under 10 ppm are factory claims.
  Nestlé Pure Life, Aqua, and Le Minerale have no single published TDS, so the
  card lists the published readings instead of a match score.

### Changed
- **Ez Brew recipe prompt** — rebuilt as facts, hard rules and a decision order (fixed values → journal reference → roaster's clue → process preset and roast class → method → taste target → coffee character → roaster's notes), with anchors the model was missing: Comandante clicks per grind band, the app's baseline temperature per roast class, and each method's usual ratio, grind and finishing time, plus a consistency rule tying grind to that time on the dripper at the dose. The taste target is capped at ±1–2 °C, ±1–3 clicks, ±0.5–1 ratio point. "Why" must name the facts behind each number.
- **Name** — the app is called Homebrew (launcher, notification, dashboard, share text). The package id stays `com.brewmaster`.
- **Share** — a shared recipe is plain text. The `brewmaster://` link is gone.
- **Target profiles** — More Acidity now grinds one step coarser and brews 1°C cooler with a bit more water. It used to grind finer and hotter, which pulls more and mutes acidity. More Body grinds one step finer with a stronger ratio at the same temperature, instead of coarser and cooler.
- **Dashboard order** — Hot/Ice sits right after coffee weight and ratio, since it changes the water amounts.
- **Grind chip moves the dial** — picking a grind size, bean, or profile sets the dial wheel to the middle of that size on the selected grinder instead of clearing it.
- **C40 wheel** — goes to 36 clicks so Medium-Coarse to Extra-Coarse can be picked.
- **K-Ultra dial category** — the number under the filter wheel follows the dial
  bands (7.3 Medium-Fine, 8.5 Medium, 8.6 Medium-Coarse). Burr-gap clicks no
  longer mark a V60 dial as Extra-Coarse.
- **Hario Switch Hybrid** — short sweet immersion: bloom 3× dose, valve closed
  until 1:20 at ~7.3× dose (110 g on 15 g, same as half the kettle at 1:14.5),
  then two open pours. Default 1:14.5, 93°C, medium-fine, finish 2:40. At 1:17
  and 1:18 the extra water goes into the open pours and drawdown gains 10s per
  ratio point above 15 (3:00 and 3:10).
- **App icon** — launcher uses the Homebrew dripper + carafe mark (paper
  background, wordmark kept inside the adaptive-icon safe zone).
- **Brew timer redesign** — ring now shows progress of the current step while the
  centre keeps counting total time up; footer points to the next step
  (`next: Pour 2 at 1:15`). Headline `ADD 100 g → 150 g` with the step
  instruction, a Poured / Target / Rate row (target g/s from the recipe), and
  the phase bar labels each pour with its cumulative grams. Controls are two
  wide Pause / Next step buttons with Prev step · Reset as text actions.

### Fixed
- **Brew Timer below the status bar** — the top bar (Back, method, time, sound) no longer sits under the phone's clock and battery, and the controls stay above the gesture bar.
- **DONE and "How was the cup?" block the timer behind them** — a tap on the dark area no longer presses "Next step" underneath, and TalkBack reads the overlay only.
- **Notification permission is asked before the countdown**, not while the first pour is running. Without it the screen keeps the clock as before.
- **Time limit overlay in English** — "TIME LIMIT / LIFT THE DRIPPER NOW", laid out like DONE; the notification says "Time limit! Lift the dripper now".
- **Ez Brew opens each step at the top** — the scroll position no longer carries over, so the dose chips (3/6) and the method name (5/6) are not cut off.
- **One chip style** — Ez Brew, Settings and Add Bean chips are lime when chosen, like the grind chips, instead of Material purple.
- **Dashboard numbers** — water and ice read in whole grams (250 g, not 250.1 g); a single temperature reads 92°C, not 92–92°C (also in Ez Brew, recipes and suggestions). Temperature has its own row with 48 dp − and + buttons.
- **Nothing hidden behind buttons** — the dashboard scrolls clear of SAVE / START BREWING and the gesture bar; the Cheat Sheet's water ppm and the journal's last card clear the + button.
- **Cheat Sheet** — the grind column breaks at the hyphen (Medium- / Coarse) instead of mid-word, and the Temp column says °C. The bean picker reads "Choose beans" instead of "Pilih Jenis Kopi".
- **Co-ferment processes** — "Honey Wine Yeast + Strawberry" matched the Honey preset (90–91 °C); yeast, wine, koji and lacto now mean the Infused preset (87–90 °C, brew cooler, pour gently).
- **Picked method keeps its grind** — switching the Ez Brew recipe to another method tells the AI that method's usual grind (Kasuya 4:6 is coarse, about 31 Comandante clicks), so the refit is not a token 0.3 dial; the free choice lists each method's usual grind too.
- **Advice basis** — when TDS and extraction are inside the target box the card says "inside target; taste decides" instead of "leads".
- **Dial-in** — a method change is shown as a new baseline instead of a warning about too many changes.
- **Coach speaks the grinder's units** — "grind finer (1–2 clicks)" now reads in the grinder used: 0.5–1 on the dial for the Sculptor 078, 0.2–0.3 for a K-Ultra, 2–3 clicks for a C40.
- **Longer ratios** — Ez Brew accepts ratios up to 1:20 (dark roasts), where 1:18 was the limit and the AI's longer ratios were thrown away.
- **Roaster's clue is a hint, not a rule** — the bag's temperature no longer switches Ez Brew to a fixed temperature. The roaster's temperature and ratio (new field, read from the label too: "1:16" or "15 g : 240 ml") go to the AI as a clue it follows when it fits and overrides with a reason in "why"; a temperature you set yourself still wins. The free-text "roaster's recipe" is gone. The on-device recipe starts from the roaster's clue. The roast date is picked from a calendar.
- **Blend process preset** — "Washed; Natural; Hybrid Anaerobic Natural" matched the Washed preset (93–95 °C) because the label reading's pick came first. The process text now decides first, so a fermented part wins (Anaerobic Natural), and the label reading is told the same.
- **Ez Brew method no longer follows the dripper's name** — with the Timemore Vector × Matt Winton the AI picked the Winton 5 Pour every time, matching the collaborator's name rather than the beans or taste target. The AI is now told the dripper by shape and flow only ("Timemore Crystal Eye Vector"), is told a designer's name is never a reason to pick a method, and explains its method choice in "why".
- **Dial wheel no longer overwrites Ez Brew** — the brew screen's dial wheel reported its old resting position when the screen opened, after Ez Brew had set the grind, which replaced the Ez Brew grinder (a Sculptor 078 grind was saved as K-Ultra 8.0) and the dial. The wheel now follows a dial set from outside and only reports a dial after it is actually moved.
- **Journal result: grinder from the list** — the grinder is picked from the same list as Ez Brew (other grinders can still be typed), the grinder's scale is shown under the setting, and the next-brew advice is told that scale so a grind change lands on the grinder's own marks.
- **Journal result: cup weight check** — a cup close to the water poured is flagged (the bed keeps about 2 g per g of coffee), with the estimate one tap away, since it made extraction read high (240 g of water as the cup read 22.3 % instead of about 19.7 %).
- **Sculptor 078 in dial numbers** — Ez Brew and Grind Convert use Timemore's 078 chart (dial 0 ≈ 370 µm, 18 ≈ 1270 µm, half marks), so the 078 gets a dial setting instead of "steps", which the grinder does not have.
- **Ez Brew grind stays put** — the grind no longer changes when you switch grinders and come back (Sculptor 078 went 20 → 18 steps): it is worked out once and converted. OpenAI is called with temperature 0 and a fixed seed so the same question gives the same answer.
- **Ez Brew grinder off the wheel reaches the journal** — a Sculptor 078 or Guerrero grind from Ez Brew is kept on the brew screen (shown above the grinder list and in the brew bar) and saved to the journal, instead of the wheel's grinder and dial. Using the grind chips, grinder list, or moving the dial replaces it.
- **OpenAI retry** — a read timeout is not retried, so a slow reply is not sent (and billed) twice.
- **On-device grind advice** — dial grinders (K-Ultra 8.2) are told to move 0.2–0.3 on the dial; click and step grinders 2–3 clicks.
- **Database schema** — Room schema 10 is exported with the brew-result columns, so the v9→v10 migration can be checked.
- **Ez Brew grind reaches the brew screen** — the OpenAI grind is asked for in the brew-screen wheel's own unit and range (ZP6 in clicks, K-Pro and K-Ultra as a dial number), commas and words around the number are ignored, and a reply off by ten (85 clicks for an 8.5 dial) is moved onto the wheel. A number outside the grinder's range is rejected and the on-device suggestion is shown with the reason. Before, ZP6 and K-Pro answers were silently replaced on the brew screen.
- **Ez Brew grind category** — Ready to Brew sets the grind size from the dial the advice gave, so the calculation and the dial agree.
- **Ez Brew roast is read once** — the photo is sent once to read the roast; the grind request sends that roast (or the one the person picked) as text, so step 3 cannot contradict step 2 and the photo is not paid for twice. The roast can be changed on step 2 even when the photo was read.
- **Ez Brew late replies** — going back, changing the photo, the roast, or Manual/Espresso cancels the request in flight, so an old reply no longer lands as advice for new choices. The wizard survives a rotation.
- **Ez Brew espresso** — espresso gives an espresso grind and temperature instead of a pour-over method with an espresso grind, and ends on its own summary because the brew screen runs manual methods only.
- **Ez Brew grinders off the wheel** — Sculptor 078 and Guerrero numbers are no longer put on another grinder's dial wheel.
- **Ez Brew OpenAI call** — asks for a JSON object (`response_format`), low-detail image, `temperature` 0.2 and `max_tokens`. A refusal, an empty reply, or a reply cut short is reported as such instead of "Could not reach OpenAI". One retry on 429 (not on quota) and 5xx.
- **API key backups** — the key moves to its own preferences file, left out of cloud backup and device transfer.
- **Recipe card temperature** — the temperature reads on the same line as the other facts, wrapping to the next line when it does not fit, instead of a vertical stack of letters.
- **Brew temperature** — the preview temperature has − and + and that exact range is what gets brewed and saved. Changing technique, bean, or profile picks a new suggestion.
- **Drawdown time limit** — every method now stops at its scheduled end, including the drawdown step, and shows "Time limit! silakan angkat dripper segera". The clock no longer runs five extra minutes.
- **Recipe grinder** — the grinder chosen on the brew screen is stored with the recipe and shown with the grind size and dial. Notes stay free text.
- **Brew timer** — rotating the phone, dark mode, font scale, or split-screen no longer restarts the brew. System back stops the foreground timer. Pause, reset, next, and previous update the same clock as the notification, using elapsed realtime. The screen stays on during a brew. Android 13+ asks for notification permission; if it is denied the on-screen timer still runs. The timer can run past the target, and Drawdown done records the actual time.
- **Post-brew coach** — a brew with no taste selected no longer defaults to "stale beans or water that's too cool". Fast and slow notes use the time Drawdown done recorded.
- **Stale results** — clearing coffee weight, or entering 0, clears the brew numbers so Start cannot use the previous cup. An invalid grind-convert dial or micron clears the previous conversion.
- **Custom technique** — "12,5" is 12.5%, not a silent 20%. An invalid duration is rejected instead of becoming 30 seconds. Steps that do not add up to about 100% water, or an empty step list, hide Start and say why.
- **Grind category** — C40 28 clicks and K-Ultra 7.9 both read Medium-Fine. K-Ultra Coarse is labeled 9.2–9.5, matching its band. The convert slope is unchanged.
- **Timer after drawdown** — Drawdown done stops the foreground service, so no paused notification is left behind. Prev or Reset after drawdown starts a paused clock again.
- **Timer without the screen** — the service gets the full step schedule. The notification step name and the step vibration keep working when Android closes the screen in the background.
- **Target reached** — one vibration when the clock passes the recipe time, since the stop alert now waits for Drawdown done.
- **Forgotten timer** — the clock pauses itself 5 minutes after the target if Drawdown done is never tapped, and the screen is allowed to sleep.
- **Process death** — the brew and its clock are saved with the screen. After Android kills the app, the timer comes back at the right time instead of an empty screen. The clock uses elapsed realtime, so time spent killed is counted.
- **Double taps** — a second tap on START or Back while the screen is leaving is ignored. START no longer opens two timers, and Back no longer lands on a blank screen.
- **C40 setting labels** — labels follow the dial bands (Medium-Fine 24–28 clicks, Medium 29–30). Picking Medium-Fine no longer suggests 20 clicks, which the band calls Fine.
- **Saved recipes** — a recipe keeps its grinder, target profile, and custom steps (database v8). Loading matches the bean by name instead of the first bean with the same process, so the roast offset and temperature are the saved ones. A dial from an older recipe is only kept if that dial exists on the current grinder, so C40 28 is not put on a K-Ultra.
- **Grind Convert limits** — a dial past a grinder's range is marked "finest it goes" or "coarsest it goes" in red instead of a plain number (350 µm on ZP6 was shown as 0.0). A typed source dial past its range says which dial was used. Switching the source grinder keeps the same grind instead of jumping to the middle dial.
- **Ratio field** — technique ratios show as 14.67, not 14.666666666666666.
- **Recipe list order** — newest first.
- **Sample beans** — added once when the database is created, so they stay gone after you delete them.
- **Timer service restart** — the service no longer restarts on its own after the app is killed (`START_NOT_STICKY`).
- **One language** — the stop alert, the bean section, and the cheat sheet notes are in English like the rest of the app. The stop alert says "Remove the dripper" for every method and uses grams, not ml.
- **Contrast** — muted text is #8E8E8E (4.5:1 or better on every dark surface) instead of #666666.
- **Pour timeline** — a phase was painted as pouring for its whole clock, so Kasuya
  showed 45s of water. The clock marks stay. The blue block is only the pour
  (bloom ~5 g/s, a normal pulse ~8 g/s, a rapid pulse ~10 g/s) and the rest of
  the phase is a Wait step. Continuous pours stay solid: Hoffmann's two main
  pours, Rao's single pour, the osmotic stream, the single-cup main pour, and
  Peng's Melodrip.
- **B3** Room no longer falls back to wiping the DB. Added 1/2/3→4 table-create
  migrations (history starts at v4) and `exportSchema` so later upgrades can be
  validated. `fallbackToDestructiveMigration()` removed.
- **B2** `GrindSize.fromStored()` — a bad/unknown grind string in recipes,
  process presets, or brew logs maps to Medium instead of crashing the Flow.
- **B1** ICE mode caps ice so hot water stays ≥ 8× dose (bloom + remaining pour,
  including Bypass concentrate). Pour amounts no longer go negative; the stored
  ice weight is the capped value.
- **B7** Timer step-transition events are emitted *after* `_uiState.update`, not
  inside the updater lambda (avoids duplicate haptic / skip events).

## [1.3.0] - 2026-08-26

### Added
- **Grind Convert** — convert a dial from any listed grinder to the others via
  one estimated-particle micron bridge (FM 120).
- Calibrated: **FM 120**, **1Zpresso K-Ultra**, **Guerrero GR64 / 64 Pro**,
  **Timemore Sculptor** (`M = 75×FM + 50`; Sculptor `= 0.5×FM + 2`;
  K-Ultra `= M/100 − 0.5`; Guerrero `= (M − 150)/11`).
- Fitted onto the same µm: **Timemore C3**, **C5 / C5 Pro**, **1Zpresso JX-S / JX**.
- Dashboard quick action **Grind Convert**.

## [1.2.0] - 2026-07-15

### Added
- **Smart brew suggestions** — enter your filter dial / clicks plus process and
  target profile; the app ranks the best-matching techniques with a temperature
  window and a highlighted **BEST** pick.
- **Filter dial ruler** — birthday/height-picker style wheel limited to the pour-over
  range (e.g. K-Ultra / K-Pro **6.5–10.0**; finer espresso/moka settings are hidden).
- **Bypass technique** — brew a concentrate (~1:11) then dilute with hot water in
  the server for a strong but smoother cup.
- **Neo Kasuya 10** and **Matt Winton 5 Pour** technique engines on the dashboard.
- **Extra-Coarse grind size** for pulse / Kasuya-style recipes.
- **Post-brew coach** — after the timer finishes, pick a taste symptom (or use
  brew-time hints) and get one primary fix at a time (grind first).
- **Sticky brew CTA** — persistent bottom bar with a one-line summary
  (dose · ratio · temp · dial · ICE) plus **SAVE** / **START BREWING**.
- **Timer prev / next** — skip forward or restart / go back a step if you miss a
  pour, plus keep pause and reset.
- Recipes can store **grinder dial** and **manual water temp** (min/max), shown on
  save dialog, recipe cards, and share links.

### Changed
- **Ice default** uses ~40% of total brew water (Japanese iced / flash-chill style)
  when ice weight is left blank.
- **Process presets** refreshed (Honey, Anaerobic, Wet Hulled, Dark/Robusta-style
  temps and grinds); selecting a bean applies process grind + ratio.
- Grinder catalog expanded with clearer K-Ultra vs K-Pro/K-Max/K-Plus click maps
  and filter dial ranges.
- Database upgraded to **v7** (recipe `grinder_setting`, `temp_min`, `temp_max`).
- Build toolchain bumped to **AGP 8.13** / **Gradle 8.13**.

## [1.1.0] - 2026-06-05

### Added
- **Coffee process "Infused"** — for co-fermented / infused lots. Brews cooler
  (≈87–90 °C) with a medium grind, slightly higher ratio (1:16.5) and longer rest
  (25 days) to preserve the intense added aromatics.
- **v60 "Hybrid Immersion" technique** (Hario Switch / Clever style) with a
  dedicated engine: bloom and steep with the valve closed (immersion), then open
  the valve to percolate the remaining water for a clean finish. Adds two new
  brew step actions: *Immerse* and *Release*.
- **Roast-level temperature** — the selected bean's roast level now shifts the
  brew temperature: lighter roasts brew hotter, darker roasts cooler.
- **Grinder profiles** — pick your grinder (Comandante C40, 1Zpresso JX-Pro,
  Timemore C3, Baratza Encore, Kingrinder K6) on the dashboard to get an
  approximate click/step setting for the recommended grind size.
- **Troubleshooting wizard** — a taste-based guide: choose a symptom (too sour,
  bitter, weak, astringent, flat, uneven, slow/fast drawdown…) and get a diagnosis
  plus ordered, one-variable-at-a-time fixes.
- **Brew Journal** — log brews manually (bean, technique, grind, dose, ratio,
  iced, 1–5 star rating and tasting notes), with a brews-count / average-rating
  summary. Backed by a new local `brew_logs` table.
- **Share recipes** — send any saved recipe as a `brewmaster://` deep link through
  the Android share sheet; opening a link pre-fills it on the dashboard for saving.

### Changed
- **My Recipes** cards now show friendly technique and process names instead of
  raw ids (e.g. "Hybrid Immersion" and "Infused" rather than `hybrid_immersion`
  and `Process #8`).
- Database upgraded to **v6** with stepped, non-destructive migrations (4→5→6).
  Existing saved recipes are preserved across the upgrade.

### Fixed
- **My Recipes** — deleting a recipe now asks for confirmation first, so a stray
  swipe can no longer permanently delete a recipe by accident.

## [1.0.0] - 2025-05

### Added
- Initial release: V60 brew calculator with techniques (Hoffmann, Kasuya 4:6,
  Scott Rao, Osmotic Flow, Single Cup, Custom), hot/ice modes, target profiles,
  coffee process presets, foreground brew timer with step alerts, cheat sheet,
  and personal recipe storage.

[1.2.0]: https://github.com/kendi666/Homebrew/releases/tag/v1.2.0
[1.1.0]: https://github.com/kendi666/Homebrew/releases/tag/v1.1.0
[1.0.0]: https://github.com/kendi666/Homebrew/releases/tag/v1.0.0
