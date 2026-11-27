"""Recolor Gallito: write a copy of his clips and icons in the colors of a theme.

What this file does: it reads a theme (a JSON file in gallito3d/themes/ that gives each of today's Gallito colors its
new color), then writes a recolored copy of every clip the app plays (app/src/main/res/raw/gallito_*.json, the guide's
rig included) with the same file names, and the theme's app colors (the disc behind him) as app_colors.json, into the
theme's "output" folder. When the theme names a "pictures_output" folder, it also writes a recolored copy of his two
pictures there (the launcher icon's foreground and the splash icon of app/src/main/res/drawable). Only the colors
change; every shape, bone and frame stays byte for byte the same. If a clip or a picture uses a color the theme does
not map, the tool says which and writes nothing, so no part keeps an old color.

    python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json             # into the theme's folders
    python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json --out DIR   # the clips into another folder
    python3 gallito3d/tools/recolor_theme.py gallito3d/themes/orange.json --check     # only check the theme

How it fits: it runs after gallito3d/build.py (which writes the clips in today's colors) and changes nothing that
build.py wrote. The orange theme's output is app/src/debug/assets/gallito_orange, which a debug build opens in place
of res/raw when Developer options say "Orange" (GallitoColorFiles.kt). It needs only Python 3 (no library).
gallito3d/themes/README.md says how to make a theme.
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
CLIPS_FOLDER = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'raw')
PICTURES_FOLDER = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'drawable')
# Where the app names its colors: since the learner themes, a color is a theme color named in attrs_colors.xml (each
# theme_*.xml gives its value; the disc behind him is gallito_disc there); the few fixed ones stay in colors.xml.
APP_THEME_COLORS_FILE = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'values', 'attrs_colors.xml')
APP_COLORS_FILE = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'values', 'colors.xml')

# Gallito's pictures among the app's drawables: their colors are written out in the file, so they are recolored too.
# (The notification's large icon is the launcher foreground on the disc color, so it follows by itself.)
PICTURE_FILES = ['ic_launcher_foreground.xml', 'ic_splash_icon.xml']

# The name of the file, beside the clips, that holds the app colors the theme changes (for example the disc).
APP_COLORS_OUTPUT = 'app_colors.json'


class Theme:
    """A theme read from its JSON file.

    It holds [name], [colors] (today's color -> new color, both as "#RRGGBB" in capitals), [part_colors] (a list of
    (layer name start, today's color, new color) for a part that must differ from the rest of its color), [app_colors]
    (an app color name -> new color), [output] (the folder of the clips) and [pictures_output] (the folder of the
    pictures, or "" for none), both relative to the repository.
    """

    def __init__(self, path):
        with open(path, encoding='utf-8') as handle:
            data = json.load(handle)
        self.name = data['name']
        self.path = path
        self.output = data.get('output', '')
        self.pictures_output = data.get('pictures_output', '')
        self.colors = {}
        for entry in data['colors']:
            self.colors[normal_hex(entry['old'])] = normal_hex(entry['new'])
        self.part_colors = []
        for entry in data.get('parts', []):
            self.part_colors.append((entry['layer_starts_with'], normal_hex(entry['old']), normal_hex(entry['new'])))
        self.app_colors = {}
        for entry in data.get('app_colors', []):
            self.app_colors[entry['name']] = normal_hex(entry['new'])

    def new_color(self, old_hex, layer_name):
        """Gives the new color for [old_hex] in the layer named [layer_name], or None when the theme has none."""
        # A part rule wins over the general one: it is there because the part shares its color with another part.
        for layer_start, rule_old, rule_new in self.part_colors:
            if old_hex == rule_old and layer_name.startswith(layer_start):
                return rule_new
        if old_hex in self.colors:
            return self.colors[old_hex]
        return None


def normal_hex(text):
    """Gives a color written "#rrggbb" back as "#RRGGBB"; stops with a message for anything else."""
    if not re.fullmatch(r'#[0-9A-Fa-f]{6}', text):
        raise SystemExit('Not a color "#RRGGBB": ' + text)
    return text.upper()


def hex_from_lottie(channels):
    """Gives a Lottie color (red, green, blue from 0 to 1, then opacity) as "#RRGGBB"."""
    parts = []
    for value in channels[:3]:
        clamped = min(1.0, max(0.0, value))
        parts.append('%02X' % round(clamped * 255))
    return '#' + ''.join(parts)


def lottie_from_hex(hex_color, opacity):
    """Gives "#RRGGBB" as a Lottie color with [opacity] kept, rounded to 4 digits like the pipeline's writer."""
    channels = []
    for start in (1, 3, 5):
        channels.append(round(int(hex_color[start:start + 2], 16) / 255.0, 4))
    channels.append(opacity)
    return channels


def recolor_items(items, layer_name, theme, missing, where):
    """Recolors the fills and strokes in a list of Lottie shape items, groups included, in place.

    It takes the [items], the [layer_name] they belong to, the [theme], a [missing] dictionary that collects each
    color the theme lacks (color -> set of places) and [where] (the file name, for that list). It gives back nothing.
    """
    for item in items:
        kind = item.get('ty')
        if kind == 'gr':
            recolor_items(item.get('it', []), layer_name, theme, missing, where)
        elif kind == 'fl' or kind == 'st':
            recolor_property(item['c'], layer_name, theme, missing, where)
        elif kind == 'gf' or kind == 'gs':
            # A gradient has many colors in one list; the app's engine does not draw one, so none should be here.
            missing.setdefault('gradient', set()).add(where + ' ' + layer_name)


def recolor_property(color, layer_name, theme, missing, where):
    """Recolors one Lottie color property in place: a still color ("a" 0) or each keyframe of an animated one."""
    if color.get('a') == 1:
        values = []
        for keyframe in color['k']:
            for key in ('s', 'e'):
                if key in keyframe:
                    values.append(keyframe[key])
    else:
        values = [color['k']]
    for channels in values:
        old_hex = hex_from_lottie(channels)
        new_hex = theme.new_color(old_hex, layer_name)
        if new_hex is None:
            missing.setdefault(old_hex, set()).add(where + ' ' + layer_name)
            continue
        if new_hex == old_hex:
            # A color the theme keeps is left exactly as written (some are written with fewer digits).
            continue
        opacity = 1
        if len(channels) > 3:
            opacity = channels[3]
        channels[:] = lottie_from_hex(new_hex, opacity)


def recolor_clip(text, theme, missing, where):
    """Gives the text of a clip file recolored by the [theme]; colors it lacks go to [missing]."""
    document = json.loads(text)
    layer_lists = [document.get('layers', [])]
    for asset in document.get('assets', []):
        layer_lists.append(asset.get('layers', []))
    for layers in layer_lists:
        for layer in layers:
            recolor_items(layer.get('shapes', []), layer.get('nm', ''), theme, missing, where)
    # The same separators as the pipeline's writer, so nothing but the colors differs from the file read.
    return json.dumps(document, separators=(',', ':'))


def recolor_picture(text, theme, missing, where, source_name):
    """Gives the text of a vector drawable recolored by the [theme], with a new first comment saying where it is from.
    """

    def replace(match):
        old_hex = normal_hex(match.group(2))
        new_hex = theme.new_color(old_hex, '')
        if new_hex is None:
            missing.setdefault(old_hex, set()).add(where)
            return match.group(0)
        return match.group(1) + new_hex + match.group(3)

    recolored = re.sub(r'(android:fillColor=")(#[0-9A-Fa-f]{6})(")', replace, text)
    # The original comment describes the picture in today's colors; this copy says what it is and how it is made.
    comment = ('<!--\n  ' + source_name + ': Gallito\'s picture in the "' + theme.name + '" theme, written by '
               'gallito3d/tools/recolor_theme.py from app/src/main/res/drawable/' + source_name + ' and\n  '
               + theme_path_for_comment(theme) + '. Do not change it by hand: change the theme or the original, '
               'then run the tool again.\n-->')
    return re.sub(r'<!--.*?-->', lambda match: comment, recolored, count=1, flags=re.DOTALL)


def theme_path_for_comment(theme):
    """Gives the theme file's path relative to the repository, for the comments of the files written."""
    return os.path.relpath(os.path.abspath(theme.path), ROOT).replace(os.sep, '/')


def app_colors_json(theme, missing):
    """
    Gives the text of app_colors.json (app color name -> "#RRGGBB"); a name the app lacks goes to [missing]. A name is
    the app's when attrs_colors.xml names it as a theme color, or colors.xml as a fixed color.
    """
    with open(APP_THEME_COLORS_FILE, encoding='utf-8') as handle:
        theme_colors = handle.read()
    with open(APP_COLORS_FILE, encoding='utf-8') as handle:
        fixed_colors = handle.read()
    for name in sorted(theme.app_colors):
        named_in_themes = ('<attr name="' + name + '" format="color"') in theme_colors
        named_as_fixed = ('<color name="' + name + '">') in fixed_colors
        if not named_in_themes and not named_as_fixed:
            missing.setdefault('app color ' + name, set()).add('values/attrs_colors.xml or values/colors.xml')
    return json.dumps(theme.app_colors, indent=2, sort_keys=True) + '\n'


def write_text(path, text):
    """Writes [text] to the file at [path], making its folder when needed."""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as handle:
        handle.write(text)


def main():
    arguments = sys.argv[1:]
    if not arguments or arguments[0].startswith('-'):
        raise SystemExit(__doc__)
    theme = Theme(arguments[0])
    check_only = '--check' in arguments
    output = theme.output
    if '--out' in arguments:
        output = arguments[arguments.index('--out') + 1]
    if not check_only and not output:
        raise SystemExit('The theme names no "output" folder; give one with --out.')
    output = os.path.join(ROOT, output)

    # Step 1: recolor everything in memory, collecting each color the theme lacks.
    missing = {}
    clips = {}
    clip_names = []
    for name in sorted(os.listdir(CLIPS_FOLDER)):
        if name.startswith('gallito_') and name.endswith('.json'):
            clip_names.append(name)
    for name in clip_names:
        with open(os.path.join(CLIPS_FOLDER, name), encoding='utf-8') as handle:
            clips[name] = recolor_clip(handle.read(), theme, missing, name)
    clips[APP_COLORS_OUTPUT] = app_colors_json(theme, missing)
    pictures = {}
    for name in PICTURE_FILES:
        with open(os.path.join(PICTURES_FOLDER, name), encoding='utf-8') as handle:
            pictures[name] = recolor_picture(handle.read(), theme, missing, name, name)

    # Step 2: a color without a new one stops the tool before anything is written, so no part keeps an old color.
    if missing:
        print('The theme "%s" has no new color for:' % theme.name)
        for old_hex in sorted(missing):
            places = sorted(missing[old_hex])
            print('  %s  in %s%s' % (old_hex, ', '.join(places[:4]), ' ...' if len(places) > 4 else ''))
        sys.exit(1)
    if check_only:
        print('The theme "%s" maps every color of %d clips and %d pictures.' % (
            theme.name, len(clip_names), len(PICTURE_FILES)))
        return

    # Step 3: remove the theme's copy of a clip the app no longer has, then write the clips and the app colors.
    if os.path.isdir(output):
        for name in os.listdir(output):
            if name.startswith('gallito_') and name.endswith('.json') and name not in clip_names:
                os.remove(os.path.join(output, name))
    for name in sorted(clips):
        write_text(os.path.join(output, name), clips[name])
    print('Wrote the "%s" theme: %d clips and its app colors, into %s' % (
        theme.name, len(clip_names), os.path.relpath(output, ROOT)))

    # Step 4: the pictures, when the theme names a folder for them.
    if theme.pictures_output:
        pictures_output = os.path.join(ROOT, theme.pictures_output)
        for name in sorted(pictures):
            write_text(os.path.join(pictures_output, name), pictures[name])
        print('Wrote its %d pictures into %s' % (len(pictures), theme.pictures_output))


if __name__ == '__main__':
    main()
