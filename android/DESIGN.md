# Mâm xoay

DebtFlow's look: a shared meal seen from above. Group debts start at a table, so the ledger is that table.

## Idea

- **The tray is the ledger.** A cobalt enamel lazy Susan carries one porcelain bowl per person. It turns under the finger and stops with one person in front.
- **Food is debt.** The food left in a bowl is the share still owed. An empty bowl shows the lotus painted on its bottom: paid in full.
- **One table per order.** Each order has its own table color, by age, so two orders in a row never look the same.
- **A white sheet** is pulled over the table and holds everything people read or edit.

## Color (`ui/theme/Theme.kt`)

- Tables: lotus pink `#FFA9C4`, jade `#9ADFC4`, apricot `#FFB780`, sky `#9FCEFF`, lilac `#CFC0FF`, butter `#FFDF7A`. Only ink text goes on them.
- Cobalt `#2438C9`: the tray, every painted line, every action.
- Ink `#141B45` for text and the dock; Muted `#596088` for secondary text on white or Mist.
- Leaf, Chili and Sun washes with their Ink text: fine, problem, waiting for you. Always with words.
- Light only. No gradients except the light on porcelain, enamel and food.

## Type

- **Phudu** (OFL, by a Vietnamese designer, after shop signs): titles, section heads, large money. It has capitals only, so never sentences, labels or buttons.
- **Be Vietnam Pro** (OFL): everything else.

## Parts

- `SheetScreen`: the only screen layout. Header on the table, `LazyColumn` on the sheet.
- `LazySusan` + `Seat`: home, photo tab and split preview. 18 bowls at most; the list below is always complete.
- `PersonBowl` / `Bowl`: every person everywhere. Dish and painted rim follow the order people were added, so nobody is told apart by color alone. An unknown sender has an empty bowl.
- `TableArt`: coins, teapot, chopsticks, half off the edge of the other tabs' headers.
- `AppCard` is a Mist field without a shadow; rows sit straight on the sheet with hairlines. Only things standing on the table cast shadows.
- Fields are white with a thin outline, cobalt when focused.

## Motion

- Tray: laid once when a screen opens, follows the finger, settles by spring with a tick per person. A flick always reaches the next person.
- Money digits roll; food level settles; the dock marker slides; the table color fades between orders.
- A bowl on the tray flies to the person's page and back (shared element).
- `PaidMomentOverlay` after an allocation: coin, food goes down, lotus petals when a bowl is cleared. Under 4 seconds, any tap closes it.
- Nothing loops. Durations follow the system animation setting.

## Never

- Cream paper, glass, glow, gradient text, emoji, icon tiles on rows, cards in cards, a second accent for actions.
- Rays behind the tray.
