# Cục Nợ: "vô tri"

Everybody who owes money is a piece of food or an animal, standing around, looking at nothing. So is every icon, switch and message of the app. What has to be read is not a joke: amounts, the words on buttons and reminder texts are plain and serious.

The app is called **Cục Nợ**: everybody in it is a lump ("cục") as big as their debt, and "cục nợ" is what one fondly calls a person who is a burden. The launcher icon is a hen ("cục cục") with the bill in its beak: torn edge, two lines, a coin where the total goes. It has the same flat colours and blank face as everybody else, and a one-colour version for themed icons.

## Rules

- **The people do not react.** Whatever is done to a body, the face stays the same: two dots and a small mouth. No smiles for a payment, no confetti, no outlines, no gradients on bodies, no accessories. The one thing a person may carry is a coin on the head: paid in full.
- **Only food and animals**, 17 forms (`components/Forms.kt`). No objects. A look is stored per person by its place in that list, so new forms go at the end.
- **Size is debt.** Who owes most is biggest and in the front row, `(debt / biggest debt) ^ 0.35`, never smaller than 44%. Whoever has paid stands at the back at 53%.
- **Playing never touches the ledger.** The crowd (`components/Crowd.kt`) knows amounts only to draw them. A tap opens a person; dropping the coin on somebody only opens the page where the user decides.
- **One dry remark at a time**, under the title of the sheet. It states what happened ("Huy nằm. Không rõ lý do."), never jokes about the debt itself, and is hidden from screen readers.
- **Everything has a serious way too**: the list under the stage has everybody and every amount, each person on the stage is a button for TalkBack with the exact amount, and "Bớt vô tri" in Settings (or animations turned off on the phone) makes everybody stand still.

## Words

- **Short.** A hint is one line, two at most, broken after a sentence. If the screen already shows it, it is not written.
- **Everyday words, one per thing**: đơn (an order), tiền về (money that came in), trừ nợ (give that money to a debt), hoàn tác, trả dư, của ai, ứng (paid the bill for the others), khoản (one thing that was paid for), cấn trừ. Never đợt thu, phân bổ, chờ gán or giao dịch.
- **Buttons say what happens**: "Trừ nợ Huy", "Lưu đơn", "Xóa đơn".
- **An error says what to do next**: "Không mở được ảnh này. Chọn ảnh khác."
- **An empty section is not shown**, instead of a card saying it is empty.
- **These stay, however short**: the app only writes reminders and never sends them; what is kept on the phone and what is not; ask before remembering a face; what a delete takes away; removing the app loses the ledger.

## Icons and controls

`components/Symbols.kt` has all of them; there is no icon library. They are drawn like the people, in one flat colour with one shade.

- **The outline still says what it does.** A squid with an ink nib edits, two crossed dough sticks close, a bean sprout is a check mark, a pyramid cake warns. If a drawing needs explaining, it is the wrong drawing.
- **Nothing is underlined**, not when pressed, focused or chosen.
- **Eyes open is on, eyes closed is off**: tabs, main buttons, switches (raw egg / fried egg), choices (bean). Never the only sign: the open tab is also bold and taller, a switch also moves and darkens, a disabled button is also grey.
- **A word stands next to it**, except for five that need none in their place: more, add, edit, close and the arrow of a list. Those have a description for TalkBack.
- **One face per decision.** Only `MainButton`, the next step across the screen, has a face. Quiet buttons, dialogs, list rows and status chips have none, so a screen is never a crowd.
- Eyes turn to the last place touched. Nothing else on a face moves.
- Busy is a duck going round (`Loading`), a message from the app is a loaf of bread (`Toast`), the open part of a screen has a worm under it that crawls to the next (`Tabs`).
- "Bớt vô tri" stops all of it: no squash, no looking, the worm jumps, and the duck becomes an ordinary spinner.

## Layout

A pale floor (`Table` to `TableLow`) with the header and whoever stands on it; a white sheet (`Card`, 30 dp corners) with everything that is read, scrolling up over the floor. Soft cards (`Mist`) on the sheet, their corners slightly uneven as if shaped by hand; lists straight on it with hairlines. 20 dp at the sides, text 4 dp further in. No shadows except the soft spot under people.

## Making an order

Four ways in (group photo, bill, message or voice, by hand), all ending in "Chia tiền", where the user checks and saves. Whatever was read is a proposal: each line can be changed, an uncertain one says why in yellow, and nothing is saved from the reading itself.

**Features come by themselves.** There is no menu of them and no mode to pick; each shows up where it is of use and is gone when it is not:

- "Như hôm qua" (`Offer`) stands on top of an empty page, and goes with the first thing typed.
- "Ai ứng?" is a row of faces with "Tôi" already picked. Whoever else is picked, the order turns into "Ai chuyển cho ai", with as few transfers as possible.
- "“Béo” là ai?" asks once about a name nobody goes by, and only when it is clear the message is about people the app knows.
- "Giơ máy lên" drops a lump with its part of the bill on every head the app knows; a stranger gets "Ai đây?", and "Chọn tay" is the way on without a camera.
- Two people who owe each other see one card on the person's page with the sum already done. One tap, one undo.
- "Tháng 12, ai cục nhất?" is on the home page for the first ten days of a month, until it has been opened. The picture hides amounts unless the user turns them on.

Then:

- **Bill**: people stand in reach of the thumb; pick one, tap what they ate, and they land on the dish and grow. Saved people wait in the same row, faded. A line says how many portions nobody has taken yet. Two people with the same dish have a portion each; a price is shared only when there are fewer portions than people, or when somebody taps "Cùng chịu". Under the list the sum is held against the total on the bill.
- **"Chĩa vào ai, nói món đó"** is the bill's main button until every portion is taken. Whoever is nearest the middle of the picture is asked about by name; hold the button and say it, or tap the dishes. What was heard for certain drops on their head and the amount waits for it to land; what was not is asked ("Huy: món nào?") with the likely dishes to tap. "Cả bàn" gives it to everybody, also to those who come into the picture later. A stranger is "Ai đây?", answered by the row of people below. A question goes away when the phone turns to the next person, and nothing is lost: the dish still counts as left.
- **Voice**: somebody listens and bounces with the sound; the words appear as they are heard and end up in the message box.

**Right after a payment** nobody has to remember: the phone asks who ate along, one tap on the usual names writes the order, the next sends one picture to the group (`ui/GroupPicture.kt`, the same by day and night).

**Before the next one** nobody has to be asked for money: "Ai trả?" (`ui/turn`) puts whoever is here on a seesaw. Who owes most is heaviest, slides to the end and gets the bill on the head; the plank can be pushed the other way and does not change its mind. "Huy trả rồi" writes that bill and sets off what Huy and I owe each other, and the page says beforehand how it will end. When nobody owes anything, "Bốc đại" picks somebody.

**A new version** comes by itself: found once a day, fetched over Wi-Fi, and then a card says "Tải xong bản 1.8.0" with "Cài". The lump on the card is as big as what has arrived. The installer only opens by itself for somebody who tapped "Cập nhật", which also spends mobile data. "Tự cập nhật" under "Bản mới" in the settings turns this off; "Tìm bản mới" is the way by hand.

One offer at a time lies on the ledger page, under its main button: first a new version, then the one to let the phone notice payments, answered once, then whose turn it is. When everybody owes the same, the main button sends the group picture instead of singling somebody out.

## Colour

`theme/Theme.kt` is the only place with colours. Ink navy is the main action and all large figures; `Link` blue is text that can be tapped; red, green and yellow only mean owed, settled and waiting. At night the floor is darker than the sheet; bodies keep their pastel colours and faces stay dark. The monthly picture is the same by day and by night, because it is sent to other people.

## Type

Plus Jakarta Sans (OFL, one variable file). `Big` is its bold cut for figures and titles, `Plain` its regular/semibold/bold cut for reading. Amounts in text use tabular figures. "45k, 1tr840" only under people on the stage, where `1.840.000đ` does not fit; never rounded.

## Motion

- The soft body is a spring (stiffness 240, damping 8), so it overshoots; places are eased. All rates are per second, not per frame.
- Pull more than 2.9 times the height, or 180 dp away, and the person comes off the floor. Six on one head fall down. Tilt counts from how the phone has been held for the last seconds.
- When nobody moves, nothing is drawn except blinks, so the screen can stay open without draining the battery.
- A dragged person keeps the gesture; the page scrolls from the sheet, or from the floor between people.
