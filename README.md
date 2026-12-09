# Chokana — Android Kotlin game (Jetpack Compose)

Hot-seat board game for 2-4 players on a 5x5 board, built from `game_rules.txt` and the supplied board image.

## Open and run

Open this folder in Android Studio and sync Gradle (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compile SDK 35, min SDK 23), or push to GitHub and download the `app-debug` artifact from the "Build debug APK" workflow.

## Gameplay

Cells are named like Excel (A–E columns, 1–5 rows): yellow home E3, blue C1, green A3, red C5, centre C3. Red starts, then Yellow → Blue → Green (anti-clockwise). You always move your own token by tapping it.

- A 1 brings a token out to the cell next to home (yellow: E2). Tokens then move freely with any dice value.
- Path (yellow): E2 → full outer round → E3 → E2 → inner ring D2 C2 B2 B3 B4 C4 D4 D3 → C3. Other colours use the same path rotated to their side.
- The only exact roll is the last one: a token can't overshoot the centre, so from D3 it needs a 1.
- Captures: landing on another colour's token on any outer or inner cell sends it back home. Home boxes and the centre are safe. Captures and reaching the centre give no extra roll.
- 4 or 8 gives an extra roll. If a 4/8 can't be used yet (no token out), it is kept: roll again, bring a token out with a 1, then use the kept value.
- Finished players leave the rotation; the game ends when three have finished.

## Modes
- **Single mode**: every player plays for themselves (2 players = Red & Blue, 3 = Red, Yellow & Blue, 4 = all).
- **Companion mode**: Yellow & Green vs Blue & Red. Partners never capture each other; a team wins when both partners finish.
- Red always starts, then anti-clockwise: Yellow, Blue, Green.
