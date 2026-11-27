# Gallito's color themes

A theme gives Gallito other colors without changing his clips. A JSON file here maps each of today's colors to a new
one, and `tools/recolor_theme.py` writes a recolored copy of every clip (same file names) and of his disc color
(`app_colors.json`) into the theme's `output` folder, and a recolored copy of his two pictures (the launcher icon and
the splash icon) into its `pictures_output` folder. Shapes, moods and timing stay the same.

```
python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json                # into the theme's folders
python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json --check        # only check the theme
python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json --out /tmp/look
```

Run it again after `build.py` changes a clip: it rewrites the whole set and removes the copy of a clip the app no
longer has.

## Themes

| Theme | What it is | Where it goes |
|---|---|---|

A release build has no `app/src/debug` folder, so it always shows his own colors and carries no orange file.

## Making a theme

1. Copy `orange.json` and give it a new `name`, `output` and `pictures_output`.
2. Change each `new` color; `where` says which parts use it. Leave `old` as it is: it is today's color in the clips.
3. A part that shares its color with another part but needs its own goes in `parts`, found by the start of its layer
   name. (The sweat drops and joy tears share the light tail feather's color, so they get their own there.)
4. `app_colors` gives the app color of the same name its new value: the disc behind him, `gallito_disc`.
5. Run with `--check`. The tool lists every color in the clips that the theme does not map, and writes nothing until
   all of them are mapped, so no part keeps an old color.

To offer a new theme in the app, add it to `GallitoColors` (`core/.../model/app/AppSettings.kt`), to the chips of
Developer options (`DevToolsSection.kt`) and to the folders of `GallitoColorFiles.kt`.

Gallito's rules stay the same in any theme: the same moods and motions; tears and sweat still read as water; his body
stays readable on his disc and on the screen color (`#FFF6F1`), at a contrast of at least 3 to 1.
