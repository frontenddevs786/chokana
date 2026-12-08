# Chokana — Android Kotlin game (Jetpack Compose)

Four-player hot-seat board game on a 5x5 board, built from `game_rules.txt` and the supplied board image.

## Open and run

Open this folder in Android Studio and sync Gradle (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compile SDK 35, min SDK 23), or push to GitHub and download the `app-debug` artifact from the "Build debug APK" workflow.

## Gameplay

- Yellow (right) → Blue (top) → Green (left) → Red (bottom), anti-clockwise; four tokens each, kept in the coloured home box.
- Dice values 1, 2, 3, 4, 8. A 1 brings a token out; 4 and 8 give an extra roll (also after a capture).
- Outer track: the first token steps out to the cell next to its home (yellow: E2) and goes round all 16 outer cells until it is back on its own home box (yellow: E3); that last roll must be exact.
- Inner path: from home the token steps to the cell next to it again (E2), then enters the inner ring (D2) and follows it round (yellow: D2 C2 B2 B3 B4 C4 D4 D3), then needs an exact roll into the centre (C3). The inner ring and the centre are protected.
- Home boxes are safe; captures only happen on other outer cells and send the token back home.
- Finished players leave the rotation; the game ends when three have finished, the last player is 4th. Game-over screen has Start New Game and Back to Home.

Cells are named like Excel (A–E columns, 1–5 rows): yellow home E3, blue C1, green A3, red C5, centre C3.
