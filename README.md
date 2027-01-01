<div align="center">

<img src="docs/swiftboot.gif" width="128" alt="A brown baby rabbit running over grass">

# Swiftboot

**Open large Minecraft modpacks in a minute or less.**

[Download](../../releases/latest)

<img src="docs/startup.png" width="900" alt="Seconds to the main menu in 11 modpacks: without Swiftboot, on the first launch with it and on later launches">

</div>

## Get started

1. [Download Swiftboot](../../releases/latest) for your mod loader.
2. Put the jar in your `mods` folder.
3. Install [ModernFix](https://modrinth.com/mod/modernfix) and launch Minecraft.

| Minecraft | Mod loaders |
|---|---|
| 1.21.1 | NeoForge, Fabric (Loader 0.16.10 or newer) |
| 1.20.1 | Forge, Fabric (Loader 0.14.21 or newer) |

You only need Swiftboot on your own computer, not on the server.

You'll get the full speedup on your second launch. After you change your mods or update Swiftboot, the next launch takes longer because Swiftboot has to update its cache.

## Faster startup

All 11 modpacks reached the main menu faster. On average, the first launch with Swiftboot took **42% less time**, and later launches took **56% less time**.

All the Mods 10 took 154 seconds to reach the main menu without Swiftboot. With Swiftboot, it took 51 seconds from the second launch on. Here's where the time went:

<div align="center">

<img src="docs/launch.png" width="620" alt="Seconds each part of an All the Mods 10 launch takes, without and with Swiftboot">

</div>

- **Finding the mods (62 to 22 seconds).** Swiftboot opens several mods at once and remembers what it found. Next time, it only has to look at new or changed mods.
- **Loading the mods (52 to 18 seconds).** Swiftboot remembers which code the last launch needed and loads it ahead of time.
- **Models and textures (40 to 11 seconds).** Swiftboot prepares them on several CPU cores at once. You see the main menu before they're all done, and the rest finishes behind it in about 4 seconds.

<details>
<summary>How it works in more detail</summary>

- **Mods.** The mod loader opens every jar, scans its code and works out which mods need each other. Swiftboot saves the results of that scan.
- **Code.** Java loads and checks tens of thousands of classes. Swiftboot loads the ones from the last launch on idle CPU cores. It doesn't repeat checks that the same code has already passed, and it skips the mod loader's work on classes that no mod changes. On Fabric, it also saves the classes that mods do change, so they don't have to be changed again at every launch.
- **Models and textures.** Swiftboot combines block shapes faster and reuses shaders it has already prepared. On NeoForge and Forge, background tasks from other mods get less priority until Minecraft has loaded.
- **Windows DLL.** It speeds up Java's file checks, unpacks mod files faster and lets CPU cores load classes without waiting for each other.

</details>

## Faster resource reloads

Reloading resources with F3+T takes about half the time in Better MC 4 and All Of Create.

<div align="center">

<img src="docs/reload.png" width="620" alt="Seconds to reload resources in 2 modpacks, without and with Swiftboot">

</div>

<details>
<summary>How I measured startup and resource reload times</summary>

I tested on Windows with a Ryzen 5 3600X. For each pack, I timed the first launch with Swiftboot and one later launch, and compared them to earlier runs without it.

The times end when the main menu shows. In the NeoForge and Forge packs, models and textures kept loading behind the menu for another 3 to 11 seconds.

These times include the Windows DLL. On other systems, Swiftboot runs without it and saves less time.

I used ModernFix with and without Swiftboot, except in Cobblemon Official, where I added both mods together. Smaller packs gain less.

For resource reloads, I joined a world in each pack and timed one reload.

</details>

## Compatibility

Swiftboot enables dynamic resources in ModernFix unless you've already set the option yourself.

You can remove Swiftboot at any time without affecting your worlds.

**Linux.** Swiftboot should work on Linux without the DLL, but I haven't tested it there yet.

**Windows DLL.** On 64-bit Windows with an Intel or AMD processor, Swiftboot unpacks a small DLL into `.cache/swiftboot` in your game folder. It's written in [Rust](native) and speeds up how Java reads files. It uses code from [these projects](native/THIRD-PARTY.txt).

**Internet access.** Some mods download small files while Minecraft starts, and the game waits for them. Swiftboot starts these downloads earlier:

- **Xaero's maps:** their version and supporter lists from `data.chocolateminecraft.com`, unless you've turned off internet access in Xaero's settings.
- **On Fabric:** Swiftboot repeats some small downloads from the last launch, such as update checks, and keeps the answers until the mods ask for them. It skips downloads that use a login, cookies or a proxy, and addresses with extra data after a `?`. The list is in `.cache/swiftboot/requests.txt` and starts over when you change your mods.

Swiftboot makes no other internet requests.

## Code signing policy

**Status.** The Windows DLL, `swiftboot_native.dll`, isn't signed yet. I plan to apply to SignPath Foundation, which signs open source projects for free. Once it signs the DLL, this applies:

Free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org)

**Builds and approval.** [GitHub Actions](https://github.com/Coldobird/swiftboot/blob/main/.github/workflows/build.yml) builds the DLL from source for each release. [Coldobird](https://github.com/Coldobird) is the only committer, reviewer and approver, and will approve each signing by hand.

**Privacy.** This program will not transfer any information to other networked systems unless specifically requested by the user or the person installing or operating it, except for the downloads described under [Internet access](#compatibility).

## Settings

<details>
<summary>Startup settings</summary>

On NeoForge and Forge, open the mod list in Minecraft, pick Swiftboot and click **Config**, or edit `config/swiftboot.properties`. On Fabric, edit the file. Changes apply the next time you start Minecraft.

- `skipRepeatedCodeChecks=true` skips Java's checks of the mods' code if Minecraft has already started once with the same mods. Set it to `false` to check at every launch.
- `showMenuEarly=true` shows the main menu while textures and models are still loading. You can already use the menus. If you join a world or server before everything is loaded, the loading screen comes back for a few seconds. If the game crashes while loading, Swiftboot turns this off until you change your mods. Set it to `false` to always wait.
- `useWindowsDll=true` uses the DLL described under [Compatibility](#compatibility). Set it to `false` if Minecraft crashes right after you start it. Everything else in Swiftboot still works.
- `showStartTimer=false` is the default. Set it to `true` to see on the loading screen how long the start has taken so far, and the total in the main menu for 15 seconds. It counts from when Java started.

</details>

<details>
<summary>Optional Java arguments</summary>

These Java arguments shave a few more seconds off startup. Java reads them before any mod loads, so you'll need to add them yourself in your launcher.

```text
-XX:+UnlockExperimentalVMOptions -XX:SymbolTableSize=2097152 -XX:StringTableSize=1048576
```

To launch once without Swiftboot, add `-Dswiftboot.disable=true` on NeoForge and Forge, or `-Dfabric.debug.disableModIds=swiftboot` on Fabric Loader 0.16.10 and newer.

</details>

## Reporting a problem

[Open an issue](../../issues) and attach `logs/swiftboot.log` from your game folder. If Minecraft didn't finish loading or Java crashed, and you've started it again since, attach `logs/swiftboot-unfinished.log` too. On NeoForge and Forge, **Copy report** in Swiftboot's settings copies both.

The log lists the startup steps, your settings, versions, graphics card and the DLLs loaded into Minecraft. It leaves out your user name, folder paths, launch arguments and login. It stays on your computer unless you share it.

## Building

<details>
<summary>Build Swiftboot from source</summary>

Run `./gradlew build` with JDK 21, plus JDK 17 for Minecraft 1.20.1. For the Windows DLL, build [native](native/README.md) first.

The jars are in the `build/release` folder of `neoforge`, `forge`, `fabric` (1.21.1) and `fabric-1.20.1`.

</details>

## Support

[GitHub Sponsors](https://github.com/sponsors/Coldobird) or Pix (chave aleatória): `f112d41c-a70d-4209-a8ad-6cb607387810`

## License

[LGPL-3.0](LICENSE). You can include Swiftboot in modpacks.

Much of Swiftboot's code was written with AI help.

Not affiliated with Mojang, Microsoft or ModernFix.
