"""Copy the designers' 2D shapes of Gallito into the pipeline's own source file.

What this file does: it reads the designers' Gallito files (Lottie JSON from their Figma plugin) and writes every
drawn shape as cubic paths in canvas pixels of the full-body drawing (1000 x 1000), with its color, to
gallito3d/model/designers_rest.json. The body's shapes are taken at the first frame of the full-body file (the rest
pose). A shape that only some files have (a tear, the thought bubble, the question mark) is taken at the frame where it
shows biggest and most opaque, so it is at full size. Shapes of the avatar files (Gallito in his disc, 2000 x 1500)
are brought back to the full-body canvas. Hidden shapes (closed eyes, happy arches, curled wings) are written too.

How it fits: run it by hand when the designers change their files:
    python3 gallito3d/tools/extract_designers.py
The 3D model (model/gallito.py) takes its outlines and colors from the file it writes.
"""
import glob
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from lottie_reader import ID, Comp, Prop, apply, mul, path_at  # noqa: E402

RAW = os.path.normpath(os.path.join(HERE, '..', 'designers'))
OUT = os.path.normpath(os.path.join(HERE, '..', 'model', 'designers_rest.json'))

# The full-body file whose first frame is the rest pose, and the avatar file whose first frame is the rest pose of
# the avatar rig (it has a few shapes of its own, such as a second lower lid).
REST_FILE = 'gallito_emotion_happy_start.json'
AVATAR_REST_FILE = 'gallito_avatar_idle_loop.json'

# The avatar canvas holds the full-body drawing at this scale and move (the same in every avatar file).
AVATAR_SCALE = 1.5441
AVATAR_MOVE = (200.9412, 27.2206)


def shape_units(comp, items, matrix, frame, name, found):
    """Walks shape items at [frame]; each fill gives one shape (name, color, paths in canvas pixels)."""
    paths = []
    for item in items:
        kind = item['ty']
        if kind == 'sh':
            paths.append(carry(path_at(item['ks'], frame), matrix))
        elif kind == 'gr':
            group_matrix = matrix
            transforms = [x for x in item['it'] if x['ty'] == 'tr']
            if transforms:
                group_matrix = mul(matrix, comp.tr(transforms[0]).matrix(frame))
            inner = [x for x in item['it'] if x['ty'] != 'tr']
            paths.extend(shape_units(comp, inner, group_matrix, frame, name + '>' + item.get('nm', ''), found))
        elif kind == 'fl':
            color = Prop(item['c']).at(frame)[:3]
            if paths:
                found.append({'name': name, 'color': '#%02x%02x%02x' % tuple(int(round(v * 255)) for v in color),
                              'even_odd': item.get('r') == 2, 'paths': list(paths)})
    return paths


def carry(path, matrix):
    """A Lottie path carried into canvas pixels (rounded)."""
    a, b, c, d, tx, ty = matrix
    return {'v': [[round(a * p[0] + b * p[1] + tx, 2), round(c * p[0] + d * p[1] + ty, 2)] for p in path['v']],
            'i': [[round(a * p[0] + b * p[1], 2), round(c * p[0] + d * p[1], 2)] for p in path['i']],
            'o': [[round(a * p[0] + b * p[1], 2), round(c * p[0] + d * p[1], 2)] for p in path['o']],
            'c': bool(path.get('c', False))}


def shape_layers(comp, frame):
    """Every shape layer of [comp] (root and precompositions) with its canvas matrix and opacity at [frame]."""
    result = []

    def walk(layers, outer, alpha):
        by_index = {layer['ind']: layer for layer in layers}
        for layer in layers:
            matrix = mul(outer, comp.layer_matrix(layer, by_index, frame))
            opacity = alpha * comp.tr(layer['ks']).opacity(frame)
            if layer['ty'] == 4:
                result.append((layer, matrix, opacity))
            elif layer['ty'] == 0 and layer['refId'] in comp.assets:
                walk(comp.assets[layer['refId']], matrix, opacity)

    walk(comp.d['layers'], ID, 1.0)
    return result


def to_full_body(matrix):
    """An avatar canvas matrix brought back to the full-body canvas."""
    back = (1.0 / AVATAR_SCALE, 0.0, 0.0, 1.0 / AVATAR_SCALE, -AVATAR_MOVE[0] / AVATAR_SCALE,
            -AVATAR_MOVE[1] / AVATAR_SCALE)
    return mul(back, matrix)


def main():
    shapes = {}
    sources = {}
    # The rest pose: every shape of the full-body file at its first frame.
    rest = Comp(os.path.join(RAW, REST_FILE))
    for layer, matrix, opacity in shape_layers(rest, 0.0):
        found = []
        shape_units(rest, layer.get('shapes', []), matrix, 0.0, layer['nm'], found)
        for shape in found:
            if shape['name'] not in shapes:
                shapes[shape['name']] = shape
                sources[shape['name']] = (REST_FILE, 0)
    # The avatar rig's own shapes, at its rest pose, brought back to the full-body canvas.
    avatar_rest = Comp(os.path.join(RAW, AVATAR_REST_FILE))
    for layer, matrix, opacity in shape_layers(avatar_rest, 0.0):
        found = []
        shape_units(avatar_rest, layer.get('shapes', []), to_full_body(matrix), 0.0, layer['nm'], found)
        for shape in found:
            if shape['name'] not in shapes and not shape['name'].startswith('av_'):
                shapes[shape['name']] = shape
                sources[shape['name']] = (AVATAR_REST_FILE, 0)
    # The other files: each shape not seen yet, at the frame where it shows biggest and most opaque.
    for path in sorted(glob.glob(os.path.join(RAW, 'gallito_*.json'))):
        comp = Comp(path)
        avatar = comp.w == 2000
        best = {}
        frame = 0.0
        while frame < comp.op - comp.ip:
            for layer, matrix, opacity in shape_layers(comp, comp.ip + frame):
                name = layer['nm']
                if name in shapes or name.startswith('av_'):
                    continue
                size = abs(matrix[0] * matrix[3] - matrix[1] * matrix[2]) * opacity
                if name not in best or size > best[name][0] + 1e-9:
                    best[name] = (size, comp.ip + frame, layer, matrix)
            frame += 2.0
        for name, (size, at, layer, matrix) in sorted(best.items()):
            if size <= 0:
                continue
            if avatar:
                matrix = to_full_body(matrix)
            found = []
            shape_units(comp, layer.get('shapes', []), matrix, at, name, found)
            for shape in found:
                if shape['name'] not in shapes:
                    shapes[shape['name']] = shape
                    sources[shape['name']] = (os.path.basename(path), at)
    result = {'canvas': [1000, 1000],
              'note': 'Extracted from the designers files by tools/extract_designers.py; canvas pixels of the '
                      'full-body drawing.',
              'shapes': []}
    for name, shape in shapes.items():
        shape['source'] = '%s frame %g' % sources[name]
        result['shapes'].append(shape)
    with open(OUT, 'w') as handle:
        json.dump(result, handle, indent=1)
    print('wrote %d shapes to %s' % (len(shapes), OUT))


if __name__ == '__main__':
    main()
