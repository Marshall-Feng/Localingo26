"""Gallito's nightcap: a soft cap on his head that the app shows late at night.

What this file does: it adds the nightcap to the 3D model: two bones and a few flat parts in his own palette, so the
cap moves with his head through every clip (a turn, a bow, a hop, a doze). The cap is the slumped cone, one soft cone, deep blue with
three small yellow stars, an off-white cuff and pompom. It stands on his head, leans over to the screen's right and
only its point curls down, the pompom just past his head's top corner. The cone is drawn from one center
line (SPINE) that narrows evenly (WIDTHS), cut in two at a round knee (KNEE): the crown ends in a circle and the tip
starts with a slightly smaller circle about the same point, the tip bone's pivot, so the tip swings with no seam.
Every part faces the viewer like his round body, and the knee is on his middle line, so the cap stays in one piece
when he turns. The cap hides his comb: the app switches the comb off while he wears it (a cone could not cover it).

The parts, by name: nightcap_tip and nightcap_pompom (on the bone nightcap_tip), nightcap_crown, nightcap_stars and
nightcap_cuff (on the bone nightcap). They are in every clip and hidden at rest; the app shows them by setting the
opacity of each part's shape group (the group "<part>_0" of the layer "<part>", see NIGHTCAP_PARTS), which the writer
keeps apart from the opacity that picks the part's place in the drawing order.

How it fits: model/gallito.py build calls add_nightcap for every clip and rest_pose hides the parts; build.py
gives every clip the tip's swing (follow_through). The app's StageGallito shows the cap late at night and hides the
comb under it.
"""
import math

from engine.parts import Billboard
from engine.rig import Bone, bone_transforms

# The colors: all from his palette (the theme tools map them): deep blue, off-white, yellow.
DEEP_BLUE = '#0e48c2'
OFF_WHITE = '#f3f5fb'
YELLOW = '#ffc93c'

# Where the cap's bone turns (the top of his head, on his body's axis) and the depth the cap is drawn at: in front of
# his body (0), behind his wings (about -76 to -105 at rest) and his eyes (-170). The depth is measured at the bone's
# pivot, on his turning axis, so it is the same from every side: with his back turned the cap still covers his head.
CAP_PIVOT = [500.0, 420.0, 0.0]
CAP_DEPTH = -60.0

# The parts of the cap, farthest first (the app's StageGallito copies these names).
NIGHTCAP_PARTS = ['nightcap_tip', 'nightcap_pompom', 'nightcap_crown', 'nightcap_stars', 'nightcap_cuff']

# The cone's shape, in canvas pixels of the rest drawing (his head's top is at y 389, his brows start at y 450).
# SPINE: points the cone's center line passes through, from the middle of its base (under the cuff) to its point.
# WIDTHS: (how far along the center line, 0 at the base and 1 at the point; half the cone's width there). Between two
# entries the width changes evenly, so the cone narrows like a real cone.
# KNEE: how far along the center line the tip bends off the crown (its bone's pivot is there, on his middle line).
SPINE = [(500, 418), (500, 370), (500, 332), (520, 290), (562, 262), (614, 256), (654, 276), (676, 310)]
WIDTHS = [(0.0, 116.0), (0.2, 94.0), (1.0, 22.0)]
KNEE = 0.2

# The tip's round start is this much smaller than the crown's round end, so it stays hidden under the crown when the
# tip swings and when his head nods a little.
ROOT_SHRINK = 0.92

# The pompom: its radius, and how far past the point of the cone its middle is.
POMPOM_RADIUS = 26.0
POMPOM_SHIFT = 8.0

# The cuff: a soft rolled band around his head, above his brows (a closed outline).
CUFF = [(368, 406), (432, 396), (500, 400), (568, 396), (632, 406), (638, 425), (628, 442), (568, 435), (500, 441),
        (432, 435), (372, 442), (362, 425)]

# The stars on the crown: (middle x, middle y, radius, turn in degrees).
STARS = [(448, 376, 14, 8), (552, 362, 12, -10), (500, 306, 11, 18)]


def smooth_path(points):
    """A smooth closed path through [points] ((x, y) pairs, canvas pixels): each vertex's handles point along the line
    from the point before to the point after (a Catmull-Rom curve)."""
    count = len(points)
    vertices = []
    ins = []
    outs = []
    for index in range(count):
        here = points[index]
        before = points[(index - 1) % count]
        after = points[(index + 1) % count]
        handle_x = (after[0] - before[0]) / 6.0
        handle_y = (after[1] - before[1]) / 6.0
        vertices.append([here[0], here[1]])
        ins.append([-handle_x, -handle_y])
        outs.append([handle_x, handle_y])
    return {'c': True, 'v': vertices, 'i': ins, 'o': outs}


def circle(middle_x, middle_y, radius):
    """A closed circle path of four cubic quarters."""
    k = 0.5523 * radius
    return {'c': True,
            'v': [[middle_x + radius, middle_y], [middle_x, middle_y + radius], [middle_x - radius, middle_y],
                  [middle_x, middle_y - radius]],
            'i': [[0.0, -k], [k, 0.0], [0.0, k], [-k, 0.0]],
            'o': [[0.0, k], [-k, 0.0], [0.0, -k], [k, 0.0]]}


def star(middle_x, middle_y, radius, turn):
    """A small five-pointed star with straight sides around (middle_x, middle_y), turned [turn] degrees."""
    vertices = []
    for index in range(10):
        angle = math.radians(turn - 90.0 + 36.0 * index)
        reach = radius
        if index % 2 == 1:
            reach = radius * 0.48
        vertices.append([middle_x + reach * math.cos(angle), middle_y + reach * math.sin(angle)])
    corners = []
    for unused in vertices:
        corners.append([0.0, 0.0])
    outs = []
    for corner in corners:
        outs.append(list(corner))
    return {'c': True, 'v': vertices, 'i': corners, 'o': outs}


class CenterLine:
    """The cone's center line: a smooth curve through [points] (a Catmull-Rom curve, sampled finely), with its
    half-width profile [widths] (see WIDTHS). It answers where a point some way along it is, which way the line runs
    there, and where the cone's two sides are."""

    def __init__(self, points, widths):
        self.points = catmull_rom(points, 40)
        # How far along the curve each sample is, in canvas pixels.
        self.lengths = [0.0]
        for index in range(1, len(self.points)):
            before = self.points[index - 1]
            here = self.points[index]
            step = math.hypot(here[0] - before[0], here[1] - before[1])
            self.lengths.append(self.lengths[-1] + step)
        self.total = self.lengths[-1]
        self.widths = widths

    def place(self, fraction):
        """The point [fraction] of the way along the line (0 at the base, 1 at the point) and the line's direction
        there (a unit vector): ((x, y), (dx, dy))."""
        wanted = fraction * self.total
        index = 1
        while index < len(self.lengths) - 1 and self.lengths[index] < wanted:
            index = index + 1
        before = self.points[index - 1]
        here = self.points[index]
        span = self.lengths[index] - self.lengths[index - 1]
        share = 0.0
        if span > 0.0:
            share = (wanted - self.lengths[index - 1]) / span
        share = max(0.0, min(1.0, share))
        point = (before[0] + (here[0] - before[0]) * share, before[1] + (here[1] - before[1]) * share)
        length = math.hypot(here[0] - before[0], here[1] - before[1])
        direction = ((here[0] - before[0]) / length, (here[1] - before[1]) / length)
        return point, direction

    def half_width(self, fraction):
        """Half the cone's width [fraction] of the way along the line: it changes evenly between two entries of
        [widths]."""
        for index in range(1, len(self.widths)):
            start_fraction, start_half = self.widths[index - 1]
            end_fraction, end_half = self.widths[index]
            if fraction <= end_fraction:
                share = (fraction - start_fraction) / (end_fraction - start_fraction)
                return start_half + (end_half - start_half) * share
        return self.widths[-1][1]

    def side(self, fraction, sign):
        """A point on the cone's side [fraction] of the way along: on the left of the line for [sign] 1, on its
        right for -1."""
        point, direction = self.place(fraction)
        across = (-direction[1], direction[0])
        half = self.half_width(fraction)
        return (point[0] + sign * across[0] * half, point[1] + sign * across[1] * half)


def catmull_rom(points, steps):
    """A smooth open curve through [points]: [steps] samples between each two points, the last point included."""
    samples = []
    count = len(points)
    for index in range(count - 1):
        before = points[max(0, index - 1)]
        start = points[index]
        end = points[index + 1]
        after = points[min(count - 1, index + 2)]
        for step in range(steps):
            t = step / float(steps)
            samples.append((curve_value(before[0], start[0], end[0], after[0], t),
                            curve_value(before[1], start[1], end[1], after[1], t)))
    samples.append(points[-1])
    return samples


def curve_value(before, start, end, after, t):
    """One coordinate of a Catmull-Rom curve between [start] and [end] at [t] (0 to 1)."""
    t2 = t * t
    t3 = t2 * t
    return 0.5 * (2.0 * start + (end - before) * t
                  + (2.0 * before - 5.0 * start + 4.0 * end - after) * t2
                  + (-before + 3.0 * start - 3.0 * end + after) * t3)


def half_circle(middle, radius, from_direction, through_direction, count):
    """[count] - 1 points on the half circle about [middle] that starts in [from_direction] and passes through
    [through_direction] (both unit vectors), its two ends left out."""
    start = math.atan2(from_direction[1], from_direction[0])
    through = math.atan2(through_direction[1], through_direction[0])
    # Go a half turn one way or the other: the way whose middle is [through].
    turn = math.pi
    middle_angle = start + math.pi / 2.0
    if abs(math.remainder(middle_angle - through, 2.0 * math.pi)) > 0.1:
        turn = -math.pi
    points = []
    for index in range(1, count):
        angle = start + turn * index / float(count)
        points.append((middle[0] + radius * math.cos(angle), middle[1] + radius * math.sin(angle)))
    return points


def cone_outlines(line, knee):
    """The outlines of the crown (the base to the knee, ending in a half circle) and of the tip (the knee to the
    point, starting with a slightly smaller half circle about the same middle and ending round), as lists of points.
    Gives back (crown, tip, the knee's middle, the point's middle)."""
    knee_point, knee_direction = line.place(knee)
    knee_radius = line.half_width(knee)
    left = (-knee_direction[1], knee_direction[0])
    right = (knee_direction[1], -knee_direction[0])
    backward = (-knee_direction[0], -knee_direction[1])
    # The crown: up its left side, round over the knee, down its right side (the base is hidden under the cuff).
    crown = []
    for index in range(6):
        crown.append(line.side(knee * index / 5.0, 1))
    crown.extend(half_circle(knee_point, knee_radius, left, knee_direction, 6))
    for index in range(5, -1, -1):
        crown.append(line.side(knee * index / 5.0, -1))
    # The tip: along its left side to the point, round over the point, back along its right side, round under the
    # knee.
    end_point, end_direction = line.place(1.0)
    end_left = (-end_direction[1], end_direction[0])
    tip = []
    for index in range(7):
        tip.append(line.side(knee + (1.0 - knee) * index / 6.0, 1))
    tip.extend(half_circle(end_point, line.half_width(1.0), end_left, end_direction, 4))
    for index in range(6, -1, -1):
        tip.append(line.side(knee + (1.0 - knee) * index / 6.0, -1))
    tip.extend(half_circle(knee_point, knee_radius * ROOT_SHRINK, right, backward, 6))
    return crown, tip, knee_point, end_point


def add_nightcap(bones, parts):
    """Adds the cap's two bones to [bones] (after the body) and its parts to [parts] (model/gallito.py build())."""
    line = CenterLine(SPINE, WIDTHS)
    crown, tip, knee_point, end_point = cone_outlines(line, KNEE)
    end_direction = line.place(1.0)[1]
    pompom_x = end_point[0] + end_direction[0] * POMPOM_SHIFT
    pompom_y = end_point[1] + end_direction[1] * POMPOM_SHIFT
    bones.append(Bone('nightcap', 'body', list(CAP_PIVOT)))
    bones.append(Bone('nightcap_tip', 'nightcap', [knee_point[0], knee_point[1], 0.0]))
    stars = []
    for middle_x, middle_y, radius, turn in STARS:
        stars.append(star(middle_x, middle_y, radius, turn))
    # Every part measures its depth at the cap's pivot (the same from every side); the small biases keep the cap's
    # own order, farthest first: the tip and its pompom, the crown (over the tip's root), its stars, the cuff in front.
    anchor = ('nightcap', list(CAP_PIVOT))
    parts.append(Billboard('nightcap_tip', DEEP_BLUE, [smooth_path(tip)], 'nightcap_tip', aspect=1.0, depth_z=0.0,
                           depth_anchor=anchor, depth_bias=CAP_DEPTH + 0.4, kept=True, switched=True))
    parts.append(Billboard('nightcap_pompom', OFF_WHITE, [circle(pompom_x, pompom_y, POMPOM_RADIUS)], 'nightcap_tip',
                           aspect=1.0, depth_z=0.0, depth_anchor=anchor, depth_bias=CAP_DEPTH + 0.3, kept=True,
                           switched=True))
    parts.append(Billboard('nightcap_crown', DEEP_BLUE, [smooth_path(crown)], 'nightcap', aspect=1.0, depth_z=0.0,
                           depth_anchor=anchor, depth_bias=CAP_DEPTH, kept=True, switched=True))
    parts.append(Billboard('nightcap_stars', YELLOW, stars, 'nightcap', aspect=1.0, depth_z=0.0,
                           depth_anchor=anchor, depth_bias=CAP_DEPTH - 0.1, kept=True, switched=True))
    parts.append(Billboard('nightcap_cuff', OFF_WHITE, [smooth_path(CUFF)], 'nightcap', aspect=1.0, depth_z=0.0,
                           depth_anchor=anchor, depth_bias=CAP_DEPTH - 0.2, kept=True, switched=True))


def show_nightcap(pose, shown):
    """Shows the cap's parts in [pose] by [shown] (0 hidden, 1 shown): for previews; the app switches
    the cap on itself."""
    for name in NIGHTCAP_PARTS:
        pose.set(name + '.o', shown)


# The tip's swing: a soft pendulum hung at the knee. It is pushed by the knee's acceleration on the screen and by the
# cap's turn, lags behind them and settles; and it hangs: when his head leans, the tip turns back toward the ground
# by GRAVITY of the lean, as cloth does. Its numbers: how stiff it is (a swing of about 0.6 s), how fast it settles,
# how far a push throws it, the most it swings either way, and how much of a lean the tip gives back.
SWING_STIFFNESS = 110.0
SWING_DAMPING = 6.5
SWING_THROW = 0.9
SWING_TURN_THROW = 2.5
SWING_LIMIT = 40.0
GRAVITY = 0.6


def follow_through(bones, pose_at, frames, loop):
    """The tip's swing in degrees (for the channel nightcap_tip.rz) at each frame 0 to [frames] of a clip whose pose at
    a frame is [pose_at], with the model's [bones]. A loop is run three times and its last round kept, so it joins
    without a jump; a one-shot starts at rest and its last fifth eases back to rest, so it joins the next clip."""
    step = 1.0 / 60.0
    # Where the knee is on the screen at each frame, and how far the cap leans there (degrees, clockwise).
    places = []
    for frame in range(frames + 1):
        transforms = bone_transforms(bones, pose_at(frame))
        point = transforms['nightcap_tip'].point([0.0, 0.0, 0.0])
        side = transforms['nightcap'].vector([1.0, 0.0, 0.0])
        places.append((point[0], point[1], math.degrees(math.atan2(side[1], side[0]))))

    def place_at(frame):
        # A loop's frames repeat (its last frame is its first); a one-shot holds its ends.
        if loop:
            return places[frame % frames]
        return places[max(0, min(frames, frame))]

    # A loop is run three times round (its frames 0 to frames - 1) and its last round kept; a one-shot once.
    rounds = 1
    count = frames + 1
    if loop:
        rounds = 3
        count = frames
    angle = 0.0
    speed = 0.0
    swings = []
    for unused in range(rounds):
        swings = []
        for frame in range(count):
            before = place_at(frame - 1)
            here = place_at(frame)
            after = place_at(frame + 1)
            # The knee's acceleration (canvas pixels per second squared): a move to the right throws the tip left (a
            # turn the other way), a rise throws it down. The cap's own turn drags it behind.
            push_x = (after[0] - 2.0 * here[0] + before[0]) / (step * step)
            push_y = (after[1] - 2.0 * here[1] + before[1]) / (step * step)
            turn_speed = (after[2] - before[2]) / (2.0 * step)
            push = -SWING_THROW * push_x * 0.01 + SWING_THROW * push_y * 0.005 - SWING_TURN_THROW * turn_speed * 0.1
            # Where the tip would hang: back toward the ground by part of the cap's lean.
            hanging = -GRAVITY * here[2]
            acceleration = -SWING_STIFFNESS * (angle - hanging) - SWING_DAMPING * speed + push
            speed = speed + acceleration * step
            angle = angle + speed * step
            angle = max(-SWING_LIMIT, min(SWING_LIMIT, angle))
            swings.append(angle)
    if loop:
        # The loop's last frame is its first.
        swings.append(swings[0])
        return swings
    # A one-shot ends at rest: its last fifth eases any swing left back to 0.
    settle_from = int(frames * 0.8)
    for frame in range(settle_from, frames + 1):
        fade = (frame - settle_from) / float(max(1, frames - settle_from))
        fade = 0.5 - 0.5 * math.cos(math.pi * fade)
        swings[frame] = swings[frame] * (1.0 - fade)
    return swings
