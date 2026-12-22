# Men lam

DebtFlow's look: a shared meal seen from above, on hand-painted blue and white porcelain (Bát Tràng). Group debts start at a table, so the ledger is that table.

## Idea

- **The tray is the ledger.** A porcelain tray carries one bowl per person. It turns under the finger and stops with one person in front.
- **Food is debt.** The food left in a bowl is the share still owed. An empty bowl shows the lotus painted on its bottom: paid in full.
- **One border per order.** Vine, waves, fret or lotus band, by the order's age, so two orders in a row never look the same.
- **Everything else is quiet.** The tray is the only loud thing on a screen; the rest is white cards, hairlines and text.

## Color (`ui/theme/Theme.kt`)

- Every color is a getter that reads `Night`, so composition and drawing follow the theme: the phone's, or light or dark as chosen in Settings.
- `Glaze` / `GlazeInk` (painted blue): actions, links, the main amount. No second accent for actions.
- `Table`, `Card`, `Mist`, `Hairline`, `Outline`: the surfaces. `Ink` and `Muted`: the text.
- Leaf, Chili and Sun washes with their Ink text: fine, problem, waiting for you. Always with words.
- Porcelain stays white at night, only dimmed. Text on it uses the fixed `Paint*` colors, never `Ink`.

## Type

- **Phudu** (OFL, by a Vietnamese designer, after shop signs): order names and money only. It has capitals only.
- **Be Vietnam Pro** (OFL): everything else.

## Pictures

- `art/draw.py` draws all of them, launcher icon included. Do not edit the vectors by hand. From `android/`:
  `python3 -I art/draw.py app/src/main/res/drawable`, or `--svg FOLDER` for a preview.
- `rememberPicture` turns each into a bitmap once and shares it; a vector this detailed is too slow to draw every frame.

## Parts

- `SheetScreen`: the only screen layout. `TableTitle` is its header, a footer can be pinned.
- `LazySusan` + `Seat`: up to 4 people have name and amount under the bowl; 5 to 9 have names, with the front person's amount in the middle; more have no names. 18 bowls at most; the list below is always complete.
- Names on a tray are short (`MainUiFormatting.trayNames`) and stop growing with the phone's text size before they touch. The list below has the full name at the full size.
- `ServingTray`: the long tray while people are being added.
- `PersonBowl` / `Bowl`: every person everywhere. The name is always next to it, so nobody is told apart by the dish alone. An unknown sender has an empty bowl.
- `AlertDialog`, `Button`, `TextButton`: use the ones in `CommonComponents.kt`, not Material's. Ours keep dialogs clear of the keyboard and touch targets at 48 dp.

## Space

- Text never touches a rim, a bowl, a line or a button. Check 360 dp wide at text size 1.3, long names, and 4, 5, 7 and 12 people.

## Motion

- Tray: laid once when a screen opens, follows the finger, settles by spring with a tick per person. A flick always reaches the next person.
- Money digits roll; food level settles; a bowl on the tray flies to the person's page and back.
- `PaidMomentOverlay` after an allocation: coin, food goes down, petals when a bowl is cleared. Under 4 seconds, any tap closes it.
- Nothing loops. Durations follow the system animation setting.

## Never

- Cream paper, glass, glow, gradient text, emoji, icon tiles on rows, cards in cards, colored tables.
- Rays behind the tray.
