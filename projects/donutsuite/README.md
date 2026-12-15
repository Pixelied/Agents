# Donut Suite — Minecraft 26.3 source port

This project contains the independently authored integration host for a private,
source-level Corz and Gooba migration. It targets Minecraft **26.3**, **Java 25**,
Fabric Loader **0.20.1**, and Fabric API **0.169.4+26.3**. Mod Menu **21.0.3** is
supported. The earlier 0.2.0 approximate miners, builder, scanners and command
macros have been removed from the host.

## What is in this repository

The public code provides the module-provider interface, searchable click GUI,
typed setting editors, keyboard and mouse binds, presets, atomic configuration
storage, recovery from damaged configuration files, and control-conflict
arbitration. A provider supplies its original module objects and rendering hooks.
The host does not pretend to supply those algorithms when the provider is absent.

Version 0.4 adds a generic master-module owner. Providers can group related
implementations after registration, while keeping the original objects, typed
lookups, callbacks and settings. Each group appears once in the interface and
owns one keybind. Its modes can select one implementation or several compatible
ones; changing a mode releases previous controls before starting the new sources.

Version 0.5.1 refines the Donut presentation with neutral near-black surfaces,
white text, restrained DonutSMP blue accents, compact module rows and text-based
category navigation. Pinned and active filters, collapsible setting groups and
live module status remain available. The provider can draw text and rounded
surfaces using its original renderer, and the original source appearance remains
selectable. Interface preferences are stored separately from module settings.
This revision changes presentation; it adds no new automation engines or claims
of original-module feature parity.

The supplied original clients and their adapted Java, shaders, textures and fonts
remain private. Both original archives declare All-Rights-Reserved. The public
MIT license covers this independently authored host only. See
[source policy](porting/SOURCE_POLICY.md) and
[feature-parity ledger](porting/feature-parity.json).

**A public CI artifact is named `Donut Suite Host` and contains no original source
providers. It is not the complete playable source port.** The private build uses
the same host with the permitted private source overlay and produces the separate
installable `Donut Suite` artifact.

## Build

Use JDK 25 and Gradle 9.8.2:

```sh
gradle --no-daemon clean build
python3 ci/verify_jar.py
python3 ci/check_parity.py porting/feature-parity.json
```

To compile a locally supplied private source overlay:

```sh
gradle --no-daemon -PdonutsuitePrivatePort=/absolute/path/to/private-port -Pmod_version=0.5.1-source-port clean build
```

The overlay contains `src/main/java`, `src/main/resources`, a
`META-INF/services/com.donutsuite.core.ModuleProvider` service registration and
required `donutsuite*.mixins.json` configurations. The build includes these
resources and mixins automatically. Normal builds exclude private client test
classes and never install a client gametest entrypoint.

Private composite binaries and source JARs must not be published as public
repository or Actions artifacts. Keep the private overlay outside this checkout.

## Interface and configuration

Open the interface with **Right Shift**, or use **Mods → Donut Suite → Configure**
in Mod Menu. Search filters modules and their settings; categories remain
searchable. Settings preserve the original value types, ranges, options,
visibility conditions, action buttons and extra persisted state supplied by the
provider. Dedicated editors handle numbers, colors, ranges, JSON, lists and
keyboard or mouse binds. Large setting collections scroll and reflow with window
size; custom source panels can be opened through the same interface.

Change the GUI shortcut in **Options → Controls → Key Binds → Donut Suite**.
The footer shows its current binding and opens the native editor when clicked.
Queued GUI presses are drained while another screen owns input, so typing in an
editor or capturing a new binding does not open another copy of the interface.
Ctrl/Cmd+F focuses search. Pins, collapsed groups, the last selected module and
Donut/original appearance persist with the configuration and presets. Loading a
legacy preset without interface metadata leaves those preferences intact.

Grouped modules remain searchable by their former names and IDs. A mode shows
its applicable original settings, with live bindings to the source owners. The
item-list editor searches registry names and IDs, displays actual item models,
and supports selected-only view, keyboard navigation and scrolling. Changes stay
in a draft until Apply; Cancel preserves the existing selection.

Providers can supply their original theme effects through the generic `GuiTheme`
interface. The host and its editor screens share the `ThemedScreen` marker, and
dynamic palette choices remain connected to the source controls. Native module
bindings can synchronize both ways, including source actions that reserve a key
or limit a toggle to particular container screens.

Configuration is saved under `config/donutsuite.json`, with the previous valid
snapshot in `config/donutsuite.json.bak`. Named presets live in
`config/donutsuite/presets/`. Unknown metadata is retained so opening a different
provider set does not silently erase its settings. A damaged current file can
recover from the backup; two invalid files produce a visible error and block
destructive automatic saving.

Schema 3 retains source entries alongside the master entry. Loading an older
configuration migrates active methods and the selected original keybind into
the group; when a master entry exists, its selection, settings and enabled state
take precedence. Original source extra data and unknown fields remain durable.
Applying a preset releases active workflows before changing their settings.

Original providers declare which controls they own. Starting a conflicting
automation disables the previous owner before the next starts. Source adapters
also route internal module activation through this arbitration. Explicit source
workflows, such as builder-delegated mining and idle area selection with Freecam,
can declare narrow exceptions. Private inventory restoration can delay a new
owner until pending swaps are finished.

## Verification

`gradle build` runs the independent atomic persistence, interface preservation
and master-module regressions. Public CI also
validates JAR metadata and the parity-ledger structure, then starts the host,
opens its actual Mod Menu configuration screen and captures it under separate
OpenGL and Vulkan jobs, then exercises native GUI shortcut rebinding and
options persistence in a controlled world. Each graphics job checks the backend Minecraft actually
selected; a requested backend that silently falls back does not count as a pass.

The private source tests exercise real integrated Minecraft worlds, original
automation code, inventory interactions and rendering passes. Their results are
reported separately from the public host CI. Passing compilation or registering
a module does not establish behavioral parity. The ledger distinguishes source
review, compilation, controlled behavior, graphics backend and live-server
evidence. `check_parity.py --release` deliberately rejects any required row that
has not met its complete verification requirements.

Linux software-renderer results do not establish Apple Silicon driver behavior.
Controlled server menus do not establish current DonutSMP layouts, transaction
acceptance or proceeds. The private delivery report records those limits along
with the exact tested source and artifact checksums.
