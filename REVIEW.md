The review is finished and the full report has gone back to the main session. I didn't change any code.



I reviewed the latest commit on main, the one that adds Settings, the light/dark theme and defaults for new PDFs. It has 15 findings: 6 important, 5 bugs that were already there before this commit, and 4 minor ones.



Important:

1\. Theme default: phones in light mode now get the light look automatically. The code's default is "System", but CLAUDE.md says the app is dark by default. One of the two needs changing.

2\. Old Save options carry over: if you remove every page and press back, the app goes Home without resetting. The next new PDF starts with the old Save options (for example B\&W) instead of your Settings defaults.

3\. White status-bar icons: in the light theme they can end up white on the light screen, for example after dragging the split-screen divider. This comes from how Android's enableEdgeToEdge remembers only its first, dark style.

4\. Empty Home logo: in the light theme its white page is invisible on the light background, so only faint teal corners show.

5\. Light-theme contrast: the selected chip in Settings and on the Save screen is hard to tell apart, and nearly invisible for color-blind users. White text on the teal buttons is below the accessibility minimum.

6\. "NaN" darkness: a stored darkness of "NaN" would make some screens crash on every launch until the app's data is cleared. The trigger is unusual, and the fix is one line.



Already there before this commit:

\- After Discard, the next PDF reuses the old file name.

\- Scribe's camera can leave the whole app stuck in portrait.

\- If Android closes the app in the background, the Save options are lost.

\- If Android closes the app on the Done screen, the next PDF continues the old pages.

\- With camera access permanently denied, each camera visit needs one wasted tap before "Open settings" appears.



Minor: page edges in the Save preview are faint in the light theme, there's a dark flash at startup, changing one setting saves all the defaults permanently, and the README is out of date.

