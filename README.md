# Chokana — Android Kotlin game (Jetpack Compose)

Four-player hot-seat board game on a 5x5 board, built from `game_rules.txt` and the supplied board image.

## Open and run

Open this folder in Android Studio and sync Gradle (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compile SDK 35, min SDK 23), or push to GitHub and download the `app-debug` artifact from the "Build debug APK" workflow.

## Gameplay

- Yellow (right) → Blue (top) → Green (left) → Red (bottom), anti-clockwise; four tokens each, kept in the coloured home box.
- Dice values 1, 2, 3, 4, 8. A 1 brings a token out; 4 and 8 give an extra roll (also after a capture).
- Outer track: 15 cells after the home box. The last cell is the inner-path entry point and needs an exact roll; from there any roll works.
- Inner path: 2 cells in the player's colour, then the centre triangle. Inner cells and the centre are protected.
- Home boxes are safe; captures only happen on other outer cells and send the token back home.
- Finished players leave the rotation; the game ends when three have finished, the last player is 4th. Game-over screen has Start New Game and Back to Home.

Assumption to review: each colour uses only its own two inner cells (see the board image's inner arrows).
