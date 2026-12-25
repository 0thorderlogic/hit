<picture>
  <source media="(prefers-color-scheme: dark)" srcset="screenshots/github/readme-hero-dark.png">
  <img src="screenshots/github/readme-hero-light.png" alt="hit, verb: habit + git. Two phones showing habits as grids of colored squares">
</picture>

# hit

[hit.a115.xyz](https://hit.a115.xyz) · [Download the APK](https://github.com/0thorderlogic/hit/releases/latest)

A launcher I recently used called something stupid, like simple or something, I can't be bothered to remember its name. Tho it had a few features I quite like, one of them was the simple habit thing, I wanted to track some things and keep a log that I did them. I couldn't find one with all the features I wanted, tho some came close, namely [habitkit](https://habitkit.app/), which I only found out about after I had started this project. It's made by this really great guy Sebastian Röhl, do check out his work and donate if you have disposable income. Anyway so here is habit-git or hit because it was short enough that I could lie and tell you I didn't put much thought in it, in case you think the name is stupid.

<img src="screenshots/github/readme-screens.png" alt="Four screens: grid, week, a habit's history, and home screen widgets">

## whatitcando

- **Four screens:** Grid (last 30 days), Today, Week and Stats
- **cheat** by checking off a missed day, but you have to type “i really did”
- a habit can't be checked off before the time you set. Tap a locked button too often and it sulks
- tinted/colorful emojis
- widgets
- phones, foldables, tablets and desktop windows, with keyboard shortcuts
- reminders, an optional daily check-in, notes, streak goals, categories, archive, sounds, vibration, and one switch that stops every animation


## Sync between phones

There is no server. You move one file yourself:

1. On the first phone, open Profile and choose **Send sync file**.
2. Open the file on the other phone with hit and choose **Merge**.
3. Do the same in the other direction to match them up.
4. You can use syncthing to manage it across multiple phones (at once), or better yet why do you care so much, and why do you even have this many phones?


## file struct

| Folder | What's in it |
|---|---|
| `data` | Habits and settings, the JSON file, merging |
| `logic` | Goals, streaks, time locks, the rules for past days |
| `ui` | Screens and the building blocks they share |
| `art` | Colors, icon drawing, emoji search, sounds |
| `widgets` | The three home screen widgets |
| `reminders` | Notifications |

... or just ask claude, like a normal fucking human being.


## Credits

Sounds by [Kenney](https://kenney.nl), the dog by [LittleBigSounds](https://freesound.org/s/163459/) and the cat by [Mafon2](https://freesound.org/s/436541/) (all CC0).

Fonts: Nunito, Inter and Fira Sans in the app, Gabarito and Figtree on the website (all OFL).

Emoji names from Emojibase (MIT).

Colors from Tailwind CSS (MIT).