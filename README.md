# 6b6t Stash Mover (Meteor Client addon)

A [Meteor Client](https://meteorclient.com) addon that moves a whole stash on **6b6t** from one place to another, by itself.

One trip works like this:

1. **At the pickup** the bot walks to each chest in the pickup area and takes the items you chose. If you use an ender chest, it also fills your ender chest.
2. **It sends `/tpa <friend>`.** Your friend or alt stands at the dropoff and accepts it, so the bot gets teleported there with the items.
3. **At the dropoff** the bot puts the items into the chests there, **one item type per chest** (sorted).
4. **It sends `/kill`.** You respawn at your **bed, which is at the pickup**, with an empty inventory. Then the next trip starts.

It keeps going until the pickup area is empty.

> **Important assumptions (please read):**
> * Your **bed (spawn point) is at the pickup**, so `/kill` brings you back there.
> * A **friend or second account stands at the dropoff** and accepts your `/tpa`. This addon includes a module called **Tpa Auto Accept** that the friend account can run, so nobody has to sit there and type.
> * The commands are `/tpa <name>`, `/tpy <name>` (to accept) and `/kill`. All of them can be changed in the settings if 6b6t uses different ones.

---

## Contents

1. [What you need](#1-what-you-need)
2. [Get the addon jar](#2-get-the-addon-jar)
3. [Install everything](#3-install-everything)
4. [Set it up in game, step by step](#4-set-it-up-in-game-step-by-step)
5. [How each feature works](#5-how-each-feature-works)
6. [Running several bots at once](#6-running-several-bots-at-once)
7. [All chat commands](#7-all-chat-commands)
8. [Troubleshooting](#8-troubleshooting)
9. [Suggested improvements](#9-suggested-improvements)
10. [For developers](#10-for-developers)

---

## 1. What you need

| Thing | Why |
|---|---|
| **Minecraft Java Edition** | The bot runs inside your normal game. |
| **Fabric Loader** | Meteor is a Fabric mod. |
| **Meteor Client** | This addon adds modules to Meteor. |
| **This addon's `.jar` file** | The stash mover itself. |
| **At least 2 accounts** (or 1 account and a friend) | One is the bot, the other waits at the dropoff to accept `/tpa`. |
| **Baritone for Meteor** (optional, recommended) | Makes the bot walk around obstacles. Without it the bot walks in straight lines, which is fine in an open, flat stash room. |

**Minecraft version:** this addon is built against the version the official Meteor addon template uses right now (**Minecraft 26.3**). Meteor only supports the newest Minecraft version, so use the Minecraft version that the Meteor website lists. 6b6t lets newer clients join. If a new Minecraft version comes out, see [For developers](#10-for-developers) for how to update.

---

## 2. Get the addon jar

A `.jar` file is the mod file that goes into Minecraft. There are two ways to get it.

### Option A: download it (easiest)

GitHub builds the jar for you every time the code changes.

1. Open the latest release: <https://github.com/Heenrick1/6B6T-auto-stash-mover/releases/latest>
2. Under **Assets**, click the file ending in **`.jar`** (something like `6b6t-stash-mover-0.1.0.jar`). Ignore the "Source code" files.
3. Want the very newest (untested) changes instead? Use the **"Dev Build"** release on the [Releases page](https://github.com/Heenrick1/6B6T-auto-stash-mover/releases). It is rebuilt every time the code changes.

If there is no release yet, click the **Actions** tab at the top of the repo. If the newest run has a red ❌, the build failed. Ask for help and include the error shown there.

### Option B: build it yourself

Only do this if Option A doesn't work for you.

1. **Install Java 25 (JDK).**
   * Go to <https://adoptium.net/temurin/releases/?version=25>.
   * Pick your operating system (Windows / macOS / Linux) and **JDK** (not JRE), then download the installer (`.msi` on Windows, `.pkg` on Mac).
   * Run the installer. On Windows, when it asks, turn on **"Set JAVA_HOME variable"** and **"Add to PATH"**.
   * Check it worked: open a terminal (Windows: press the Windows key, type `cmd`, press Enter. Mac: open the **Terminal** app) and type:
     ```
     java -version
     ```
     It should say `25` somewhere. If it says "not recognized", restart your PC and try again.
2. **Download the code.** On the repo page click the green **Code** button, then **Download ZIP**. Unzip it somewhere easy, for example your Desktop.
3. **Open a terminal in that folder.**
   * Windows: open the unzipped folder, click the address bar at the top, type `cmd` and press Enter.
   * Mac: open Terminal, type `cd ` (with a space), drag the folder into the window, press Enter.
4. **Build:**
   * Windows: `gradlew build`
   * Mac / Linux: `./gradlew build` (if it says "permission denied", run `chmod +x gradlew` first)

   The first build downloads Minecraft and other files, so it can take **5 to 15 minutes**. Wait until it says **`BUILD SUCCESSFUL`**.
5. Your jar is in the **`build/libs/`** folder.

---

## 3. Install everything

1. **Install Fabric.**
   * Download the installer from <https://fabricmc.net/use/installer/> and run it.
   * Choose the **Client** tab, pick the same Minecraft version Meteor needs, and click **Install**.
2. **Open your `mods` folder.**
   * Windows: press `Windows + R`, type `%appdata%\.minecraft`, press Enter. Open the `mods` folder. Create it if it isn't there.
   * Mac: in Finder press `Cmd + Shift + G`, type `~/Library/Application Support/minecraft`, press Enter, open `mods`.
3. **Put these jars into `mods`:**
   * Meteor Client: download it from <https://meteorclient.com>.
   * This addon's jar from step 2.
   * (Optional) Baritone: on the Meteor website download page there is a Baritone build that works with Meteor.
4. Open the Minecraft Launcher, choose the **fabric-loader** profile, and press **Play**.
5. In game, press **Right Shift** to open the Meteor menu. At the top, next to **Modules**, **Config** and **Baritone**, there is a tab called **Stash Mover**. All the setup happens in that tab.

> **If you use Baritone**, type these in chat once so it never breaks or places blocks in your stash:
> ```
> #allowBreak false
> #allowPlace false
> ```

---

## 4. Set it up in game, step by step

**Everything can be done in the `Stash Mover` tab** at the top of the Meteor menu (Right Shift), the same way the Baritone tab works. The tab has:

* **Control**: shows what the bot is doing, plus **Start bot / Stop bot**, **Scan pickup**, **Scan dropoff** and **Reset memory** buttons.
* **Quick Setup**: buttons such as **"Pickup corner 1 = here"** that save the block you are standing on, **"Pickup ender chest = looking at"**, and **"Add item in hand"** for the filter list.
* **Stash Mover Settings**: every setting (areas, what to take, ender chest mode, /tpa, multiple bots, hoppers, sorting, timing). You can also type coordinates in here directly.
* **Tpa Auto Accept**: an on/off button and the settings for the account that waits at the dropoff.

How to use the buttons: walk to the spot in game, press Right Shift, open the **Stash Mover** tab, click the button, then close the menu and walk to the next spot.

If you prefer typing, every step also has a **chat command**. Meteor commands start with a **dot** (`.`), not a slash. They are never sent to the server, so nobody else sees them. You can type `.sm` instead of `.stashmover`. Each step below lists the **tab button** first and the chat command after it.

### Step 1: Prepare the places

* **Pickup (the old stash):**
  * Put your **bed** right next to it and sleep in it (or right-click it) so your spawn point is set there.
  * If you use ender chest mode, place an **ender chest** near the pickup.
* **Dropoff (the new stash):**
  * Place **enough empty chests**. With sorting on, every item type gets its own chest, so place more chests than you think you need.
  * Place an **ender chest** near the dropoff if you use ender chest mode.
  * Your **friend / alt** stands inside the dropoff area. That's where the bot gets teleported to.
* Chests need **air above them** to open. Shulker boxes need free space in the direction they open.

### Step 2: Mark the pickup area

The area is a box between two corners.

1. Walk to one corner of the old stash. In the tab, click **Pickup corner 1 = here** (or type `.stashmover pickup pos1`).
2. Walk to the opposite corner and click **Pickup corner 2 = here** (or type `.stashmover pickup pos2`).

You'll see a **green box** outlining the area. The box is grown by `extra-height` blocks (3 by default) up and down, so stacked chests are included. You can also type exact coordinates, for example `.stashmover pickup pos1 100 64 -200`.

### Step 3: Mark the dropoff area

Same thing at the new stash:

1. Click **Dropoff corner 1 = here** (or type `.stashmover dropoff pos1`).
2. Click **Dropoff corner 2 = here** (or type `.stashmover dropoff pos2`).

This one is drawn as a **blue box**.

### Step 4: Choose what to take

In the tab, open **Stash Mover Settings → What To Take** and set **filter-mode**. Clicking **filter-items** opens a searchable list of every item. You can also hold an item and click **Add item in hand** in Quick Setup. With chat commands it works like this:

* Take everything (default): `.stashmover filter everything`
* Take **only** some items:
  1. `.stashmover filter whitelist`
  2. Hold an item in your hand and type `.stashmover filter add`. Repeat for each item.
* Take everything **except** some items:
  1. `.stashmover filter blacklist`
  2. Hold each item you want to leave and type `.stashmover filter add`.
* Only shulker boxes: `.stashmover filter shulkers`
* See the list with `.stashmover filter list`, and empty it with `.stashmover filter clear`.


### Step 5: Choose the ender chest mode

In the tab, open **Stash Mover Settings → Ender Chest → ender-chest-mode**:

| Mode | Carries per trip | If you die during the trip |
|---|---|---|
| **InventoryOnly** | 36 stacks in your inventory | Everything in the inventory drops |
| **Single** | 27 stacks, **only** in the ender chest | **Nothing is lost**, because the ender chest is safe |
| **Double** (default) | 27 in the ender chest **+** 36 in the inventory = **63 stacks** | Only the inventory part drops |

The bot finds the closest ender chest near each area by itself. To pick a specific one, look at it and click **Pickup ender chest = looking at** (or **Dropoff …**), or type `.stashmover echest pickup` / `dropoff`.

> Tip: moving **full shulker boxes** is the fastest, because every shulker holds 27 stacks inside it. With Double mode, one trip can carry 63 shulkers.

### Step 6: Set who accepts the /tpa

In the tab, open **Stash Mover Settings → Travel** and set **tpa-target** to the exact name of the friend/alt at the dropoff.

### Step 7: Set up the account at the dropoff

On the friend/alt account (a second Minecraft window with the addon installed, or a friend who installs it):

1. Open the Meteor menu, go to the **Stash Mover** tab and open the **Tpa Auto Accept** section at the bottom.
2. In **bot-names**, add the name of every bot account.
3. Check **accept-command**. It is `/tpy {player}` by default. If 6b6t uses `/tpaccept`, change it to `/tpaccept {player}`.
4. Click **Turn Tpa Auto Accept ON** and leave that account standing in the dropoff area.

If your friend is a real person, they can just accept by hand instead.

### Step 8: Check, then start

1. Stand in the pickup area and click **Scan pickup** (or type `.stashmover scan`). It tells you in chat how many containers it found, and how many have hoppers.
2. Click **Start bot** (or type `.stashmover start`).
3. The **Control** section shows what it is doing (or type `.stashmover status`).
4. Click **Stop bot** (or type `.stashmover stop`) to stop it.

You must be **standing in (or near) the pickup or dropoff area** when you start it.

---

## 5. How each feature works

### 1–3. Pickup area, scanning, dropoff area
* The areas are boxes (see steps 2 and 3).
* **Scanning** finds every chest, trapped chest, barrel, placed shulker box and hopper inside the pickup box. Dispensers and droppers are optional. A double chest counts as one container.
* Only containers in chunks your game has loaded can be found. Keep the areas within your render distance of where you stand.
* In the world: **yellow** = still to do, **grey** = empty, **red** = connected to a hopper, **white** = the bot is using it now.

### 4. Picking what to take or leave
See step 4. Items the bot doesn't take stay in their chest.

### 5. `/tpa` to the dropoff
The bot sends `tpa-command` (default `/tpa {target}`) and then **stands still** until it is inside the dropoff area. If nothing happens within `tpa-timeout` seconds it asks again, up to `tpa-retries` times, and then turns itself off.

### 6. `/kill` to get back to the pickup
When the dropoff is done the bot sends `/kill`, presses respawn by itself, and waits until it appears in the pickup area. If you respawn somewhere else (for example, your bed was broken), it tries again a few times and then turns off with a message.

The bot only uses `/kill` **after** it has stored everything, so nothing drops. If something could not be stored, it warns you first.

### 7. Single or double ender chest
See step 5. In **Single** mode the bot only loots as much as fits in the ender chest, so your inventory is empty during the teleport.

### 8. Several bots at once
See [section 6](#6-running-several-bots-at-once).

### 9. Hoppers
Hoppers move items on their own, and the bot handles that like this:
* **Hoppers in the pickup are looted too** (`pickup-hoppers`), because items sitting in hoppers are part of the stash.
* **Chests that a hopper fills** can get new items after the bot empties them. Instead of marking them "empty forever", the bot checks them again after `recheck-after` seconds.
* **At the end**, if everything looks empty but hoppers are still moving items, the bot waits up to `final-hopper-wait` seconds before finishing.
* **At the dropoff, chests with a working hopper under them are skipped** (`avoid-drained-dropoff`), because that hopper would pull your items out and mess up the sorting.
* Hoppers turned off by redstone (locked) are ignored, because they don't move anything.
* The bot always reads what is really inside a chest when it opens it, so items moved by hoppers never confuse it.

### 10. Sorting the dropoff
With `sort-mode = ByItem`:
* Every dropoff container gets **one item type**. The first time the bot puts e.g. obsidian into an empty chest, that chest becomes the "obsidian chest". Every later obsidian goes there until it's full, then into the next empty chest.
* Empty chests are used **in order: bottom row first, then by X, then by Z**, so the same items end up next to each other.
* Chests that already had items in them before you started are **kept for whatever they mostly contain**.
* `group-shulker-colors`: treat all shulker colours as one item type, or give each colour its own chest.
* `mix-when-out-of-space`: when no empty chest is left for a new item type, put it anywhere with space instead of stopping.
* `.stashmover reset` makes the bot forget all sorting, claimed chests and empty chests.

### Other useful settings
* **Timing → click-delay**: ticks between moving two stacks. Raise it (3–5) if 6b6t kicks you for clicking too fast.
* **Timing → reach**: how close the bot walks to a chest before opening it.
* **Travel → arrival-wait**: how long to wait after a teleport so chests can load.

---

## 6. Running several bots at once

You can run several accounts at the same time to move the stash faster. They split up the work so two bots never loot the same chest.

### Run several Minecraft windows

The easiest way is **Prism Launcher** (<https://prismlauncher.org>):

1. Install Prism Launcher and add your accounts (**Accounts → Add Microsoft**).
2. Create one instance with Fabric and the same Minecraft version, and put Meteor + this addon in its mods folder (right-click the instance → **Folder** → `mods`).
3. Right-click the instance → **Copy** to make one copy per bot.
4. Start each copy with a different account.
5. In **each** bot, set the same pickup/dropoff areas and the same `tpa-target`. Each instance has its own settings, so you have to do it in every window.

Running a lot of Minecraft windows needs a lot of RAM. Each window needs about 2–3 GB. Use the lowest render distance that still loads the whole stash.

### How the bots work together (`Multiple Bots → coordination`)

* **SharedFile** (default, for bots on the **same PC**): all bots use one small file, `state.json`, in your user folder at `6b6t-stash-mover/`. Before a bot opens a chest it **claims** it in that file, and other bots skip claimed chests. Empty chests and the sorting of the dropoff are shared too, so all bots sort the same way. If a bot crashes, its claims run out after `claim-time` seconds. Every bot must use the **same `shared-folder`**. The default (empty) is fine when all instances are on the same PC.
* **SplitByIndex** (for bots on **different PCs**): set `bot-count` to how many bots there are, and give each one a different `bot-number` (0, 1, 2 …). Each bot only takes from "its own" chests. The dropoff isn't coordinated in this mode, so sorting can mix a little.
* **None**: a single bot.

All bots can `/tpa` to the same friend. Add all of them to **tpa-auto-accept → bot-names**.

---

## 7. All chat commands

| Command | What it does |
|---|---|
| `.stashmover help` | Shows the command list |
| `.stashmover pickup pos1` / `pos2` | Sets a pickup corner where you stand (or add `x y z`) |
| `.stashmover dropoff pos1` / `pos2` | Sets a dropoff corner |
| `.stashmover echest pickup` / `dropoff` | Uses the ender chest you're looking at |
| `.stashmover echest auto` | Finds the ender chests automatically again |
| `.stashmover filter everything` / `whitelist` / `blacklist` / `shulkers` | Filter mode |
| `.stashmover filter add` / `remove` | Adds or removes the item in your hand from the list |
| `.stashmover filter list` / `clear` | Shows or empties the list |
| `.stashmover scan` / `scan dropoff` | Counts containers and hoppers |
| `.stashmover start` / `stop` / `status` | Controls the bot |
| `.stashmover reset` | Forgets empty, claimed and sorted chests (for all bots) |

`.sm` works as a short version of `.stashmover`.

---

## 8. Troubleshooting

| Problem | What to do |
|---|---|
| The **Stash Mover** tab isn't in the Meteor menu | The addon jar isn't in `mods`, or it is for a different Minecraft version than your Meteor. |
| Game crashes at start | Make sure the Meteor, Fabric and addon versions are for the same Minecraft version. |
| "Stand inside (or close to) the pickup or dropoff area" | Walk into one of the boxes before you start it. |
| `/tpa` keeps timing out | Check that `tpa-target` is spelled exactly right, the friend is online, and Tpa Auto Accept uses the correct accept command. |
| After `/kill` it says it couldn't get back | Your bed at the pickup is missing or blocked. Set your spawn there again. |
| "Could not open the container" | Something solid is on top of the chest, or a shulker box is blocked. Clear the space. |
| It walks into walls | Install Baritone, or make the path to the chests open. |
| Kicked for "too many packets" / clicking | Raise **click-delay** and **action-delay**. |
| It skips some chests | They may be outside the box. Raise **extra-height** or redo the corners. Use `.stashmover scan` to check. |
| Bots think chests are empty that aren't | Type `.stashmover reset`. |

Logs are in `.minecraft/logs/latest.log`. Search for "Stash Mover".

---

## 9. Suggested improvements

Ideas to make it better, roughly from most to least useful:

1. **Pearl stasis or a second bed instead of `/kill`**, if 6b6t ever limits `/kill`, so the bot can return without dying.
2. **Auto-place an ender chest** from your inventory when none is found, then mine it back up.
3. **Unpack and repack shulkers**, so loose items get packed into shulker boxes before travelling (27× more per trip).
4. **Network coordination** (a small web server or Discord bot) so bots on different PCs can share claims and sorting, not only bots on one PC.
5. **HUD element** that shows progress: chests left, stacks moved, trips per hour, estimated time left.
6. **Discord webhook** messages for "finished", "stuck" or "someone is nearby".
7. **Safety stop when a player who isn't on your list comes near** (log out or pause), so nobody follows you to the new stash.
8. **Auto-reconnect** after a kick or server restart, then continue where it stopped.
9. **Smarter sorting**: categories (all wood in one row, all ores in another), or a "sorting map" file where you choose which chest gets which item.
10. **Re-sort an existing dropoff** that is already messy.
11. **Item-frame labels**: put an item frame with the item on each sorted chest.
12. **Remember chest contents** after the first look, to plan full trips without opening every chest.
13. **Anti-AFK / random delays** so it looks less like a bot.
14. **Pickup by shulker colour** or by item name (for example, only shulkers named "kit").
15. **Dry-run mode** that walks the route and opens chests without moving anything, to test the setup.

---

## 10. For developers

* Based on the official [meteor-addon-template](https://github.com/MeteorDevelopment/meteor-addon-template). It uses Mojang's official names for Minecraft code.
* Code layout:
  * `modules/StashMover.java`: the bot (a state machine run every game tick).
  * `modules/TpaAutoAccept.java`: auto-accepts `/tpa` on the dropoff account.
  * `gui/StashMoverTab.java`: the **Stash Mover** tab in the Meteor menu.
  * `commands/StashMoverCommand.java`: the `.stashmover` command.
  * `util/ContainerScanner.java`: finds containers, joins double chests, detects hoppers.
  * `util/SharedState.java`: the shared JSON file with OS file locking for multiple bots.
  * `util/Walker.java`: Baritone if present, otherwise straight-line walking.
* **Updating to a new Minecraft version:** copy the version numbers in `gradle/libs.versions.toml` from the latest [meteor-addon-template](https://github.com/MeteorDevelopment/meteor-addon-template/blob/master/gradle/libs.versions.toml), push, and check that the GitHub Action still builds.
* Build: `./gradlew build` (needs JDK 25). The jar is in `build/libs/`.
* **Making a release:** raise `mod-version` in `gradle/libs.versions.toml`, add `.github/release-notes/v<version>.md`, and push to `main`. The *Publish Release* action builds the jar and creates the release and tag.
