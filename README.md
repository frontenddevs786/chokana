# Chokana — Android Kotlin game

A native Android turn-based board game project based on the supplied rules and board reference. The UI uses a restrained light palette, compact typography, and the four player colors from the reference.

## Open and run

Open this folder in Android Studio and allow Gradle sync. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, and min SDK 23. No APK has been built; compile and run it from Android Studio.

## Gameplay included

- Four players in Yellow → Blue → Green → Red order, four tokens each.
- Dice rolls limited to 1, 2, 3, 4, and 8; a 1 launches a token from home.
- 4 and 8 grant an extra turn.
- Anti-clockwise outer movement, safe start spaces, captures, protected final lanes, token stacking, and exact final arrival.
- Finished players are removed from turn rotation; results show all four places, and a new game/home action is available.

The supplied rules do not define a numeric length for the outer track or inner stages, so the implementation models a 52-space loop followed by a four-step protected home lane. Please review that board-distance interpretation before release.
