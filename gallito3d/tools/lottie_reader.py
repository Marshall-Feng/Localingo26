"""Read a Gallito file (the Lottie subset the app plays) and draw any frame, the way the app's rig engine does.

What this file does: it is a Python copy of the app's rig engine (core/.../model/app/rig: RigFile.kt, RigEvaluator.kt,
RigMath.kt): the same features (bones, parts, groups, precompositions, masks, still or animated paths, skew) and the
same math, step by step. Comp(path).frame(t) gives the filled shapes of frame t, bottom first, and svg() writes them
as an SVG picture. Affine maps are tuples (a, b, c, d, tx, ty): a point (x, y) goes to (a x + b y + tx, c x + d y + ty).

How it fits: the pipeline reads the designers' files with it (engine/designers.py, tools/extract_designers.py), and
the preview and check tools draw files with it (tools/sheet.py, tools/check_engine.py, tools/check_seams.py).
check_engine.py compares it with the app's engine, frame by frame.

    python3 gallito3d/tools/lottie_reader.py file.json 12 frame.svg     # frame 12 of a file as SVG
"""
import json
import math
import sys

IDENTITY = (1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
ID = IDENTITY


def ease(x, x1, y1, x2, y2):
    """The eased progress for a linear progress x (0 to 1) on the cubic curve from (0, 0) to (1, 1) with the control
    points (x1, y1) and (x2, y2), as RigMath.kt's ease(): the curve's parameter is found by halving 40 times."""
    if x <= 0.0:
        return 0.0
    if x >= 1.0:
        return 1.0
    low = 0.0
    high = 1.0
    t = x
    for halving in range(40):
        t = (low + high) / 2
        curve_x = 3 * (1 - t) * (1 - t) * t * x1 + 3 * (1 - t) * t * t * x2 + t * t * t
        if curve_x < x:
            low = t
        else:
            high = t
    return 3 * (1 - t) * (1 - t) * t * y1 + 3 * (1 - t) * t * t * y2 + t * t * t


def numbers(value):
    """A number or a list of numbers, as a list of floats."""
    if isinstance(value, (int, float)):
        return [float(value)]
    return [float(item) for item in value]


class Prop:
    """An animated or still property of a Lottie file (a dict with "a" and "k"). at(frame) gives its value, a list of
    numbers, the way RigFile.kt's Prop.valueAt does."""

    def __init__(self, data):
        self.keys = []
        self.still = None
        if data.get('a') == 1:
            for key in data['k']:
                out_handle = key.get('o')
                in_handle = key.get('i')
                # A key without "o" and "i" moves in a straight line (its handles stand for a linear curve).
                self.keys.append({
                    'frame': float(key['t']),
                    'value': numbers(key['s']),
                    'hold': key.get('h') == 1,
                    'out_x': numbers(out_handle['x']) if out_handle else [0.0],
                    'out_y': numbers(out_handle['y']) if out_handle else [0.0],
                    'in_x': numbers(in_handle['x']) if in_handle else [1.0],
                    'in_y': numbers(in_handle['y']) if in_handle else [1.0],
                })
        else:
            self.still = numbers(data['k'])

    def at(self, frame):
        """The value at [frame]: before the first key the first key's value, after the last the last's."""
        if not self.keys:
            return self.still
        keys = self.keys
        if frame <= keys[0]['frame']:
            return keys[0]['value']
        for index in range(len(keys) - 1):
            key = keys[index]
            following = keys[index + 1]
            if frame < key['frame'] or frame >= following['frame']:
                continue
            if key['hold']:
                return key['value']
            progress = (frame - key['frame']) / (following['frame'] - key['frame'])
            result = []
            for dimension in range(len(key['value'])):
                eased = ease(progress, pick(key['out_x'], dimension), pick(key['out_y'], dimension),
                             pick(key['in_x'], dimension), pick(key['in_y'], dimension))
                end = key['value'][dimension]
                if dimension < len(following['value']):
                    end = following['value'][dimension]
                result.append(key['value'][dimension] + (end - key['value'][dimension]) * eased)
            return result
        return keys[-1]['value']


def pick(values, dimension):
    """The easing number of [dimension]: a list may have one entry for all dimensions."""
    return values[min(dimension, len(values) - 1)]


def optional_prop(data):
    """A Prop, or None when the transform does not have the property."""
    if isinstance(data, dict):
        return Prop(data)
    return None


class Transform:
    """A layer's transform ("ks") or a group's ("tr"): its matrix and its opacity at a frame."""

    def __init__(self, data):
        position = data.get('p')
        self.split = isinstance(position, dict) and position.get('s') is True
        self.a = optional_prop(data.get('a'))
        self.position = None
        self.x = None
        self.y = None
        if self.split:
            self.x = optional_prop(position['x'])
            self.y = optional_prop(position['y'])
        else:
            self.position = optional_prop(position)
        self.scale = optional_prop(data.get('s'))
        self.rotation = optional_prop(data.get('r'))
        self.opacity_prop = optional_prop(data.get('o'))
        self.skew = optional_prop(data.get('sk'))
        self.skew_axis = optional_prop(data.get('sa'))

    def matrix(self, frame):
        """The matrix at [frame]: T(position) R(rotation) K(skew) S(scale) T(-anchor), as RigMath.transformMatrix."""
        anchor = [0.0, 0.0]
        if self.a is not None:
            anchor = self.a.at(frame)
        scale = [100.0, 100.0]
        if self.scale is not None:
            scale = self.scale.at(frame)
        degrees = 0.0
        if self.rotation is not None:
            degrees = self.rotation.at(frame)[0]
        if self.split:
            position_x = self.x.at(frame)[0]
            position_y = self.y.at(frame)[0]
        else:
            point = [0.0, 0.0]
            if self.position is not None:
                point = self.position.at(frame)
            position_x = point[0]
            position_y = point[1]
        radians = math.radians(degrees)
        to_origin = (1.0, 0.0, 0.0, 1.0, -anchor[0], -anchor[1])
        scale_y = scale[1] if len(scale) > 1 else scale[0]
        scaled = (scale[0] / 100.0, 0.0, 0.0, scale_y / 100.0, 0.0, 0.0)
        turned = (math.cos(radians), -math.sin(radians), math.sin(radians), math.cos(radians), 0.0, 0.0)
        moved = (1.0, 0.0, 0.0, 1.0, position_x, position_y)
        result = multiply(moved, turned)
        skew = 0.0
        if self.skew is not None:
            skew = self.skew.at(frame)[0]
        if skew != 0.0:
            axis = 0.0
            if self.skew_axis is not None:
                axis = self.skew_axis.at(frame)[0]
            result = multiply(result, skew_matrix(skew, axis))
        result = multiply(result, scaled)
        return multiply(result, to_origin)

    def opacity(self, frame):
        """The opacity at [frame], from 0 to 1."""
        if self.opacity_prop is None:
            return 1.0
        return self.opacity_prop.at(frame)[0] / 100.0


def skew_matrix(skew_degrees, axis_degrees):
    """Lottie's slant, as RigMath.skewMatrix: turn the direction [axis_degrees] onto x, shift x by -tan(skew) times
    y, turn back."""
    axis = math.radians(axis_degrees)
    shift = -math.tan(math.radians(skew_degrees))
    to_axis = (math.cos(axis), -math.sin(axis), math.sin(axis), math.cos(axis), 0.0, 0.0)
    sheared = (1.0, shift, 0.0, 1.0, 0.0, 0.0)
    back = (math.cos(axis), math.sin(axis), -math.sin(axis), math.cos(axis), 0.0, 0.0)
    return multiply(multiply(back, sheared), to_axis)


def multiply(first, second):
    """The affine map that applies [second] first, then [first]."""
    a1, b1, c1, d1, x1, y1 = first
    a2, b2, c2, d2, x2, y2 = second
    return (a1 * a2 + b1 * c2, a1 * b2 + b1 * d2, c1 * a2 + d1 * c2, c1 * b2 + d1 * d2,
            a1 * x2 + b1 * y2 + x1, c1 * x2 + d1 * y2 + y1)


mul = multiply


def apply(matrix, x, y):
    """The point (x, y) carried by [matrix]."""
    return (matrix[0] * x + matrix[1] * y + matrix[4], matrix[2] * x + matrix[3] * y + matrix[5])


def path_at(data, frame):
    """The path of a path property at [frame]: a still path, or the keys' paths mixed point by point."""
    if data.get('a') != 1:
        return data['k']
    keys = data['k']
    if frame <= keys[0]['t']:
        return keys[0]['s'][0]
    for index in range(len(keys) - 1):
        key = keys[index]
        following = keys[index + 1]
        if frame < key['t'] or frame >= following['t']:
            continue
        if key.get('h') == 1:
            return key['s'][0]
        progress = (frame - key['t']) / (following['t'] - key['t'])
        out_x, out_y, in_x, in_y = 0.0, 0.0, 1.0, 1.0
        if key.get('o') and key.get('i'):
            out_x = numbers(key['o']['x'])[0]
            out_y = numbers(key['o']['y'])[0]
            in_x = numbers(key['i']['x'])[0]
            in_y = numbers(key['i']['y'])[0]
        amount = ease(progress, out_x, out_y, in_x, in_y)
        start = key['s'][0]
        end = following['s'][0]
        mixed = {'c': start.get('c', False)}
        for name in ('v', 'i', 'o'):
            points = []
            for first, last in zip(start[name], end[name]):
                points.append([first[0] + (last[0] - first[0]) * amount, first[1] + (last[1] - first[1]) * amount])
            mixed[name] = points
        return mixed
    return keys[-1]['s'][0]


def to_points(path, matrix):
    """A path carried by [matrix], as (points, closed): the start point, then three points per cubic segment."""
    vertices = path['v']
    ins = path['i']
    outs = path['o']
    closed = path.get('c', False)
    count = len(vertices)
    segments = count if closed else count - 1
    points = [apply(matrix, vertices[0][0], vertices[0][1])]
    for segment in range(segments):
        following = (segment + 1) % count
        points.append(apply(matrix, vertices[segment][0] + outs[segment][0], vertices[segment][1] + outs[segment][1]))
        points.append(apply(matrix, vertices[following][0] + ins[following][0],
                            vertices[following][1] + ins[following][1]))
        points.append(apply(matrix, vertices[following][0], vertices[following][1]))
    return (points, closed)


class Comp:
    """A Gallito file read from [path]: frame(t) draws frame t (counted from its first frame)."""

    def __init__(self, path):
        with open(path) as handle:
            data = json.load(handle)
        self.d = data
        self.w = data['w']
        self.h = data['h']
        self.fr = data['fr']
        self.ip = data['ip']
        self.op = data['op']
        self.assets = {}
        for asset in data.get('assets', []):
            if 'layers' in asset:
                self.assets[asset['id']] = asset['layers']
        self.transforms = {}

    def tr(self, data):
        """The Transform of a transform dict (made once per dict)."""
        key = id(data)
        if key not in self.transforms:
            self.transforms[key] = Transform(data)
        return self.transforms[key]

    def frame(self, t):
        """The filled shapes of frame [t], bottom first: dicts with the part's "layer" name, its "paths" (each
        (points, closed)), "color" (red, green, blue from 0 to 1), "alpha", "evenodd" and "masks" (lists of paths)."""
        shapes = []
        self.draw_composition(self.d['layers'], self.ip + t, IDENTITY, 1.0, [], shapes)
        return shapes

    def layer_matrix(self, layer, by_index, frame):
        """The matrix of a layer in its composition: its own transform after its parents'."""
        own = self.tr(layer['ks']).matrix(frame)
        parent = layer.get('parent')
        if parent is None or parent not in by_index:
            return own
        return multiply(self.layer_matrix(by_index[parent], by_index, frame), own)

    def draw_composition(self, layers, frame, outer, alpha, masks, shapes):
        """Draws a composition's layers, the bottom layer (the last in the list) first."""
        by_index = {}
        for layer in layers:
            by_index[layer['ind']] = layer
        for layer in reversed(layers):
            if layer['ty'] == 3 or frame < layer['ip'] or frame >= layer['op']:
                continue
            matrix = multiply(outer, self.layer_matrix(layer, by_index, frame))
            layer_alpha = alpha * self.tr(layer['ks']).opacity(frame)
            if layer_alpha <= 0.001:
                continue
            layer_masks = list(masks)
            for mask in layer.get('masksProperties', []):
                layer_masks.append([to_points(mask['pt']['k'], matrix)])
            if layer['ty'] == 4:
                self.draw_items(layer['nm'], layer['shapes'], matrix, layer_alpha, frame, layer_masks, shapes)
            else:
                # A precomposition is clipped to its own box.
                width = layer['w']
                height = layer['h']
                corners = [apply(matrix, 0, 0), apply(matrix, width, 0), apply(matrix, width, height),
                           apply(matrix, 0, height)]
                box = [corners[0]]
                for side in range(4):
                    start = corners[side]
                    end = corners[(side + 1) % 4]
                    box += [start, end, end]
                self.draw_composition(self.assets[layer['refId']], frame, matrix, layer_alpha,
                                      layer_masks + [[(box, True)]], shapes)

    def draw_items(self, name, items, matrix, alpha, frame, masks, shapes):
        """Draws shape items; a fill paints every path before it in the same list (groups' paths included). Items
        earlier in the list are on top, so the drawn units are added from the last to the first. Gives back the
        paths."""
        paths = []
        units = []
        for item in items:
            kind = item['ty']
            if kind == 'sh':
                paths.append(to_points(path_at(item['ks'], frame), matrix))
            elif kind == 'gr':
                transform_items = [inner for inner in item['it'] if inner['ty'] == 'tr']
                group_matrix = matrix
                group_alpha = alpha
                if transform_items:
                    transform = self.tr(transform_items[0])
                    group_matrix = multiply(matrix, transform.matrix(frame))
                    group_alpha = alpha * transform.opacity(frame)
                group_shapes = []
                inner_items = [inner for inner in item['it'] if inner['ty'] != 'tr']
                paths += self.draw_items(name + '>' + item.get('nm', ''), inner_items, group_matrix, group_alpha,
                                         frame, masks, group_shapes)
                units.append(group_shapes)
            elif kind == 'fl':
                color = Prop(item['c']).at(frame)
                fill_alpha = alpha * Prop(item['o']).at(frame)[0] / 100.0
                if paths and fill_alpha > 0.001:
                    units.append([{'layer': name, 'paths': list(paths), 'color': color[:3], 'alpha': fill_alpha,
                                   'evenodd': item.get('r') == 2, 'masks': masks}])
        for unit in reversed(units):
            shapes.extend(unit)
        return paths


def path_data(path):
    """A path (points, closed) as SVG path data."""
    points, closed = path
    text = 'M%.2f %.2f' % points[0]
    for index in range(1, len(points), 3):
        text += 'C%.2f %.2f %.2f %.2f %.2f %.2f' % (points[index] + points[index + 1] + points[index + 2])
    if closed:
        text += 'Z'
    return text


def svg(shapes, width, height, view=None, background=None):
    """Shapes of frame() as an SVG picture (a string), its view box [view] (left, top, width, height)."""
    if view is None:
        view = (0, 0, width, height)
    lines = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="%g %g %g %g" width="%d" height="%d">'
             % (view[0], view[1], view[2], view[3], view[2], view[3])]
    if background:
        lines.append('<rect x="%g" y="%g" width="%g" height="%g" fill="%s"/>'
                     % (view[0], view[1], view[2], view[3], background))
    definitions = []
    body = []
    clip_count = 0
    for shape in shapes:
        color = '#%02x%02x%02x' % tuple(int(round(max(0.0, min(1.0, value)) * 255)) for value in shape['color'])
        data = ''.join(path_data(path) for path in shape['paths'])
        rule = 'evenodd' if shape['evenodd'] else 'nonzero'
        opening = ''
        closing = ''
        for mask in shape['masks']:
            clip_count += 1
            definitions.append('<clipPath id="c%d"><path d="%s"/></clipPath>'
                               % (clip_count, ''.join(path_data(path) for path in mask)))
            opening += '<g clip-path="url(#c%d)">' % clip_count
            closing += '</g>'
        body.append('%s<path d="%s" fill="%s" fill-opacity="%.3f" fill-rule="%s"/>%s'
                    % (opening, data, color, shape['alpha'], rule, closing))
    lines.append('<defs>%s</defs>' % ''.join(definitions))
    lines += body
    lines.append('</svg>')
    return '\n'.join(lines)


if __name__ == '__main__':
    comp = Comp(sys.argv[1])
    with open(sys.argv[3], 'w') as handle:
        handle.write(svg(comp.frame(float(sys.argv[2])), comp.w, comp.h, background='#ffffff'))
