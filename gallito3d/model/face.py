"""Gallito's face rig: the face parts added to the model for the app's face layer.

What this file does: it adds the parts the face layer shows over any clip: brows, cheek pouches
(each with a soft crease under it) and blush, hidden at rest. With the designers' closed line and happy arch, and each
eye's holder bone (eye_L, eye_R), they are written into every clip even where the clip never shows them, so the app can
show them over any motion. It also moves the designers' own brows (the confused and thinking clips) onto the new brows:
their motion becomes the brows' channels.

The parts, by name (L and R are the left and right of the screen):
- brow_L, brow_R: the designers' brow outlines, level above each eye, on the face's plane, in the face's group (drawn
  over the eyes, clipped by his outline). Hidden at rest (brow_L.o = 0); they move with brow_L.lx.ly.lr.lsx.lsy.
- cheek_L, cheek_R and crease_L, crease_R: round pouches in his own blue (86 by 80 canvas pixels) that puff out past his
  outline, with a crease (the wing blue at 45 percent) 7 pixels below each. They are drawn just above the face's group
  and under the beak, so his right wing passes over them and his left wing under them, as over his face. At rest their
  scale is 0 (cheek_L.lsx and.lsy = 0, one channel for the pouch and its crease); they grow from a point beside the
  beak.
- blush_L, blush_R: pink ovals under the eyes (the tongue's pink at 85 percent), on each eye's plane. Hidden at rest.

How it fits: model/gallito.py build calls add_face_parts; rest_pose takes REST_VALUES; clips/common.py calls
designers_brows for a clip whose designers' file has brows.
"""
import math

from engine.geometry import affine_inverse, affine_multiply, affine_point, affine_translate, bounds_of, carry_path
from engine.parts import Card, SurfaceDecal

# The colors of the new parts: all are colors already in his palette (the theme tools map them).
BROW_COLOR = '#0b1d57'
BODY_COLOR = '#2486ff'
CREASE_COLOR = '#1569ec'
BLUSH_COLOR = '#ff7c9c'
CREASE_ALPHA = 0.45
BLUSH_ALPHA = 0.85

# The brows' place at rest: level, above each eye's middle (canvas pixels).
BROW_MIDDLE_Y = 470.0

# The cheeks: the pouch's half width and half height, its middle's distance from the body's middle, its height, and the
# point beside the beak it grows from (canvas pixels). The crease is the same oval moved down.
CHEEK_HALF_WIDTH = 86.0
CHEEK_HALF_HEIGHT = 80.0
CHEEK_MIDDLE_OUT = 118.0
CHEEK_MIDDLE_Y = 654.0
CHEEK_PIVOT_OUT = 42.0
CHEEK_PIVOT_Y = 642.0
CREASE_DROP = 7.0

# The blush ovals: half width, half height, how far the middle sits inward of the eye's middle, and its height.
BLUSH_HALF_WIDTH = 23.0
BLUSH_HALF_HEIGHT = 11.0
BLUSH_MIDDLE_IN = 6.0
BLUSH_MIDDLE_Y = 602.0

# The depth of the face's skin (model/gallito.py FACE_SKIN_Z): the cheeks are drawn just in front of it.
CHEEK_DEPTH_STEP = 0.5

# Where the brows and the blush measure their depth in the face's group: a point in front of the eyes, so they are
# drawn over every eye part.
FACE_FRONT_POINT = [500.0, 540.0, -205.0]

# The face parts that are written into every clip, even one that never shows them.
FACE_PARTS = ['brow_L', 'brow_R', 'cheek_L', 'cheek_R', 'crease_L', 'crease_R', 'blush_L', 'blush_R',
              'closed_L', 'closed_R', 'arch_L', 'arch_R']

# The face parts' rest values: hidden, or at scale 0 (the pouch and its crease share the cheek's channels).
REST_VALUES = {
    'brow_L.o': 0.0, 'brow_R.o': 0.0,
    'blush_L.o': 0.0, 'blush_R.o': 0.0,
    'cheek_L.lsx': 0.0, 'cheek_L.lsy': 0.0, 'cheek_R.lsx': 0.0, 'cheek_R.lsy': 0.0,
}


def oval(middle_x, middle_y, half_width, half_height):
    """A closed path of four cubic quarters: an oval around (middle_x, middle_y)."""
    k = 0.5523
    return {'c': True,
            'v': [[middle_x + half_width, middle_y], [middle_x, middle_y + half_height],
                  [middle_x - half_width, middle_y], [middle_x, middle_y - half_height]],
            'i': [[0.0, -half_height * k], [half_width * k, 0.0], [0.0, half_height * k], [-half_width * k, 0.0]],
            'o': [[0.0, half_height * k], [-half_width * k, 0.0], [0.0, -half_height * k], [half_width * k, 0.0]]}


class PlaneCard(Card):
    """A Card on a given plane (z = plane_z + slope_x (x - center x) + slope_y (y - center y) at rest) whose outline is
    anywhere on it: the brows ride the plane the designers' face shapes ride, measured about its own center."""

    def __init__(self, name, color, paths, bone, plane, **options):
        plane_z, slope_x, slope_y, center = plane
        Card.__init__(self, name, color, paths, bone, plane_z, slope_x, slope_y, **options)
        self.center = center


def neutral_brow(shapes, side):
    """The rest outline of a brow: the designers' brow of that side, turned level and moved above the eye's middle.
    Gives back (paths, middle, affine): the affine carries the designers' rest outline onto it."""
    color, paths = shapes['brow_' + side]
    # Level: the turn of the line between its leftmost and rightmost points, undone about its middle.
    points = paths[0]['v']
    leftmost = min(points, key=lambda point: point[0])
    rightmost = max(points, key=lambda point: point[0])
    turn = math.degrees(math.atan2(rightmost[1] - leftmost[1], rightmost[0] - leftmost[0]))
    left, top, right, bottom = bounds_of(paths)
    old_middle = ((left + right) / 2.0, (top + bottom) / 2.0)
    mirror = 1.0 if side == 'L' else -1.0
    middle = (500.0 - 69.36 * mirror, BROW_MIDDLE_Y)
    radians = math.radians(-turn)
    level = (math.cos(radians), -math.sin(radians), math.sin(radians), math.cos(radians), 0.0, 0.0)
    affine = affine_multiply(affine_translate(middle[0], middle[1]),
                             affine_multiply(level, affine_translate(-old_middle[0], -old_middle[1])))
    return [carry_path(path, affine) for path in paths], middle, affine


def add_face_parts(parts, shapes, surface, face_plane, face_skin_z, eye_planes):
    """Adds the face parts to [parts]: brows on [face_plane] ((plane_z, slope_x, slope_y, center) of the face, the
    plane the designers' face shapes ride), blush on each eye's plane ([eye_planes]: side -> the eye's white, a part),
    cheeks and creases on the face bone just in front of the face's skin (at depth [face_skin_z]). [shapes] are the
    designers' rest shapes; [surface] is his round body."""
    # The designers' closed line and happy arch (made with the eyes in model/gallito.py) are face parts too.
    for part in parts:
        if part.name in FACE_PARTS:
            part.kept = True
    for side in ('L', 'R'):
        mirror = 1.0 if side == 'L' else -1.0
        # The brow: in the face's group, over the eyes.
        paths, middle, unused = neutral_brow(shapes, side)
        parts.append(PlaneCard('brow_' + side, BROW_COLOR, paths, 'face', face_plane, group='face',
                               local_pivot=middle, depth_anchor=('face', FACE_FRONT_POINT), depth_bias=0.0,
                               kept=True))
        # The blush: on the eye's plane, under the eye.
        eye_middle_x = 500.0 - 69.36 * mirror
        blush = oval(eye_middle_x - BLUSH_MIDDLE_IN * mirror, BLUSH_MIDDLE_Y, BLUSH_HALF_WIDTH, BLUSH_HALF_HEIGHT)
        parts.append(SurfaceDecal('blush_' + side, BLUSH_COLOR, [blush], 'face', surface, plane_of=eye_planes[side],
                                  group='face', alpha=BLUSH_ALPHA, depth_anchor=('face', FACE_FRONT_POINT),
                                  depth_bias=0.5, kept=True))
        # The cheek's pouch and its crease: loose parts (not clipped by his outline), on a plane that fits his body
        # under a small oval at the pouch's middle. Both grow from the same point with the cheek's channels.
        middle_x = 500.0 - CHEEK_MIDDLE_OUT * mirror
        pivot = (500.0 - CHEEK_PIVOT_OUT * mirror, CHEEK_PIVOT_Y)
        inner = oval(middle_x, CHEEK_MIDDLE_Y, 30.0, 30.0)
        plane_z, slope_x, slope_y = surface.fit_plane([inner], (middle_x, CHEEK_MIDDLE_Y))
        plane = (plane_z, slope_x, slope_y, (middle_x, CHEEK_MIDDLE_Y))
        chain = [('cheek_' + side, pivot)]
        anchor = ('body', [500.0, 540.0, face_skin_z])
        pouch = oval(middle_x, CHEEK_MIDDLE_Y, CHEEK_HALF_WIDTH, CHEEK_HALF_HEIGHT)
        crease = oval(middle_x, CHEEK_MIDDLE_Y + CREASE_DROP, CHEEK_HALF_WIDTH, CHEEK_HALF_HEIGHT)
        parts.append(PlaneCard('crease_' + side, CREASE_COLOR, [crease], 'face', plane, local_chain=chain,
                               alpha=CREASE_ALPHA, depth_anchor=anchor, depth_bias=-CHEEK_DEPTH_STEP * 0.8,
                               kept=True))
        parts.append(PlaneCard('cheek_' + side, BODY_COLOR, [pouch], 'face', plane, local_chain=chain,
                               depth_anchor=anchor, depth_bias=-CHEEK_DEPTH_STEP, kept=True))


# ---------------------------------------------------------------------------------------------------------------------
# The designers' brows, moved onto the face's brows

# The designers' bone that carries their face shapes (model/gallito.py CARRIERS).
FACE_CARRIER_LAYER = 'face_move'


def fit_affine(source_points, target_points):
    """The affine map that best carries [source_points] onto [target_points] (least squares), as
    (a, b, c, d, tx, ty)."""
    # Normal equations for x' = a x + b y + tx and y' = c x + d y + ty.
    sums = [[0.0] * 3 for unused in range(3)]
    right_x = [0.0, 0.0, 0.0]
    right_y = [0.0, 0.0, 0.0]
    for (x, y), (target_x, target_y) in zip(source_points, target_points):
        row = [x, y, 1.0]
        for i in range(3):
            for j in range(3):
                sums[i][j] += row[i] * row[j]
            right_x[i] += row[i] * target_x
            right_y[i] += row[i] * target_y
    a, b, tx = solve(sums, right_x)
    c, d, ty = solve(sums, right_y)
    return (a, b, c, d, tx, ty)


def solve(matrix, values):
    """The solution of a 3 by 3 linear system (Cramer's rule)."""
    def determinant(m):
        return (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
                + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]))
    whole = determinant(matrix)
    result = []
    for column in range(3):
        replaced = [list(row) for row in matrix]
        for row in range(3):
            replaced[row][column] = values[row]
        result.append(determinant(replaced) / whole)
    return result


class DesignersBrows:
    """The designers' brows of one clip, re-targeted onto brow_L and brow_R: for each frame, the move, turn and scale
    that carry the brow's rest outline to where the designers' brow is, relative to their face bone (so it rides our
    face bone and its 3D turns, as their shape did when it was brought in as it was)."""

    def __init__(self, source, rest_source, shapes):
        self.source = source
        self.parent_rest = rest_source.world(FACE_CARRIER_LAYER, 0.0)[0]
        self.sides = {}
        for side in ('L', 'R'):
            layer = 'brow_' + side
            if not source.has(layer):
                continue
            local_paths, unused = source.local_paths(layer)
            rest_paths = shapes[layer][1]
            # Their outline in its own units onto the rest outline (the same shape: an affine map, fitted).
            onto_rest = fit_affine([point for path in local_paths for point in path['v']],
                                   [point for path in rest_paths for point in path['v']])
            neutral_paths, middle, to_neutral = neutral_brow(shapes, side)
            # Their outline in its own units onto our neutral outline.
            self.sides[side] = (layer, affine_multiply(to_neutral, onto_rest), middle)

    def apply(self, pose, frame):
        """Sets the brows' channels in [pose] to the designers' brows at [frame]."""
        parent_now = self.source.world(FACE_CARRIER_LAYER, frame)[0]
        back = affine_multiply(self.parent_rest, affine_inverse(parent_now))
        for side, (layer, local_to_neutral, middle) in self.sides.items():
            world, opacity = self.source.world(layer, frame)
            opacity = opacity * self.source.fill_opacity(layer, frame)
            # Where their brow is (relative to their face bone, in rest canvas pixels), as a change of our neutral one.
            placed = affine_multiply(affine_multiply(back, world), affine_inverse(local_to_neutral))
            a, b, c, d, tx, ty = placed
            turn = math.degrees(math.atan2(c, a))
            scale_x = math.hypot(a, c)
            scale_y = (a * d - b * c) / scale_x
            moved = affine_point(placed, middle[0], middle[1])
            name = 'brow_' + side
            pose.set(name + '.lx', moved[0] - middle[0])
            pose.set(name + '.ly', moved[1] - middle[1])
            pose.set(name + '.lr', turn)
            pose.set(name + '.lsx', scale_x)
            pose.set(name + '.lsy', scale_y)
            pose.set(name + '.o', opacity)


def designers_brows(source, rest_source, shapes):
    """The re-targeting of [source]'s brows, or None when the designers' clip has none."""
    if not (source.has('brow_L') or source.has('brow_R')):
        return None
    return DesignersBrows(source, rest_source, shapes)
