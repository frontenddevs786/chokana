# Chokana — Android Kotlin game (Jetpack Compose)

Hot-seat board game for 2-4 players on a 5x5 or 7x7 board, built from `game_rules.txt` and the supplied board image.

## Open and run

Open this folder in Android Studio and sync Gradle (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compile SDK 35, min SDK 23), or push to GitHub and download the `app-debug` artifact from the "Build debug APK" workflow.

## Gameplay

Cells are named like Excel (A–E columns, 1–5 rows): yellow home E3, blue C1, green A3, red C5, centre C3. Red starts, then Yellow → Blue → Green (anti-clockwise). You always move your own token by tapping it.

- A 1 brings a token out to the cell next to home (yellow: E2). Tokens then move freely with any dice value.
- Path (yellow): E2 → full outer round → E3 → E2 → inner ring D2 C2 B2 B3 B4 C4 D4 D3 → C3. Other colours use the same path rotated to their side.
- The only exact roll is the last one: from D3 it needs a 1. A roll that overshoots the centre can't be used by that token, except for a player's last remaining token (the other three already finished): it keeps circling the innermost loop (5x5: D2..D3, 7x7: E3..E4) and tries again with its next roll until the roll is exact.
- Captures: landing on another colour's token on any outer or inner cell sends it back home. Home boxes and the centre are safe. Reaching the centre gives no extra roll.
- 4 or 8 gives an extra roll. If a 4/8 can't be used yet (no token out), it is kept: roll again, bring a token out with a 1, then use the kept value.
- Finished players leave the rotation; the game ends when three have finished.

## Board size (chosen on the game-mode screen)
- **5x5 grid**: as described above (outer round, one inner loop, centre).
- **7x7 grid** (columns A-G, rows 1-7; yellow home G4, blue D1, green A4, red D7, centre D4). Everything else is the same; only the inner path differs. Yellow: HOME -> G3 -> full outer round -> G4 -> G3 -> G2 -> ring 2: F2 E2 D2 C2 B2 B3 B4 B5 B6 C6 D6 E6 F6 F5 F4 F3 (full loop) -> ring 3: E3 D3 C3 C4 C5 D5 E5 E4 (full loop) -> D4 (centre, exact roll). Other colours use the same path rotated to their side.

## Capture token first (optional, game-mode screen)
When switched on, a player cannot enter the inner path (5x5: E2 -> D2, 7x7: G2 -> F2; same for every colour, rotated) until one of their tokens has captured an opponent's token. Tokens can still travel the outer track up to the entry cell. After the first capture all of that player's tokens may go inside. If all four of a player's tokens end up stuck on the entry cell without any capture, one of them goes back home on each of that player's turns (the turn is skipped); once all four are home the player starts again. Off by default.

## Modes
- **Single mode**: every player plays for themselves (2 players = Red & Blue, 3 = Red, Yellow & Blue, 4 = all).
- **Companion mode**: Yellow & Green vs Blue & Red. Partners never capture each other; a team wins when both partners finish.
- Red always starts, then anti-clockwise: Yellow, Blue, Green.

## Capture rules
- A lone token is captured when an opponent lands on it. Every captured token earns the capturer a bonus move of 4.
- Two tokens of the same player (companion mode: of the same team, any mix of the two colours) in one cell are safe.
- With three in a cell only one is captured; in companion mode (2+1 mix) the capturer taps which token to capture.
- Companion mode: four team tokens in one cell mixing both colours (3+1, 2+2, 1+3) are safe.

## Companion mode: finished players
A finished player stays in the rotation. On each of their next turns one token comes back from the centre to their home; once all four are home they roll the dice and the values move their partner's tokens.
