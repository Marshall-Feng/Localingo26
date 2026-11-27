"""The writer: frames of the 3D model -> one Lottie JSON file the app's rig engine plays.

What this file does: it takes every frame of a clip (the drawn parts of frame.py, 60 frames a second) and writes the
subset of Lottie the app reads (core/.../model/app/rig/RigFile.kt):

- the skeleton is written as null layers in its hierarchy: each bone's 2D frame relative to its parent's, so a motion
  is keyed once, on its bone (the body's breath, a lean, the camera move);
- each flat part (Card, SurfaceDecal, Billboard, Shadow) is its rest outline under an affine map, written relative
  to its bone as a null layer with a move, a turn, a slant (Lottie's skew) and a scale; it changes only when a 3D
  turn changes the part's view. The part's own move inside its plane (pupils, lids) is the transform of its shape
  group, and its mask (an eye's outline) stays still in its space;
- each Solid (the beak) is a path whose points change every frame (an animated path);
- the parts of a group (the eyes and the belly on the body) are layers of a precomposition that sits on the body and
  is clipped by the body's outline;
- the drawing order may change during a clip (a wing passing behind the body): a part then has one drawn layer in
  each place it takes in the order, shown in turn with hold keys on their opacity;
- a part the app switches on (the nightcap) is written as if shown, and its shape group's opacity is 0: the app sets
  that group's opacity ("<part>><part>_0.o") to show it, and its place in the order keeps working.

Every animated number is written at the frames where it matters: keys are kept only where a straight line between
the kept keys would be off by more than a small tolerance (about a tenth of a pixel on the 1000-pixel canvas).

How it fits: build.py calls write_clip() for every clip; the app plays the files from res/raw.
"""
import json
import math

from engine.geometry import affine_from_parts, affine_inverse, affine_multiply, affine_translate, carry_path

FRAME_RATE = 60

# How far a straight line between kept keys may be from the true value, in pixels of the 1000-pixel canvas.
TOLERANCE_PIXELS = 0.15

# The bones' null layers: what hangs on a bone adds its own error, so a bone's keys are kept closer; a bone's turns are
# measured at BONE_RADIUS pixels from its pivot (about the reach of a wing or of the whole body).
BONE_TOLERANCE_PIXELS = 0.1
BONE_RADIUS = 300.0

# How far a part may stray between two frames (canvas pixels) before its layer turns about its own middle of turning.
# The app draws between frames: a layer keyed about the canvas's corner swings its content on a wide arc there when it
# turns fast (a wing flapping 80 degrees in one frame drifted 140 pixels off his shoulder); keyed about the point that
# moves least (the shoulder), it turns where it should.
CURVE_PIXELS = 3.0

# A bone whose frame shrinks below this area (seen almost edge-on) carries no other layers. Nor does a bone that turns
# over during the clip (seen from its back after its front, as in a spin): between two frames it passes edge-on, where
# what hangs on it would be thrown far off.
MINIMUM_BONE_AREA = 0.05

IDENTITY_AFFINE = (1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

# The face parts' null layers (model/face.py) keep their keys as close as a bone's: the parts move inside their plane,
# away from where the plane's keys are measured (canvas pixels).
FACE_PART_RADIUS = 300.0

# The top bone of every clip, still in the file: the app's face layer turns and moves it to tilt and bob him (a pose
# sets head_tilt.r and head_tilt.p). It turns about his feet (the root's pivot, canvas pixels at rest).
HEAD_TILT_PIVOT = (500.0, 930.0)

# The same for the outlines that change shape (the beak): they are small, so a slightly larger tolerance is not seen.
PATH_TOLERANCE_PIXELS = 0.25

# The avatar canvas: the disc files are 2000 x 1500, and the full-body canvas maps into them by this scale and move
# (measured on the designers' files: every avatar file uses the same).
AVATAR_SCALE = 1.5441
AVATAR_MOVE = (200.9412, 27.2206)


# ---------------------------------------------------------------------------------------------------------------------
# Angles

def unwrap(angle, near):
    """The angle equal to [angle] (plus or minus whole turns) nearest to [near], in degrees."""
    while angle - near > 180.0:
        angle -= 360.0
    while angle - near < -180.0:
        angle += 360.0
    return angle


# ---------------------------------------------------------------------------------------------------------------------
# Keeping only the keys that matter

def reduce_keys(values, tolerance):
    """The frame numbers to keep for a list of numbers (or of lists of numbers), so that straight lines between the
    kept frames are never off by more than [tolerance] (the worst number of a list counts)."""
    count = len(values)
    if count <= 2:
        return list(range(count))

    def distance(index, first, last):
        progress = (index - first) / float(last - first)
        start = values[first]
        end = values[last]
        here = values[index]
        if isinstance(here, (int, float)):
            return abs(start + (end - start) * progress - here)
        worst = 0.0
        for k in range(len(here)):
            worst = max(worst, abs(start[k] + (end[k] - start[k]) * progress - here[k]))
        return worst

    keep = {0, count - 1}
    stack = [(0, count - 1)]
    while stack:
        first, last = stack.pop()
        worst = 0.0
        worst_index = None
        for index in range(first + 1, last):
            gap = distance(index, first, last)
            if gap > worst:
                worst = gap
                worst_index = index
        if worst_index is not None and worst > tolerance:
            keep.add(worst_index)
            stack.append((first, worst_index))
            stack.append((worst_index, last))
    return sorted(keep)


def rounded(value, digits):
    """A number rounded for the file (whole numbers without a decimal point)."""
    result = round(value, digits)
    if result == int(result):
        return int(result)
    return result


def animated(values, tolerance, digits, hold=False):
    """A Lottie property for one number per frame: still when it never changes, else keyframes: held when [hold],
    else smooth keys (fit_keys). A number per frame may also be a list (a 2D value)."""
    first = values[0]
    still = True
    for value in values:
        if isinstance(value, (int, float)):
            if abs(value - first) > tolerance * 0.01:
                still = False
                break
        else:
            for k in range(len(value)):
                if abs(value[k] - first[k]) > tolerance * 0.01:
                    still = False
                    break
    if still:
        if isinstance(first, (int, float)):
            return {'a': 0, 'k': rounded(first, digits)}
        return {'a': 0, 'k': [rounded(v, digits) for v in first]}
    if hold:
        keys = []
        for index in range(len(values)):
            if index == 0 or values[index] != values[index - 1]:
                keys.append({'t': index, 's': written_value(values[index], digits), 'h': 1})
        return {'a': 1, 'k': keys}
    return {'a': 1, 'k': fit_keys(values, tolerance, digits)}


def animated_holding(values, tolerance, digits, holds):
    """As animated(), but the value holds from each frame in [holds] to the next one (a set of frame numbers; empty:
    exactly animated()). The frames between two holds are fitted on their own."""
    if not holds:
        return animated(values, tolerance, digits)
    still = animated(values, tolerance, digits)
    if still['a'] == 0:
        return still
    keys = []
    start = 0
    while start < len(values):
        # One run of frames, up to the next hold (or the end).
        end = start
        while end < len(values) - 1 and end not in holds:
            end += 1
        run = values[start:end + 1]
        if len(run) > 1:
            run_keys = fit_keys(run, tolerance, digits)
        else:
            run_keys = [{'t': 0, 's': written_value(run[0], digits)}]
        for key in run_keys:
            key['t'] = key['t'] + start
        # The run's last key holds until the next run begins.
        if end < len(values) - 1:
            last = run_keys[-1]
            last.pop('o', None)
            last.pop('i', None)
            last['h'] = 1
        keys.extend(run_keys)
        start = end + 1
    return {'a': 1, 'k': keys}


def slot_opacity(shown, in_slot):
    """The opacity of a part's drawn layer in one place of the drawing order: [shown] is its opacity at each frame (0
    while the part is elsewhere in the order), [in_slot] whether it is in this place. While the part stays in or out of
    the place, the opacity follows smooth keys (a wing fading out); where it moves in or out, the switch is held, so the
    part is never half drawn in two places between two frames (the app draws at any moment between frames, and a
    straight or eased key across a switch made the body see-through for a moment)."""
    switches = False
    for index in range(1, len(in_slot)):
        if in_slot[index] != in_slot[index - 1]:
            switches = True
            break
    if not switches:
        return animated(shown, 0.4, 1)
    keys = []
    start = 0
    while start < len(shown):
        # One run of frames in (or out of) the place.
        end = start
        while end + 1 < len(shown) and in_slot[end + 1] == in_slot[start]:
            end += 1
        run = shown[start:end + 1]
        run_keys = []
        if len(run) > 1:
            run_keys = fit_keys(run, 0.4, 1)
        else:
            run_keys = [{'t': 0, 's': written_value(run[0], 1)}]
        for key in run_keys:
            key['t'] = key['t'] + start
        # The run's last key holds until the next run begins (the switch); the last run's last key needs nothing.
        if end < len(shown) - 1:
            last = run_keys[-1]
            if last['t'] != end:
                last = {'t': end, 's': written_value(run[-1], 1)}
                run_keys.append(last)
            last.pop('o', None)
            last.pop('i', None)
            last['h'] = 1
        keys.extend(run_keys)
        start = end + 1
    return {'a': 1, 'k': keys}


def written_value(value, digits):
    """A value as the list of rounded numbers a key holds."""
    if isinstance(value, (int, float)):
        return [rounded(value, digits)]
    return [rounded(v, digits) for v in value]


# ---------------------------------------------------------------------------------------------------------------------
# Smooth keys: between two keys the value follows a cubic curve, which the app reads as a key's easing (its "o" and
# "i" handles). The time handles stay at a third and two thirds, so time runs evenly and only the two value handles
# shape the curve; they are found by least squares. A straight line is written without handles.

THIRD = 1.0 / 3.0


def fit_keys(values, tolerance, digits):
    """Few keys whose straight or cubic segments stay within [tolerance] of [values] (numbers, or lists of numbers)
    at every frame, the way an animator keys: first the keys a straight-line fit needs (they fall on the peaks), then
    every key between two others is dropped when one cubic segment from the key before to the key after still fits.
    Gives back the Lottie keys."""
    vectors = []
    for value in values:
        if isinstance(value, (int, float)):
            vectors.append([float(value)])
        else:
            vectors.append([float(v) for v in value])
    frames = reduce_keys(vectors, tolerance)
    # Drop keys while a merge fits, scanning again until a pass drops none.
    dropped = True
    while dropped:
        dropped = False
        index = 1
        while index < len(frames) - 1:
            if fit_segment(vectors, frames[index - 1], frames[index + 1], tolerance) is not None:
                del frames[index]
                dropped = True
            else:
                index += 1
    keys = []
    for index in range(len(frames)):
        frame = frames[index]
        key = {'t': frame, 's': written_value(values[frame], digits)}
        if index < len(frames) - 1:
            fit = fit_segment(vectors, frame, frames[index + 1], tolerance)
            if fit is not None and fit != 'linear':
                out_y, in_y = fit
                key['o'] = {'x': [round(THIRD, 4)] * len(out_y), 'y': [round(v, 4) for v in out_y]}
                key['i'] = {'x': [round(2 * THIRD, 4)] * len(in_y), 'y': [round(v, 4) for v in in_y]}
        keys.append(key)
    return keys


def fit_segment(vectors, start, end, tolerance):
    """How the frames [start] to [end] can be one segment within [tolerance]: "linear" (a straight line), a pair of
    lists (the out and in value handles, one per dimension, for a cubic curve), or None when neither fits."""
    first = vectors[start]
    last = vectors[end]
    dimensions = len(first)
    length = float(end - start)
    # A straight line?
    straight = True
    for index in range(start + 1, end):
        progress = (index - start) / length
        for k in range(dimensions):
            if abs(first[k] + (last[k] - first[k]) * progress - vectors[index][k]) > tolerance:
                straight = False
                break
        if not straight:
            break
    if straight:
        return 'linear'
    out_handles = []
    in_handles = []
    for k in range(dimensions):
        change = last[k] - first[k]
        if abs(change) < 1e-9:
            # A curve that starts and ends at the same value cannot bulge in this form: no fit.
            return None
        # Least squares for the value handles y1, y2 of 3 (1-p)^2 p y1 + 3 (1-p) p^2 y2 + p^3 = eased progress.
        saa = 0.0
        sab = 0.0
        sbb = 0.0
        sae = 0.0
        sbe = 0.0
        for index in range(start + 1, end):
            p = (index - start) / length
            a = 3.0 * (1.0 - p) * (1.0 - p) * p
            b = 3.0 * (1.0 - p) * p * p
            eased = (vectors[index][k] - first[k]) / change - p * p * p
            saa += a * a
            sab += a * b
            sbb += b * b
            sae += a * eased
            sbe += b * eased
        determinant = saa * sbb - sab * sab
        if abs(determinant) < 1e-12:
            return None
        y1 = (sae * sbb - sbe * sab) / determinant
        y2 = (saa * sbe - sab * sae) / determinant
        for index in range(start + 1, end):
            p = (index - start) / length
            curve = 3.0 * (1.0 - p) * (1.0 - p) * p * y1 + 3.0 * (1.0 - p) * p * p * y2 + p * p * p
            if abs(first[k] + change * curve - vectors[index][k]) > tolerance:
                return None
        out_handles.append(y1)
        in_handles.append(y2)
    return (out_handles, in_handles)


def animated_path(paths, tolerance):
    """A Lottie path property for one path per frame (the same number of vertices every frame)."""

    def flat(path):
        numbers = []
        for name in ('v', 'i', 'o'):
            for point in path[name]:
                numbers.append(point[0])
                numbers.append(point[1])
        return numbers

    def written(path):
        return {'i': [[rounded(p[0], 1), rounded(p[1], 1)] for p in path['i']],
                'o': [[rounded(p[0], 1), rounded(p[1], 1)] for p in path['o']],
                'v': [[rounded(p[0], 1), rounded(p[1], 1)] for p in path['v']],
                'c': path['c']}

    flats = [flat(path) for path in paths]
    frames = reduce_keys(flats, tolerance)
    if len(frames) == 2 and max(abs(x - y) for x, y in zip(flats[0], flats[-1])) < tolerance * 0.01:
        return {'a': 0, 'k': written(paths[0])}
    return {'a': 1, 'k': [{'t': index, 's': [written(paths[index])]} for index in frames]}


def still_path(path):
    """A Lottie path property that does not change."""
    return {'a': 0, 'k': {'i': [[rounded(p[0], 2), rounded(p[1], 2)] for p in path['i']],
                          'o': [[rounded(p[0], 2), rounded(p[1], 2)] for p in path['o']],
                          'v': [[rounded(p[0], 2), rounded(p[1], 2)] for p in path['v']],
                          'c': path['c']}}


def color_of(hex_color):
    """A "#rrggbb" color as Lottie's [red, green, blue, 1] from 0 to 1."""
    red = int(hex_color[1:3], 16) / 255.0
    green = int(hex_color[3:5], 16) / 255.0
    blue = int(hex_color[5:7], 16) / 255.0
    return [round(red, 4), round(green, 4), round(blue, 4), 1]


def mix_paths(first, last, progress):
    """A path between two paths of the same shape."""
    mixed = {'c': first['c']}
    for name in ('v', 'i', 'o'):
        mixed[name] = [[a[0] + (b[0] - a[0]) * progress, a[1] + (b[1] - a[1]) * progress]
                       for a, b in zip(first[name], last[name])]
    return mixed


def fill_hidden_paths(paths, visible):
    """The list of [paths] (one per frame) with the paths of hidden frames ([visible] is False there, and in the
    frames next to a visible one it counts as visible) replaced by a mix of the nearest visible ones: what a hidden
    part does needs no keys."""
    count = len(paths)
    needed = []
    for index in range(count):
        near = visible[index] or (index > 0 and visible[index - 1]) or (index + 1 < count and visible[index + 1])
        needed.append(near)
    if not any(needed):
        return [paths[0]] * count
    result = list(paths)
    index = 0
    while index < count:
        if needed[index]:
            index += 1
            continue
        start = index
        while index < count and not needed[index]:
            index += 1
        before = start - 1
        after = index
        for hidden in range(start, after):
            if before < 0:
                result[hidden] = paths[after]
            elif after >= count:
                result[hidden] = paths[before]
            else:
                result[hidden] = mix_paths(paths[before], paths[after], (hidden - before) / float(after - before))
    return result


# ---------------------------------------------------------------------------------------------------------------------
# The drawing order: places (slots) in a layer list that fits the order of every frame

def slot_order(orders):
    """A list of names in which the order of every frame ([orders], each a list of names, farthest first) can be
    found by skipping some entries: the shortest such list found by merging the orders one by one. Gives back the
    list (farthest first) and, for each frame, the place in the list of each name."""
    slots = list(orders[0])
    for order in orders[1:]:
        if is_embedded(order, slots):
            continue
        slots = merge(slots, order)
    placements = []
    for order in orders:
        placements.append(embed(order, slots))
    return slots, placements


def is_embedded(order, slots):
    """True when [order] can be read in [slots] by skipping entries."""
    position = 0
    for name in order:
        while position < len(slots) and slots[position] != name:
            position += 1
        if position == len(slots):
            return False
        position += 1
    return True


def embed(order, slots):
    """For each name of [order], its place in [slots] (the earliest places that keep the order)."""
    places = {}
    position = 0
    for name in order:
        while slots[position] != name:
            position += 1
        places[name] = position
        position += 1
    return places


def merge(first, second):
    """The shortest list that holds both [first] and [second] in order (through their longest common part)."""
    rows = len(first)
    columns = len(second)
    table = [[0] * (columns + 1) for _ in range(rows + 1)]
    for i in range(rows - 1, -1, -1):
        for j in range(columns - 1, -1, -1):
            if first[i] == second[j]:
                table[i][j] = table[i + 1][j + 1] + 1
            else:
                table[i][j] = max(table[i + 1][j], table[i][j + 1])
    result = []
    i = 0
    j = 0
    while i < rows and j < columns:
        if first[i] == second[j]:
            result.append(first[i])
            i += 1
            j += 1
        elif table[i + 1][j] >= table[i][j + 1]:
            result.append(first[i])
            i += 1
        else:
            result.append(second[j])
            j += 1
    result.extend(first[i:])
    result.extend(second[j:])
    return result


# ---------------------------------------------------------------------------------------------------------------------
# Layers

class LayerList:
    """The layers of one composition, numbered as they are added (after [start]); written top layer first."""

    def __init__(self, frame_count, start=0):
        self.layers = []
        self.frame_count = frame_count
        self.start = start

    def add(self, layer):
        """Adds [layer] (a dict without its index) and gives back its index."""
        layer['ind'] = self.start + len(self.layers) + 1
        layer.setdefault('ip', 0)
        layer.setdefault('op', self.frame_count)
        layer.setdefault('st', 0)
        self.layers.append(layer)
        return layer['ind']


def transform(position=None, rotation=None, scale=None, opacity=None, anchor=None):
    """A Lottie transform ("ks"); a missing property is still at its rest value."""
    result = {
        'a': anchor if anchor is not None else {'a': 0, 'k': [0, 0]},
        'p': position if position is not None else {'a': 0, 'k': [0, 0]},
        's': scale if scale is not None else {'a': 0, 'k': [100, 100]},
        'r': rotation if rotation is not None else {'a': 0, 'k': 0},
        'o': opacity if opacity is not None else {'a': 0, 'k': 100},
    }
    return result


def affine_layers(layer_list, name, affines, radius, parent, tolerance=None, middle=None):
    """Adds the null layer that carries an affine map per frame ([affines]) and gives back its index (what hangs on
    it hangs on the map). [parent] is the index it hangs on, or None. [radius] is how far from its center the map's
    content reaches, which sets how exact its turn, slant and scale must be ([tolerance] pixels at that distance;
    TOLERANCE_PIXELS by default). The map is written as Lottie's move, turn, slant (skew) and scale: unlike two turns
    and a scale, these change smoothly from frame to frame. [middle] is the middle of a part's rest outline (canvas
    pixels), or None: when the part turns over during the clip, the map turns and narrows about that middle (Lottie's
    anchor), so between two frames the part narrows where it is, instead of sliding toward the canvas's corner."""
    if tolerance is None:
        tolerance = TOLERANCE_PIXELS
    previous_turn = None
    turns = []
    scales = []
    skews = []
    for affine in affines:
        turn, scale_x, scale_y, skew = split_slanted(affine, previous_turn)
        turns.append(turn)
        scales.append([scale_x * 100.0, scale_y * 100.0])
        skews.append(skew)
        previous_turn = turn
    # Whether the part turns over during the clip (the sign of its area changes), and the frames where its y axis
    # flips (it turns over about a line across it, as a tilted tail in a spin): no straight or eased mix of the turn,
    # slant and scale follows it between those two frames, so there every value holds (the part keeps the first
    # frame's pose until the next frame, a sixtieth of a second while it is seen edge-on).
    turns_over = False
    holds = set()
    for index in range(1, len(scales)):
        if (scales[index][0] * scales[index][1] < 0.0) != (scales[0][0] * scales[0][1] < 0.0):
            turns_over = True
        if (scales[index][1] < 0.0) != (scales[index - 1][1] < 0.0):
            holds.add(index - 1)
    turn_tolerance = math.degrees(tolerance / max(radius, 1.0))
    scale_tolerance = 100.0 * tolerance / max(radius, 1.0)
    # Where the map is moved: the canvas's corner (0, 0); the part's middle when it turns over; the point that moves
    # least (its middle of turning) when it turns so fast that, about the corner, it would stray more than CURVE_PIXELS
    # between two frames.
    pivot = None
    if turns_over and middle is not None:
        pivot = middle
    elif not turns_over:
        steadiest = least_moving_point(affines)
        if steadiest is not None:
            fastest = 0.0
            for index in range(1, len(affines)):
                fastest = max(fastest, abs(turns[index] - turns[index - 1]), abs(skews[index] - skews[index - 1]))
            reach = math.hypot(steadiest[0], steadiest[1]) + radius
            if reach * (1.0 - math.cos(math.radians(fastest / 2.0))) > CURVE_PIXELS:
                pivot = steadiest
    anchor = None
    places = []
    for affine in affines:
        places.append([affine[4], affine[5]])
    if pivot is not None:
        pivot = (rounded(pivot[0], 2), rounded(pivot[1], 2))
        anchor = {'a': 0, 'k': [pivot[0], pivot[1]]}
        places = []
        for affine in affines:
            places.append([affine[0] * pivot[0] + affine[1] * pivot[1] + affine[4],
                           affine[2] * pivot[0] + affine[3] * pivot[1] + affine[5]])
    position = {'s': True,
                'x': animated_holding([place[0] for place in places], tolerance, 1, holds),
                'y': animated_holding([place[1] for place in places], tolerance, 1, holds)}
    ks = transform(position=position, rotation=animated_holding(turns, turn_tolerance, 2, holds),
                   scale=animated_holding(scales, scale_tolerance, 2, holds), anchor=anchor)
    skew_property = animated_holding(skews, turn_tolerance, 2, holds)
    if skew_property['a'] == 1 or skew_property['k'] != 0:
        ks['sk'] = skew_property
        ks['sa'] = {'a': 0, 'k': 0}
    layer = {'ty': 3, 'nm': name, 'ks': ks}
    if parent is not None:
        layer['parent'] = parent
    return layer_list.add(layer)


def least_moving_point(affines):
    """The rest point (canvas pixels) that moves least from one frame to the next under the affine maps [affines] (one
    per frame): the middle a layer turns about (a wing's shoulder). None when every point moves alike (the maps only
    move, or never change), or when the point is far outside the canvas."""
    xx = 0.0
    xy = 0.0
    yy = 0.0
    gx = 0.0
    gy = 0.0
    for index in range(1, len(affines)):
        before = affines[index - 1]
        after = affines[index]
        # A point p moves by D p + g from one frame to the next: D the change of the 2x2 part, g of the move.
        da = after[0] - before[0]
        db = after[1] - before[1]
        dc = after[2] - before[2]
        dd = after[3] - before[3]
        ge = after[4] - before[4]
        gf = after[5] - before[5]
        # Least squares: the p where the sum of |D p + g| squared is least solves (D^T D) p = -D^T g.
        xx += da * da + dc * dc
        xy += da * db + dc * dd
        yy += db * db + dd * dd
        gx += da * ge + dc * gf
        gy += db * ge + dd * gf
    determinant = xx * yy - xy * xy
    if determinant < 1e-12:
        return None
    x = (-gx * yy + gy * xy) / determinant
    y = (-gy * xx + gx * xy) / determinant
    if abs(x - 500.0) > 3000.0 or abs(y - 500.0) > 3000.0:
        return None
    return (x, y)


def split_slanted(affine, previous_turn):
    """Splits the 2x2 part of [affine] into (turn, scale x, scale y, skew), degrees and scales, so that it is
    R(turn) K(skew) S(scale x, scale y) with Lottie's slant K (x shifted by -tan(skew) times y). The turn is the
    direction of the map's x axis, taken nearest to [previous_turn] (the turn of the frame before; None for the first
    frame) so it never jumps by whole turns. When the x axis flips from one frame to the next (the part turns over: in
    a spin it is seen edge-on between the two frames, then from its back), the turn stays and the scale along x goes
    below 0: the app draws between frames, and there the part narrows through edge-on as it should, instead of
    spinning half a turn in its own plane."""
    a, b, c, d = affine[0], affine[1], affine[2], affine[3]
    # The x axis of the map is its first column (a, c).
    turn = math.degrees(math.atan2(c, a))
    scale_x = math.sqrt(a * a + c * c)
    if previous_turn is None:
        turn = unwrap(turn, 0.0)
    else:
        turn = unwrap(turn, previous_turn)
        # More than a quarter turn from the frame before: the x axis flipped. The opposite direction is nearer.
        if abs(turn - previous_turn) > 90.0:
            if turn > previous_turn:
                turn = turn - 180.0
            else:
                turn = turn + 180.0
            scale_x = -scale_x
    radians = math.radians(turn)
    cos = math.cos(radians)
    sin = math.sin(radians)
    # The second column turned back by the turn is (-tan(skew) * scale y, scale y).
    upper = cos * b + sin * d
    scale_y = -sin * b + cos * d
    if abs(scale_y) < 1e-9:
        scale_y = 1e-9
    skew = math.degrees(math.atan(-upper / scale_y))
    return turn, scale_x, scale_y, skew


def is_identity(affines):
    """True when every affine map of the list leaves points where they are (within a thousandth of a pixel)."""
    for affine in affines:
        for index in range(6):
            if abs(affine[index] - IDENTITY_AFFINE[index]) > 1e-3:
                return False
    return True


def shape_group(item_frames, part_radius):
    """The shape group of a flat part: its rest paths and fill, inside one group per step of its own moves (the
    outermost step is the outermost group), each with that step's move, turn and scale per frame. The outermost group of
    a part the app switches on has the opacity 0: the app's switch."""
    first = item_frames[0]
    turn_tolerance = math.degrees(TOLERANCE_PIXELS / max(part_radius, 1.0))
    scale_tolerance = 100.0 * TOLERANCE_PIXELS / max(part_radius, 1.0)
    contents = []
    for path in first.paths:
        contents.append({'ty': 'sh', 'ks': still_path(path)})
    contents.append({'ty': 'fl', 'c': {'a': 0, 'k': color_of(first.color)}, 'o': {'a': 0, 'k': 100},
                     'r': 2 if first.even_odd else 1})
    steps = len(first.local_parts)
    # From the innermost step out: each group holds what was built so far and its own transform.
    for step in range(steps - 1, -1, -1):
        pivot = first.local_parts[step][0]
        transform_item = {
            'ty': 'tr',
            'a': {'a': 0, 'k': [rounded(pivot[0], 2), rounded(pivot[1], 2)]},
            'p': animated([[pivot[0] + item.local_parts[step][1], pivot[1] + item.local_parts[step][2]]
                           for item in item_frames], TOLERANCE_PIXELS, 2),
            'r': animated([item.local_parts[step][3] for item in item_frames], turn_tolerance, 2),
            's': animated([[item.local_parts[step][4] * 100.0, item.local_parts[step][5] * 100.0]
                           for item in item_frames], scale_tolerance, 2),
            'o': {'a': 0, 'k': 100}}
        if step == 0 and getattr(first, 'switched', False):
            transform_item['o'] = {'a': 0, 'k': 0}
        contents = [{'ty': 'gr', 'nm': '%s_%d' % (first.name, step), 'it': contents + [transform_item]}]
    return contents[0]


def mask_of(paths):
    """A Lottie mask (mode "add") of the first of [paths]."""
    return [{'mode': 'a', 'inv': False, 'pt': still_path(paths[0]), 'o': {'a': 0, 'k': 100}}]


def write_composition(layer_list, frames, names, parent, frame_count, canvas, with_attach_points=False):
    """Writes the parts [names] of [frames] into [layer_list], in a slot order that fits every frame. Each part's
    affine map is taken relative to [parent]'s (None: the canvas). A part that carries a group gets the group's
    precomposition right above it. [with_attach_points]: also write the attach points (null layers named
    attach_<name>, on their bones). Gives back nothing; the layers are in [layer_list]."""
    # Per part, its item in every frame.
    by_part = {}
    for name in names:
        by_part[name] = []
    orders = []
    for frame in frames:
        order = []
        for item in frame:
            if item.name in by_part:
                by_part[item.name].append(item)
                order.append(item.name)
        orders.append(order)
    slots, placements = slot_order(orders)

    # Whether each part shows in each frame (a part that does not show needs no keys there).
    visible_of = {}
    for name in names:
        visible_of[name] = [item.opacity > 0.001 for item in by_part[name]]

    # The bones: null layers in the skeleton's hierarchy, each with its bone's 2D frame relative to its parent's, so
    # a motion is keyed once, on its bone (the body's breath, a lean, the camera), and not on every part.
    bone_frames = []
    bases = []
    for frame_index in range(frame_count):
        first_item = by_part[names[0]][frame_index]
        bone_frames.append(first_item.bones)
        base = IDENTITY_AFFINE
        if first_item.relative_to is not None:
            base = first_item.relative_to
        bases.append(base)
    bone_parents = by_part[names[0]][0].bone_parents
    # A bone seen almost edge-on cannot carry others (its frame cannot be undone): its parts go to the bone above.
    usable = set()
    turned_over = set()
    for bone in bone_parents:
        steady = True
        first_side = None
        for frame_index in range(frame_count):
            a, b, c, d, tx, ty = bone_frames[frame_index][bone]
            area = a * d - b * c
            if abs(area) < MINIMUM_BONE_AREA:
                steady = False
                break
            # The sign of the area says which side of the bone faces the viewer: a change means it turned over.
            if first_side is None:
                first_side = area > 0
            elif (area > 0) != first_side:
                steady = False
                turned_over.add(bone)
                break
        if steady:
            usable.add(bone)

    def carrier_of(bone):
        while bone is not None and bone not in usable:
            bone = bone_parents[bone]
        return bone

    needed = set()
    starting_bones = [by_part[name][0].bone for name in names]
    attach_points = by_part[names[0]][0].attach_points
    if with_attach_points:
        for attach_name in attach_points:
            starting_bones.append(attach_points[attach_name][0])
    for start_bone in starting_bones:
        bone = carrier_of(start_bone)
        while bone is not None:
            needed.add(bone)
            bone = carrier_of(bone_parents[bone])
    # A bone that never moves from its parent's frame needs no layer: what hangs on it hangs on the parent.
    bone_layer = {}
    for bone in bone_parents:
        if bone not in needed:
            continue
        above = carrier_of(bone_parents[bone])
        affines = []
        for frame_index in range(frame_count):
            reference = bases[frame_index]
            if above is not None:
                reference = bone_frames[frame_index][above]
            affines.append(affine_multiply(affine_inverse(reference), bone_frames[frame_index][bone]))
        hang_on = parent
        if above is not None:
            hang_on = bone_layer[above]
        if is_identity(affines):
            bone_layer[bone] = hang_on
            continue
        bone_layer[bone] = affine_layers(layer_list, 'bone_' + bone, affines, BONE_RADIUS, hang_on,
                                         BONE_TOLERANCE_PIXELS)

    # The attach points: a null layer on each one's bone, at the point (it moves only when a 3D turn moves the point
    # off the bone's plane). It turns and scales with its bone, so its matrix also gives the bone's angle there.
    if with_attach_points:
        for attach_name in sorted(attach_points):
            bone = carrier_of(attach_points[attach_name][0])
            places = []
            for frame_index in range(frame_count):
                x, y = by_part[names[0]][frame_index].attach_points[attach_name][1]
                reference = bases[frame_index]
                if bone is not None:
                    reference = bone_frames[frame_index][bone]
                back = affine_inverse(reference)
                places.append([back[0] * x + back[1] * y + back[4], back[2] * x + back[3] * y + back[5]])
            hang_on = parent
            if bone is not None:
                hang_on = bone_layer[bone]
            layer = {'ty': 3, 'nm': 'attach_' + attach_name,
                     'ks': transform(position={'s': True,
                                               'x': animated([place[0] for place in places], TOLERANCE_PIXELS, 1),
                                               'y': animated([place[1] for place in places], TOLERANCE_PIXELS, 1)})}
            if hang_on is not None:
                layer['parent'] = hang_on
            layer_list.add(layer)

    # The parts: each one's frame relative to its bone (still, unless a 3D turn changes it). Parts that move exactly
    # alike on the same bone (the parts of one eye) share their null layers. A part on a holder (an eye's parts on
    # eye_L) hangs on the holder's own null layer, which hangs on the plane's: the app's face layer moves the holder.
    inner_of = {}
    shared = {}
    holder_layers = {}
    # The parts whose outline is worked out anew every frame (the beak) and whose plane turns over: their outlines are
    # written in the pixels of the layer they hang on, with the plane's map of each frame (part name -> the maps).
    baked = {}
    # How far from its pivot each holder's parts reach (an eyelid reaches well beyond the eye): its keys are kept to
    # that reach.
    holder_reach = {}
    for name in names:
        holder = by_part[name][0].holder
        if holder is not None:
            reach = holder_reach.get(holder[0], 1.0)
            for path in by_part[name][0].paths:
                for point in path['v']:
                    reach = max(reach, math.hypot(point[0] - holder[1][0], point[1] - holder[1][1]))
            holder_reach[holder[0]] = min(reach, FACE_PART_RADIUS)
    for name in names:
        items = by_part[name]
        radius = max(items[0].radius, 1.0)
        if items[0].kept:
            # A face part moves inside its plane (a raised brow, a puffed cheek), away from where the plane's keys
            # are measured: they are kept as close as a bone's.
            radius = max(radius, FACE_PART_RADIUS)
        # A part whose bone turned over hangs on a bone further up: its plane carries that bone's whole motion (a
        # spin), and other parts that move alike may share the plane (the beak on the tongue's): its keys are kept as
        # close as a bone's.
        skipped = items[0].bone
        while skipped is not None and skipped not in usable:
            if skipped in turned_over:
                radius = max(radius, BONE_RADIUS)
            skipped = bone_parents[skipped]
        bone = carrier_of(items[0].bone)
        holder = items[0].holder
        affines = []
        for frame_index in range(frame_count):
            reference = bases[frame_index]
            if bone is not None:
                reference = bone_frames[frame_index][bone]
            frame = items[frame_index].frame
            if holder is not None:
                # The plane alone: the part's frame without its holder's move.
                frame = affine_multiply(frame, affine_inverse(holder_affine_of(holder,
                                                                               items[frame_index].holder_numbers)))
            affines.append(affine_multiply(affine_inverse(reference), frame))
        # A part whose outline is worked out anew every frame (the beak) does not ride a plane that turns over: about
        # a plane seen edge-on, between two frames its outline collapsed with the plane (the beak shrank to a stub as
        # he passed side-on in the spin). Its outline is written in the pixels of the layer the plane hangs on.
        if items[0].kind != 'affine' and turns_over(affines):
            baked[name] = affines
            affines = [IDENTITY_AFFINE] * frame_count
        signature = (bone, tuple(tuple(round(value, 3) for value in affine) for affine in affines))
        if signature in shared:
            plane_index = shared[signature]
        else:
            hang_on = parent
            if bone is not None:
                hang_on = bone_layer[bone]
            plane_index = affine_layers(layer_list, name, affines, radius, hang_on, middle=rest_middle(items[0]))
            shared[signature] = plane_index
        if holder is None:
            inner_of[name] = plane_index
            continue
        key = (plane_index, holder[0])
        if key not in holder_layers:
            holder_layers[key] = holder_layer(layer_list, holder, [item.holder_numbers for item in items],
                                              holder_reach[holder[0]], plane_index)
        inner_of[name] = holder_layers[key]

    # The drawn layers, one per slot, nearest first in the file (Lottie draws the first layer on top).
    drawn = []
    for slot_index in range(len(slots) - 1, -1, -1):
        name = slots[slot_index]
        items = by_part[name]
        shown = []
        # A part the app switches on is written as if shown: its switch is its shape group's opacity.
        switched = getattr(items[0], 'switched', False)
        in_slot = []
        for frame_index in range(frame_count):
            here = placements[frame_index].get(name) == slot_index
            in_slot.append(here)
            seen = items[frame_index].opacity
            if switched:
                seen = 1.0
            shown.append(seen * 100.0 if here else 0.0)
        opacity = slot_opacity(shown, in_slot)
        if items[0].group_carried is not None:
            # The group's precomposition, right above its carrier, shown while the carrier is in this slot.
            carrier_here = []
            for frame_index in range(frame_count):
                if placements[frame_index].get(name) == slot_index:
                    carrier_here.append(100.0)
                else:
                    carrier_here.append(0.0)
            group_layer = {'ty': 0, 'nm': items[0].group_carried, 'refId': items[0].group_carried,
                           'w': canvas[0], 'h': canvas[1], 'parent': inner_of[name],
                           'ks': transform(opacity=animated(carrier_here, 0.4, 1, hold=True)),
                           'masksProperties': mask_of(items[0].paths)}
            drawn.append(group_layer)
        if items[0].kind == 'affine':
            layer = {'ty': 4, 'nm': name, 'parent': inner_of[name], 'ks': transform(opacity=opacity),
                     'shapes': [shape_group(items, max(items[0].radius, 1.0))]}
            if items[0].mask is not None:
                layer['masksProperties'] = mask_of(items[0].mask)
        else:
            tolerance = PATH_TOLERANCE_PIXELS
            outlines = [item.paths[0] for item in items]
            if name in baked:
                carried = []
                for frame_index in range(frame_count):
                    carried.append(carry_path(outlines[frame_index], baked[name][frame_index]))
                outlines = carried
            paths = fill_hidden_paths(outlines, visible_of[name])
            path_items = [{'ty': 'sh', 'ks': animated_path(paths, tolerance)},
                          {'ty': 'fl', 'c': {'a': 0, 'k': color_of(items[0].color)}, 'o': {'a': 0, 'k': 100},
                           'r': 1}]
            layer = {'ty': 4, 'nm': name, 'parent': inner_of[name], 'ks': transform(opacity=opacity),
                     'shapes': [{'ty': 'gr', 'nm': name, 'it': path_items + [{'ty': 'tr'}]}]}
        drawn.append(layer)
    for layer in drawn:
        layer_list.add(layer)


def rest_middle(item):
    """The middle of the box round the rest outline of the drawn part [item] (canvas pixels), or None when it has no
    outline of its own (a part whose outline changes every frame)."""
    if item.kind != 'affine':
        return None
    xs = []
    ys = []
    for path in item.paths:
        for point in path['v']:
            xs.append(point[0])
            ys.append(point[1])
    if not xs:
        return None
    return ((min(xs) + max(xs)) / 2.0, (min(ys) + max(ys)) / 2.0)


def turns_over(affines):
    """True when the affine maps [affines] (one per frame) turn over during the clip: the sign of their area changes
    (a plane seen from its front, then from its back)."""
    first = affines[0][0] * affines[0][3] - affines[0][1] * affines[0][2]
    for affine in affines:
        area = affine[0] * affine[3] - affine[1] * affine[2]
        if (area > 0) != (first > 0):
            return True
    return False


def holder_affine_of(holder, numbers):
    """The affine map of a holder ((name, pivot)) with [numbers] (move x, move y, turn, scale x, scale y), as
    parts.py's holder_affine."""
    name, pivot = holder
    move_x, move_y, turn, scale_x, scale_y = numbers
    about = affine_from_parts(pivot[0] + move_x, pivot[1] + move_y, turn, scale_x, scale_y)
    return affine_multiply(about, affine_translate(-pivot[0], -pivot[1]))


def holder_layer(layer_list, holder, numbers, radius, parent):
    """Adds the null layer of a holder ((name, pivot); an eye's holder eye_L) on the plane's layer [parent]: its
    anchor is the holder's pivot, so a pose's scale or turn of it (the app's face layer widening an eye) acts about
    the eye's middle. [numbers]: the holder's (move x, move y, turn, scale x, scale y) per frame. Gives back its
    index."""
    name, pivot = holder
    turn_tolerance = math.degrees(TOLERANCE_PIXELS / max(radius, 1.0))
    scale_tolerance = 100.0 * TOLERANCE_PIXELS / max(radius, 1.0)
    ks = transform(anchor={'a': 0, 'k': [rounded(pivot[0], 2), rounded(pivot[1], 2)]},
                   position=animated([[pivot[0] + values[0], pivot[1] + values[1]] for values in numbers],
                                     TOLERANCE_PIXELS, 2),
                   rotation=animated([values[2] for values in numbers], turn_tolerance, 2),
                   scale=animated([[values[3] * 100.0, values[4] * 100.0] for values in numbers], scale_tolerance, 2))
    return layer_list.add({'ty': 3, 'nm': name, 'ks': ks, 'parent': parent})


def head_tilt_layer(parent):
    """The still top bone head_tilt (see HEAD_TILT_PIVOT), on [parent] (an index, or None)."""
    pivot = [HEAD_TILT_PIVOT[0], HEAD_TILT_PIVOT[1]]
    layer = {'ty': 3, 'nm': 'head_tilt', 'ks': transform(anchor={'a': 0, 'k': pivot}, position={'a': 0, 'k': pivot})}
    if parent is not None:
        layer['parent'] = parent
    return layer


def prepare(frames, carriers):
    """Adds to every drawn item what the writer needs: its local move as numbers, the frame it is relative to (the
    carrier of its group), and the group it carries."""
    for frame in frames:
        carrier_frames = {}
        for item in frame:
            for group, carrier in carriers.items():
                if item.name == carrier:
                    carrier_frames[group] = item.frame
        for item in frame:
            item.relative_to = None
            item.group_carried = None
            if item.group is not None:
                item.relative_to = carrier_frames[item.group]
            for group, carrier in carriers.items():
                if item.name == carrier:
                    item.group_carried = group


def write_clip(path, frames, name, avatar=False, avatar_template=None):
    """Writes the clip [frames] (lists of drawn items, one list per frame at 60 frames a second) to the file [path].
    [avatar]: the clip shows Gallito in his disc, on the 2000 x 1500 canvas of [avatar_template] (the designers' avatar
    file of the same clip): its disc, its frame's motion and the layers around Gallito in the composition "inside" (a
    shadow on the disc) are kept as they are, and Gallito replaces their character layer ("av_char")."""
    from engine.frame import GROUP_CARRIERS
    # A part that never shows in the clip is left out, except a face part (the app's face layer may show it).
    shown = set()
    for frame in frames:
        for item in frame:
            if item.opacity > 0.001 or item.kept:
                shown.add(item.name)
                if item.group is not None:
                    shown.add(GROUP_CARRIERS[item.group])
    frames = [[item for item in frame if item.name in shown] for frame in frames]
    prepare(frames, GROUP_CARRIERS)
    # frames holds frames 0 to N; the layers end at N (the player shows up to just before N, then N itself).
    frame_count = len(frames)
    out_point = frame_count - 1
    canvas = (1000, 1000)
    assets = []

    # The groups: each is a precomposition of its parts, relative to its carrier.
    for group, carrier in GROUP_CARRIERS.items():
        names = []
        for item in frames[0]:
            if item.group == group and item.name not in names:
                names.append(item.name)
        if not names:
            continue
        group_frames = [[item for item in frame if item.group == group] for frame in frames]
        inner = LayerList(out_point)
        write_composition(inner, group_frames, names, None, frame_count, canvas)
        assets.append({'id': group, 'layers': list(reversed_order(inner.layers))})

    # The character: every part that is not in a group.
    loose_names = []
    for item in frames[0]:
        if item.group is None and item.name not in loose_names:
            loose_names.append(item.name)
    loose_frames = [[item for item in frame if item.group is None] for frame in frames]

    if not avatar:
        character = LayerList(out_point)
        tilt_index = character.add(head_tilt_layer(None))
        write_composition(character, loose_frames, loose_names, tilt_index, frame_count, canvas,
                          with_attach_points=True)
        document = {'v': '5.7.0', 'fr': FRAME_RATE, 'ip': 0, 'op': out_point, 'w': canvas[0], 'h': canvas[1],
                    'nm': name, 'ddd': 0, 'assets': assets, 'layers': list(reversed_order(character.layers))}
    else:
        template = json.load(open(avatar_template))
        inside = None
        for asset in template['assets']:
            if asset['id'] == 'inside':
                inside = asset['layers']
        # The layers kept around Gallito, numbered as they are; ours are numbered after them.
        kept = []
        for layer in inside:
            if layer['nm'] in KEPT_IN_DISC:
                kept.append(layer)
        start = max([layer['ind'] for layer in kept] + [0])
        character = LayerList(out_point, start)
        fit_index = character.add({'ty': 3, 'nm': 'fit', 'ks': transform(
            position={'a': 0, 'k': [AVATAR_MOVE[0], AVATAR_MOVE[1]]},
            scale={'a': 0, 'k': [AVATAR_SCALE * 100.0, AVATAR_SCALE * 100.0]})})
        tilt_index = character.add(head_tilt_layer(fit_index))
        write_composition(character, loose_frames, loose_names, tilt_index, frame_count, canvas,
                          with_attach_points=True)
        # Gallito takes the place of their character layer: kept layers above it stay above, the rest below.
        inside_layers = []
        placed = False
        for layer in inside:
            if layer['nm'] == 'av_char':
                inside_layers.extend(reversed_order(character.layers))
                placed = True
            elif layer['nm'] in KEPT_IN_DISC:
                inside_layers.append(layer)
        if not placed:
            inside_layers = list(reversed_order(character.layers)) + inside_layers
        for layer in inside_layers:
            layer['op'] = out_point
        assets.append({'id': 'inside', 'layers': inside_layers})
        root_layers = template['layers']
        for layer in root_layers:
            layer['op'] = out_point
        document = {'v': '5.7.0', 'fr': FRAME_RATE, 'ip': 0, 'op': out_point, 'w': template['w'],
                    'h': template['h'], 'nm': name, 'ddd': 0, 'assets': assets, 'layers': root_layers}
    with open(path, 'w') as handle:
        json.dump(document, handle, separators=(',', ':'))


# The layers of the designers' avatar composition "inside" that are kept as they are (the rest is Gallito, rebuilt).
KEPT_IN_DISC = ['av_shadow', 'av_shadow_scale', 'offset']


def reversed_order(layers):
    """The layers in file order. Null layers draw nothing, so their place does not matter; drawn layers were added
    nearest first, which is Lottie's top-first order. Nulls go first so a parent is read before its children."""
    nulls = [layer for layer in layers if layer['ty'] == 3]
    drawn = [layer for layer in layers if layer['ty'] != 3]
    return nulls + drawn
