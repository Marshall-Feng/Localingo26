"""The designers' clips as a source of motion: their keyframes, read at any frame.

What this file does: a DesignersClip reads one of the designers' Gallito files (their 2D Lottie animation) and answers
two kinds of questions at any frame:
- value(): the value of one animated property of one of their bones or groups ("body_lean" rotation, the "lid_L_move"
  group's position), with their own timing and easing. The re-targeting (model/retarget.py) turns these values into
  poses of the 3D rig, so a rebuilt clip keeps their acting.
- world(): where one of their layers is on the canvas (an affine map, in pixels of the full-body canvas) and how
  opaque it is. Effects that are not part of Gallito's body (a thought cloud, a tear, a question mark) are brought into
  the 3D scene with it (parts.Imported).

Avatar files (Gallito in his disc, 2000 x 1500) are brought back to the full-body canvas, so every answer is in the
same pixels as the 3D model.

How it fits: the clips (clips/*.py) open the designers' file they rebuild; retarget.py and parts.Imported read it.
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'tools'))
from lottie_reader import ID, Comp, Prop, mul  # noqa: E402

# The designers' original files, kept in the pipeline (the app's res/raw holds the rebuilt clips).
RAW = os.path.normpath(os.path.join(HERE, '..', 'designers'))

# The avatar canvas holds the full-body drawing at this scale and move (the same in every avatar file).
AVATAR_SCALE = 1.5441
AVATAR_MOVE = (200.9412, 27.2206)
BACK_TO_FULL_BODY = (1.0 / AVATAR_SCALE, 0.0, 0.0, 1.0 / AVATAR_SCALE, -AVATAR_MOVE[0] / AVATAR_SCALE,
                     -AVATAR_MOVE[1] / AVATAR_SCALE)


class DesignersClip:
    """One of the designers' files, named like "avatar_wave" (res/raw/gallito_avatar_wave.json), or a full [path]."""

    def __init__(self, name, path=None):
        if path is None:
            path = os.path.join(RAW, 'gallito_%s.json' % name)
        self.name = name
        self.path = path
        self.comp = Comp(path)
        self.avatar = self.comp.w == 2000
        self.frames = self.comp.op - self.comp.ip
        # Every layer by name, with the list of layers it lives in (the first one found wins).
        self.layers = {}
        self.layer_lists = {}
        self.add_layers(self.comp.d['layers'])
        for layers in self.comp.assets.values():
            self.add_layers(layers)

    def add_layers(self, layers):
        """Remembers the layers of one composition by name."""
        for layer in layers:
            if layer['nm'] not in self.layers:
                self.layers[layer['nm']] = layer
                self.layer_lists[layer['nm']] = layers

    def has(self, name):
        """True when the file has a layer named [name]."""
        return name in self.layers

    def property_of(self, layer_name, group_name, key):
        """The Lottie property [key] ("p", "s", "r", "o", "a") of a layer, or of a group inside it (by group name), or
        None. A split position is given as a pair of properties."""
        layer = self.layers.get(layer_name)
        if layer is None:
            return None
        if group_name is None:
            transform = layer['ks']
        else:
            transform = find_group_transform(layer.get('shapes', []), group_name)
            if transform is None:
                return None
        return transform.get(key)

    def value(self, layer_name, key, frame, group_name=None):
        """The value (a list of numbers) of a property at [frame], or None when the file does not have it."""
        prop = self.property_of(layer_name, group_name, key)
        if prop is None:
            return None
        frame = self.comp.ip + frame
        if isinstance(prop, dict) and prop.get('s') is True:
            return [Prop(prop['x']).at(frame)[0], Prop(prop['y']).at(frame)[0]]
        return list(Prop(prop).at(frame))

    def is_animated(self, layer_name, key, group_name=None):
        """True when the property changes during the clip."""
        prop = self.property_of(layer_name, group_name, key)
        if not isinstance(prop, dict):
            return False
        if prop.get('s') is True:
            return prop['x'].get('a') == 1 or prop['y'].get('a') == 1
        return prop.get('a') == 1

    def fill_opacity(self, layer_name, frame):
        """The opacity (0 to 1) of a layer's first fill at [frame] (1 when it has none)."""
        layer = self.layers.get(layer_name)
        if layer is None:
            return 1.0
        fill = find_fill(layer.get('shapes', []))
        if fill is None:
            return 1.0
        return Prop(fill['o']).at(self.comp.ip + frame)[0] / 100.0

    def world(self, layer_name, frame):
        """(matrix, opacity) of a layer at [frame]: its affine map from its own space to the full-body canvas, and
        its opacity times that of the compositions around it (0 outside its in and out points)."""
        result = self.find_world(self.comp.d['layers'], layer_name, self.comp.ip + frame, ID, 1.0)
        if result is None:
            raise KeyError('the designers file %s has no layer %s' % (self.name, layer_name))
        matrix, opacity = result
        if self.avatar:
            matrix = mul(BACK_TO_FULL_BODY, matrix)
        return matrix, opacity

    def find_world(self, layers, name, frame, outer, alpha):
        """Searches [layers] and the compositions they hold for the layer [name]."""
        by_index = {layer['ind']: layer for layer in layers}
        for layer in layers:
            if layer['nm'] == name:
                matrix = mul(outer, self.comp.layer_matrix(layer, by_index, frame))
                opacity = alpha * self.comp.tr(layer['ks']).opacity(frame)
                # A layer shows from its in point to just before its out point; the app shows a clip's last frame as
                # the moment just before the clip's out point, so a layer that lasts to the end shows there too.
                last = frame >= self.comp.op and layer['op'] >= self.comp.op
                if frame < layer['ip'] or (frame >= layer['op'] and not last):
                    opacity = 0.0
                return matrix, opacity
        for layer in layers:
            if layer['ty'] == 0 and layer['refId'] in self.comp.assets:
                matrix = mul(outer, self.comp.layer_matrix(layer, by_index, frame))
                opacity = alpha * self.comp.tr(layer['ks']).opacity(frame)
                found = self.find_world(self.comp.assets[layer['refId']], name, frame, matrix, opacity)
                if found is not None:
                    return found
        return None

    def group_shapes(self, layer_name, group_name, frame=0.0):
        """The shapes inside the group [group_name] of a layer, on the full-body canvas at [frame] (the layer's place
        and every group transform down to the shapes): a list of (paths, color, opacity), one per fill, the one drawn
        first (the lowest) first, and the canvas point of the group's own pivot (its anchor)."""
        layer = self.layers[layer_name]
        world, opacity = self.world(layer_name, frame)
        found = []
        pivot = [None]
        find_group_shapes(self.comp, layer.get('shapes', []), group_name, world, self.comp.ip + frame, False, found,
                          pivot)
        # A Lottie file lists the shape drawn on top first: turn the list around, so the lowest comes first.
        found.reverse()
        return found, pivot[0]

    def local_paths(self, layer_name, frame=0.0):
        """The paths of a shape layer in the layer's own space, with its groups' transforms at [frame] applied, and
        its fill color ("#rrggbb")."""
        layer = self.layers[layer_name]
        paths = []
        color = ['#000000']
        collect_paths(self.comp, layer.get('shapes', []), ID, self.comp.ip + frame, paths, color)
        return paths, color[0]


def find_group_transform(items, group_name):
    """The transform item ("tr") of the group named [group_name] among shape [items] (searched inside groups too)."""
    for item in items:
        if item['ty'] != 'gr':
            continue
        if item.get('nm') == group_name:
            for inner in item['it']:
                if inner['ty'] == 'tr':
                    return inner
            return None
        found = find_group_transform(item['it'], group_name)
        if found is not None:
            return found
    return None


def find_group_shapes(comp, items, group_name, matrix, frame, inside, found, pivot):
    """Walks shape [items] under [matrix]; once inside the group named [group_name], each fill gives one entry of
    [found] (paths on the canvas, color, the fill's opacity from 0 to 1), in the file's order (the top one first).
    pivot[0] becomes the canvas point of that group's anchor."""
    paths = []
    for item in items:
        if item['ty'] == 'gr':
            transforms = [x for x in item['it'] if x['ty'] == 'tr']
            group_matrix = matrix
            if transforms:
                group_matrix = mul(matrix, comp.tr(transforms[0]).matrix(frame))
            now_inside = inside or item.get('nm') == group_name
            if item.get('nm') == group_name and transforms:
                anchor = comp.tr(transforms[0]).a
                point = [0.0, 0.0]
                if anchor is not None:
                    point = anchor.at(frame)
                a, b, c, d, tx, ty = group_matrix
                pivot[0] = (a * point[0] + b * point[1] + tx, c * point[0] + d * point[1] + ty)
            find_group_shapes(comp, [x for x in item['it'] if x['ty'] != 'tr'], group_name, group_matrix, frame,
                              now_inside, found, pivot)
        elif item['ty'] == 'sh' and inside:
            from lottie_reader import path_at
            path = path_at(item['ks'], frame)
            a, b, c, d, tx, ty = matrix
            paths.append({'v': [[a * p[0] + b * p[1] + tx, c * p[0] + d * p[1] + ty] for p in path['v']],
                          'i': [[a * p[0] + b * p[1], c * p[0] + d * p[1]] for p in path['i']],
                          'o': [[a * p[0] + b * p[1], c * p[0] + d * p[1]] for p in path['o']],
                          'c': bool(path.get('c', False))})
        elif item['ty'] == 'fl' and inside and paths:
            value = Prop(item['c']).at(frame)[:3]
            fill_opacity = 1.0
            if 'o' in item:
                fill_opacity = Prop(item['o']).at(frame)[0] / 100.0
            found.append((list(paths), '#%02x%02x%02x' % tuple(int(round(v * 255)) for v in value), fill_opacity))


def find_fill(items):
    """The first fill among shape [items] (searched inside groups too)."""
    for item in items:
        if item['ty'] == 'fl':
            return item
        if item['ty'] == 'gr':
            found = find_fill(item['it'])
            if found is not None:
                return found
    return None


def collect_paths(comp, items, matrix, frame, paths, color):
    """Adds the paths of shape [items] (groups' transforms applied) to [paths]; sets color[0] to the first fill."""
    from lottie_reader import path_at
    for item in items:
        if item['ty'] == 'sh':
            path = path_at(item['ks'], frame)
            a, b, c, d, tx, ty = matrix
            paths.append({'v': [[a * p[0] + b * p[1] + tx, c * p[0] + d * p[1] + ty] for p in path['v']],
                          'i': [[a * p[0] + b * p[1], c * p[0] + d * p[1]] for p in path['i']],
                          'o': [[a * p[0] + b * p[1], c * p[0] + d * p[1]] for p in path['o']],
                          'c': bool(path.get('c', False))})
        elif item['ty'] == 'gr':
            transforms = [x for x in item['it'] if x['ty'] == 'tr']
            group_matrix = matrix
            if transforms:
                group_matrix = mul(matrix, comp.tr(transforms[0]).matrix(frame))
            collect_paths(comp, [x for x in item['it'] if x['ty'] != 'tr'], group_matrix, frame, paths, color)
        elif item['ty'] == 'fl' and color[0] == '#000000':
            value = Prop(item['c']).at(frame)[:3]
            color[0] = '#%02x%02x%02x' % tuple(int(round(v * 255)) for v in value)


def matrix_scale(matrix):
    """The average scale of an affine map (the square root of its area factor)."""
    return math.sqrt(abs(matrix[0] * matrix[3] - matrix[1] * matrix[2]))
