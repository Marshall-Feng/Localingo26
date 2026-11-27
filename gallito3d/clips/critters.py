"""Gallito's playful distractions: a butterfly, a falling leaf, a ladybug on his comb, a soap bubble and his own tail
. Also the dizzy pieces the tail chase ends with, which the
tap reactions share.

What this file does: each distraction is one clip of new acting on the 3D rig, from the rest pose back to the rest
pose, written as keyed curves on the rig's channels and on the face controls of clips/face.py. The tail chase is three
clips: the chase itself (critter_tail), then dizzy and dizzy_shake_off, which join on DIZZY_POSE (standing at rest with
his wings hidden). The critters are not in the clips: the app draws them, like the worm. Where each critter is at each
frame is written here too, because his head and eyes follow it; write_paths writes those places, one row per frame
of each clip, into the critter paths file the app reads (so the app never copies the numbers).

The team's rules: his wings are hidden while he moves on his own (they fold away in a clip's first WINGS_FADE frames
and come back in its last, with clips/stage.py's wings_away_during); an eye closes with the upper lid; he keeps one
size; no sad face; short and quick. While he follows a critter his lids open and level (his resting lids read as cross
at phone size).

How it fits: build.py lists CLIPS with the others, writes them to res/raw/gallito_critter_*.json and
gallito_dizzy*.json, and writes the paths with write_paths to res/raw/critter_paths.json. The app's
CritterMove plays the clips on the layer and draws the critters from the paths (CritterPaths in core).
"""
import json
import math

from clips.face import SHUT_LID, apply_controls, full_state
from clips.stage import wings_away, wings_away_during
from engine.animation import Clip, Curve, ease_in, ease_in_out, ease_out, linear
from model.gallito import rest_pose

# Where his head's middle is on the canvas at rest (between the eyes): the point his eyes and head aim from.
HEAD_X = 500.0
HEAD_Y = 540.0

# How many frames his wings take to fold away at the start of a clip or to come back at its end (gallito-idle's quicker
# tempo for short clips).
WINGS_FADE = 10


# ---------------------------------------------------------------------------------------------------------------------
# Small tools.

def curve_value(keys, frame):
    """The value of the keyed curve [keys] (frame, value) or (frame, value, easing) at [frame]."""
    return Curve(keys).at(frame)


def path_point(keys, frame):
    """Where a smooth path through [keys] (frame, x, y) is at [frame]: a curve through every key, without corners
    (each key's direction is set by its two neighbours). Before the first key it is at the first, after the last at
    the last."""
    if frame <= keys[0][0]:
        return keys[0][1], keys[0][2]
    if frame >= keys[-1][0]:
        return keys[-1][1], keys[-1][2]
    count = len(keys)
    index = 0
    while keys[index + 1][0] <= frame:
        index = index + 1
    start = keys[index]
    end = keys[index + 1]
    span = end[0] - start[0]
    t = (frame - start[0]) / span

    def slope(position, axis):
        # The direction at a key, in pixels per frame: from the key before it to the key after it.
        before = keys[max(0, position - 1)]
        after = keys[min(count - 1, position + 1)]
        if after[0] == before[0]:
            return 0.0
        return (after[axis] - before[axis]) / (after[0] - before[0])

    result = []
    for axis in (1, 2):
        start_slope = slope(index, axis) * span
        end_slope = slope(index + 1, axis) * span
        t2 = t * t
        t3 = t2 * t
        value = ((2.0 * t3 - 3.0 * t2 + 1.0) * start[axis] + (t3 - 2.0 * t2 + t) * start_slope
                 + (-2.0 * t3 + 3.0 * t2) * end[axis] + (t3 - t2) * end_slope)
        result.append(value)
    return result[0], result[1]


def clamp(value, lowest, highest):
    """[value], kept between [lowest] and [highest]."""
    if value < lowest:
        return lowest
    if value > highest:
        return highest
    return value


def smoothstep(progress):
    """Slow at both ends, for [progress] from 0 to 1."""
    return progress * progress * (3.0 - 2.0 * progress)


def follow_amounts(place_of, frames, lag):
    """How his head and eyes follow a critter: for each frame, the critter's place (x, y) as he sees it, a little
    late. [place_of] gives the critter's place at a frame; [lag] (frames) is how slowly his gaze catches up. Gives a
    list of (x, y), one for each frame from 0 to [frames]."""
    keep = math.exp(-1.0 / lag)
    first_x, first_y = place_of(0)
    seen_x = first_x
    seen_y = first_y
    later_x = first_x
    later_y = first_y
    result = []
    for frame in range(frames + 1):
        x, y = place_of(frame)
        # Two gentle catch-ups one after the other: the gaze starts softly and settles softly.
        seen_x = keep * seen_x + (1.0 - keep) * x
        seen_y = keep * seen_y + (1.0 - keep) * y
        later_x = keep * later_x + (1.0 - keep) * seen_x
        later_y = keep * later_y + (1.0 - keep) * seen_y
        result.append((later_x, later_y))
    return result


# His interested eyes while he follows a critter: the lids open and level (clips/face.py's controls).
INTERESTED = {'lid': -0.6, 'lidTurn': -10.0, 'low': -0.4}


def aim_at(pose, face, x, y, amount, interest=None):
    """Turns his head and eyes toward the canvas point ([x], [y]) by [amount] (0 not at all, 1 fully): the body turns
    and tilts a little toward it, the face turns and looks up or down, the pupils look at it. His eyes open with
    interest by [interest] (0 to 1; [amount] when it is None)."""
    if interest is None:
        interest = amount
    across = x - HEAD_X
    down = y - HEAD_Y
    pose.add('body.ry', amount * clamp(-0.09 * across, -24.0, 24.0))
    pose.add('face.ry', amount * clamp(-0.04 * across, -10.0, 10.0))
    pose.add('body.rz', amount * clamp(-0.02 * across, -6.0, 6.0))
    pose.add('face.rx', amount * clamp(0.04 * down, -12.0, 8.0))
    face['lookX'] = face.get('lookX', 0.0) + amount * clamp(0.05 * across, -13.0, 13.0)
    face['lookY'] = face.get('lookY', 0.0) + amount * clamp(0.05 * down, -13.0, 13.0)
    for control in INTERESTED:
        face[control] = face.get(control, 0.0) + interest * INTERESTED[control]


def shut_eyes(face, amount):
    """Closes both eyes by [amount] (0 open, 1 shut) with the upper lid alone; from half way they are shut, with the
    closed line (as the full-body clips close them)."""
    if amount >= 0.5:
        face['lid'] = SHUT_LID
        face['closed'] = 1.0
        face['squash'] = 0.03
    else:
        face['lid'] = face.get('lid', 0.0) + (SHUT_LID - face.get('lid', 0.0)) * amount


def blink_amount(frame, start):
    """How shut the eyes are for a quick blink that starts at [start]: shut 3 frames in, open 8 frames later."""
    if frame < start or frame > start + 11:
        return 0.0
    if frame < start + 3:
        return (frame - start) / 3.0
    if frame < start + 5:
        return 1.0
    return 1.0 - (frame - start - 5) / 6.0


def wings_go_away(frame):
    """How hidden his wings are in a clip that hides them and keeps them hidden (0 shown, 1 hidden)."""
    return curve_value([(0, 0.0), (WINGS_FADE, 1.0)], frame)


def wings_stay_hidden(frame):
    """His wings stay hidden for the whole clip."""
    return 1.0


def wings_come_back(frames):
    """For a clip [frames] long that starts with his wings hidden: a function of the frame that brings them back over
    the clip's last frames."""
    def amount(frame):
        return curve_value([(frames - WINGS_FADE, 1.0), (frames, 0.0)], frame)
    return amount


def distraction_clip(name, frames, body, face, extra=None, wings=None):
    """A distraction clip [frames] long. [body]: channel -> keys of the rig's channels (the first and last keys are
    the clip's start and end); [face]: face control -> keys (clips/face.py's controls, per side with "_L" or "_R");
    [extra]: a function of (pose, face values, frame) that adds a motion on top (following the critter, a blink), or
    None; [wings]: a function of the frame giving how hidden his wings are (None: they fold away at the start and come
    back at the end)."""
    body_curves = {}
    for channel in body:
        body_curves[channel] = Curve(body[channel])
    face_curves = {}
    for control in face:
        face_curves[control] = Curve(face[control])

    def pose_at(frame):
        pose = rest_pose()
        for channel in body_curves:
            pose.set(channel, body_curves[channel].at(frame))
        face_values = {}
        for control in face_curves:
            face_values[control] = face_curves[control].at(frame)
        if extra is not None:
            extra(pose, face_values, frame)
        apply_controls(pose, full_state(face_values))
        if wings is None:
            wings_away(pose, wings_away_during(frame, frames, WINGS_FADE))
        else:
            wings_away(pose, wings(frame))
        return pose

    return Clip(name, frames, pose_at)


# ---------------------------------------------------------------------------------------------------------------------
# 9. The butterfly: it flutters in and round his head, he follows it with his whole head, a hopeful snap misses it as
# it flutters up and away, and he looks a little sheepish (a blush, smiling eyes, brows lifted, a glance down and away).

BUTTERFLY_FRAMES = 252
BUTTERFLY_SNAP = 162
BUTTERFLY_PATH = [
    (0, 1080.0, 330.0), (30, 820.0, 400.0), (56, 650.0, 290.0), (82, 470.0, 215.0), (108, 300.0, 320.0),
    (130, 330.0, 500.0), (148, 520.0, 590.0), (158, 575.0, 585.0), (166, 610.0, 520.0), (180, 690.0, 400.0),
    (205, 840.0, 240.0), (235, 1120.0, 90.0),
]


def butterfly_place(frame):
    """Where the butterfly's body is at [frame], in canvas pixels: along its path, with a flutter up and down."""
    x, y = path_point(BUTTERFLY_PATH, frame)
    return x, y + 9.0 * math.sin(2.0 * math.pi * frame / 16.0)


BUTTERFLY_GAZE = follow_amounts(butterfly_place, BUTTERFLY_FRAMES, 4.0)


def butterfly_extra(pose, face, frame):
    """His head and eyes follow the butterfly from when he notices it until the sheepish look."""
    following = curve_value([(10, 0.0), (26, 1.0, ease_out), (196, 1.0), (214, 0.0, ease_in_out)], frame)
    x, y = BUTTERFLY_GAZE[int(frame)]
    aim_at(pose, face, x, y, following)
    shut_eyes(face, blink_amount(frame, 118))


def make_butterfly():
    snap = BUTTERFLY_SNAP
    end = BUTTERFLY_FRAMES
    body = {
        # Noticing: a little perk up. The snap: a wind-up, a quick lunge to his right with the beak open, back.
        'body.sy': [(0, 1.0), (12, 1.03, ease_out), (40, 1.0), (snap - 10, 0.96), (snap - 2, 1.06, ease_out),
                    (snap + 10, 0.99), (snap + 20, 1.0), (210, 1.0), (218, 0.97), (226, 1.02), (236, 0.99),
                    (end, 1.0)],
        'body.y': [(0, 0.0), (snap - 10, 8.0), (snap - 2, -8.0, ease_out), (snap + 14, 0.0), (206, 0.0),
                   (220, 6.0), (240, 0.0), (end, 0.0)],
        'root.x': [(0, 0.0), (snap - 8, 0.0), (snap - 1, 16.0, ease_out), (snap + 20, 0.0, ease_in_out),
                   (end, 0.0)],
        'jaw.rx': [(0, 0.0), (snap - 8, 0.0), (snap - 4, 22.0, ease_out), (snap, 0.0, ease_in), (end, 0.0)],
        'jaw.y': [(0, 0.0), (snap - 8, 0.0), (snap - 4, 7.0, ease_out), (snap, 0.0, ease_in), (end, 0.0)],
        # The sheepish look: a small tilt away.
        'face.rz': [(0, 0.0), (200, 0.0), (214, 7.0, ease_out), (236, 6.0), (end, 0.0)],
        'comb.rz': [(0, 0.0), (snap - 2, -6.0), (snap + 8, 5.0), (snap + 18, -2.0), (snap + 26, 0.0),
                    (218, -3.0), (232, 2.0), (end, 0.0)],
        'tail.rz': [(0, 0.0), (snap - 4, -6.0), (snap + 10, 4.0), (snap + 24, 0.0), (end, 0.0)],
        'wattles.rz': [(0, 0.0), (snap, 8.0), (snap + 10, -5.0), (snap + 20, 0.0), (end, 0.0)],
    }
    face = {
        'wide': [(0, 0.0), (12, 0.06, ease_out), (60, 0.03), (snap - 6, 0.08), (snap + 6, 0.0), (end, 0.0)],
        'lid': [(0, 0.0), (snap - 10, 0.0), (snap - 4, 0.25), (snap + 6, 0.0), (200, 0.0), (214, 0.1, ease_out),
                (238, 0.1), (end, 0.0)],
        'lidTurn': [(0, 0.0), (200, 0.0), (214, -18.0), (238, -18.0), (end, 0.0)],
        # Smiling eyes (the lower lids up), the brows lifted in the middle, a blush, a glance down and away.
        'low': [(0, 0.0), (200, 0.0), (214, 0.45), (238, 0.45), (end, 0.0)],
        'brow': [(0, 0.0), (202, 0.0), (214, 1.0, ease_out), (236, 1.0), (250, 0.0), (end, 0.0)],
        'browY': [(0, 0.0), (202, 0.0), (214, -14.0, ease_out), (236, -14.0), (250, 0.0), (end, 0.0)],
        'browTurn': [(0, 0.0), (202, 0.0), (214, -14.0, ease_out), (236, -14.0), (250, 0.0), (end, 0.0)],
        'blush': [(0, 0.0), (202, 0.0), (218, 0.9, ease_out), (236, 0.9), (end, 0.0)],
        'lookX': [(0, 0.0), (200, 0.0), (214, -11.0, ease_out), (238, -11.0), (end, 0.0)],
        'lookY': [(0, 0.0), (200, 0.0), (214, 7.0, ease_out), (238, 7.0), (end, 0.0)],
    }
    return distraction_clip('critter_butterfly', end, body, face, butterfly_extra)


# ---------------------------------------------------------------------------------------------------------------------
# 10. The falling leaf: it swings down on his right, he watches it, reaches up and catches it in his beak, looks at it
# cross-eyed with his brows up and a tilt of the head one way and the other, then flicks it away.

LEAF_FRAMES = 264
LEAF_CATCH = 150
LEAF_LET_GO = 222

# The leaf's fall: it swings side to side like a pendulum on his right, slowing and lifting a little at each end of a
# swing, and comes in to his beak from the right (frame, x, y).
LEAF_PATH = [
    (0, 600.0, -110.0), (30, 770.0, -20.0), (58, 610.0, 80.0), (86, 800.0, 170.0), (112, 660.0, 270.0),
    (132, 770.0, 390.0), (LEAF_CATCH, 560.0, 600.0),
]


def leaf_place(frame):
    """Where the falling leaf's middle is at [frame] before the catch, in canvas pixels, and its tilt in degrees (it
    tilts the way it swings)."""
    x, y = path_point(LEAF_PATH, frame)
    before_x, before_y = path_point(LEAF_PATH, frame - 1)
    tilt = clamp(-6.0 * (x - before_x), -40.0, 40.0)
    return x, y, tilt


def leaf_seen(frame):
    """The falling leaf's place (x, y), for his gaze."""
    x, y, tilt = leaf_place(frame)
    return x, y


LEAF_GAZE = follow_amounts(leaf_seen, LEAF_FRAMES, 4.0)


def leaf_extra(pose, face, frame):
    """His head and eyes follow the leaf until he catches it; his eyes stay interested until he inspects it."""
    following = curve_value([(8, 0.0), (24, 1.0, ease_out), (LEAF_CATCH - 6, 1.0), (LEAF_CATCH + 4, 0.0)], frame)
    interest = curve_value([(8, 0.0), (24, 1.0, ease_out), (160, 1.0), (168, 0.0)], frame)
    x, y = LEAF_GAZE[int(frame)]
    aim_at(pose, face, x, y, following, interest)
    shut_eyes(face, blink_amount(frame, 196))


def make_leaf():
    catch = LEAF_CATCH
    let_go = LEAF_LET_GO
    end = LEAF_FRAMES
    # Inspecting (frames 156 to 214): looking down his beak cross-eyed, a tilt of the head one way, then the other.
    # The flick (from LEAF_LET_GO): a quick toss of the head with the beak opening, then a glance after the leaf.
    body = {
        # Noticing: a perk up. The catch: a reach up with the beak open, a snap, settling back.
        'body.sy': [(0, 1.0), (10, 1.03, ease_out), (40, 1.01), (catch - 14, 0.95), (catch - 4, 1.06, ease_out),
                    (catch + 12, 0.98), (catch + 22, 1.0), (end, 1.0)],
        'body.y': [(0, 0.0), (catch - 14, 8.0), (catch - 2, -16.0, ease_out), (catch + 14, 0.0, ease_in_out),
                   (end, 0.0)],
        'jaw.rx': [(0, 0.0), (catch - 10, 0.0), (catch - 5, 20.0, ease_out), (catch, 0.0, ease_in),
                   (let_go - 4, 0.0), (let_go, 14.0, ease_out), (let_go + 8, 0.0), (end, 0.0)],
        'jaw.y': [(0, 0.0), (catch - 10, 0.0), (catch - 5, 6.0, ease_out), (catch, 0.0, ease_in), (end, 0.0)],
        'face.rz': [(0, 0.0), (164, 0.0), (176, 10.0, ease_out), (184, 10.0), (198, -8.0, ease_in_out),
                    (206, -8.0), (214, 0.0), (let_go - 4, -5.0), (let_go + 2, 12.0, ease_out), (let_go + 10, -3.0),
                    (let_go + 20, 0.0), (end, 0.0)],
        'face.rx': [(0, 0.0), (156, 0.0), (166, 5.0), (206, 5.0), (214, 0.0), (end, 0.0)],
        'comb.rz': [(0, 0.0), (catch - 2, -6.0), (catch + 8, 5.0), (catch + 18, 0.0), (178, -3.0), (200, 3.0),
                    (214, 0.0), (end, 0.0)],
        'wattles.rz': [(0, 0.0), (catch, 7.0), (catch + 10, -4.0), (catch + 20, 0.0), (end, 0.0)],
    }
    face = {
        'wide': [(0, 0.0), (10, 0.06, ease_out), (50, 0.03), (catch - 8, 0.08), (catch + 8, 0.0), (end, 0.0)],
        'lookX_L': [(0, 0.0), (156, 0.0), (166, 9.0, ease_out), (206, 9.0), (214, 0.0), (end, 0.0)],
        'lookX_R': [(0, 0.0), (156, 0.0), (166, -9.0, ease_out), (206, -9.0), (214, 0.0), (end, 0.0)],
        'lookX': [(0, 0.0), (let_go, 0.0), (let_go + 8, 10.0, ease_out), (let_go + 26, 10.0), (let_go + 40, 0.0),
                  (end, 0.0)],
        'lookY': [(0, 0.0), (156, 0.0), (166, 11.0, ease_out), (206, 11.0), (214, 0.0),
                  (let_go + 8, 10.0, ease_out), (let_go + 26, 10.0), (let_go + 40, 0.0), (end, 0.0)],
        # Curious, not cross: the lids level and a little open, the brows up.
        'lid': [(0, 0.0), (160, 0.0), (168, -0.2), (206, -0.2), (214, 0.0), (end, 0.0)],
        'lidTurn': [(0, 0.0), (160, 0.0), (168, -12.0), (206, -12.0), (214, 0.0), (end, 0.0)],
        'brow': [(0, 0.0), (160, 0.0), (168, 1.0), (206, 1.0), (214, 0.0), (end, 0.0)],
        'browY': [(0, 0.0), (160, 0.0), (168, -18.0), (206, -18.0), (214, 0.0), (end, 0.0)],
        'browTurn': [(0, 0.0), (160, 0.0), (168, -6.0), (206, -6.0), (214, 0.0), (end, 0.0)],
    }
    return distraction_clip('critter_leaf', end, body, face, leaf_extra)


# ---------------------------------------------------------------------------------------------------------------------
# 11. The ladybug on his comb: it flies in and lands on his comb's tallest point; he opens his eyes wide and goes
# cross-eyed looking up at it, tilting his head one way and the other to see it; it opens its shell and flies off, and
# he blinks.

LADYBUG_FRAMES = 240
LADYBUG_LANDS = 56
LADYBUG_TAKES_OFF = 156
LADYBUG_PATH_IN = [(0, 60.0, 40.0), (20, 220.0, 110.0), (40, 370.0, 190.0), (LADYBUG_LANDS, 465.0, 256.0)]
# Its way out, from where it takes off (frame, x, y moved).
LADYBUG_PATH_OUT = [(LADYBUG_TAKES_OFF, 0.0, 0.0), (LADYBUG_TAKES_OFF + 14, 70.0, -60.0),
                    (LADYBUG_TAKES_OFF + 40, 300.0, -150.0), (LADYBUG_TAKES_OFF + 70, 620.0, -260.0)]
# Where its feet are on the comb at rest, in canvas pixels (on the tip of the tallest spike), and where it walks to (a
# little way down the spike's right side, which slopes down at LADYBUG_SLOPE degrees).
LADYBUG_ON_COMB = (465.0, 256.0)
LADYBUG_WALKS_TO = (489.0, 281.0)
LADYBUG_SLOPE = 57.0


def ladybug_walked(frame):
    """How far the ladybug has walked down the spike at [frame] (0 to 1)."""
    return curve_value([(LADYBUG_LANDS + 20, 0.0), (LADYBUG_LANDS + 70, 1.0, linear)], frame)


def ladybug_on_comb(frame):
    """Where the ladybug's feet are on his comb at [frame], in the comb's rest canvas pixels: it sits, then takes
    three small steps down the spike's right side."""
    walked = ladybug_walked(frame)
    stepping = 0.5 - 0.5 * math.cos(math.pi * 3.0 * walked)
    along = (walked + 0.12 * math.sin(2.0 * math.pi * 3.0 * walked)) * stepping + walked * (1.0 - stepping)
    x = LADYBUG_ON_COMB[0] + (LADYBUG_WALKS_TO[0] - LADYBUG_ON_COMB[0]) * along
    y = LADYBUG_ON_COMB[1] + (LADYBUG_WALKS_TO[1] - LADYBUG_ON_COMB[1]) * along
    return x, y


def ladybug_extra(pose, face, frame):
    """His blink when it has gone."""
    shut_eyes(face, blink_amount(frame, 204))


def make_ladybug():
    lands = LADYBUG_LANDS
    off = LADYBUG_TAKES_OFF
    end = LADYBUG_FRAMES
    body = {
        # It lands: the comb dips and bounces.
        'comb.rz': [(0, 0.0), (lands, 0.0), (lands + 5, 5.0, ease_out), (lands + 14, -2.0), (lands + 22, 0.0),
                    (off, 0.0), (off + 6, 3.0), (off + 16, 0.0), (end, 0.0)],
        # He freezes, then tilts his head one way and the other to see it (his head stays level: tilting it back
        # flattens his eyes).
        'body.sy': [(0, 1.0), (lands + 4, 1.0), (lands + 10, 1.02, ease_out), (lands + 24, 1.0), (end, 1.0)],
        'body.rz': [(0, 0.0), (lands + 28, 0.0), (lands + 50, 7.0, ease_in_out), (lands + 62, 7.0),
                    (lands + 84, -6.0, ease_in_out), (off, -6.0), (off + 20, 0.0), (end, 0.0)],
        'body.ry': [(0, 0.0), (off + 6, 0.0), (off + 26, -10.0, ease_out), (off + 50, -8.0), (off + 70, 0.0),
                    (end, 0.0)],
        'tail.rz': [(0, 0.0), (lands + 6, 0.0), (lands + 14, 4.0), (lands + 24, 0.0), (end, 0.0)],
    }
    face = {
        # Eyes up and crossed (each pupil toward his beak); they follow it up and away when it flies off.
        'lookY': [(0, 0.0), (lands + 4, 0.0), (lands + 14, -10.0, ease_out), (off, -10.0), (off + 14, -12.0),
                  (off + 40, -12.0), (off + 60, 0.0), (end, 0.0)],
        'lookX_L': [(0, 0.0), (lands + 14, 0.0), (lands + 26, 16.0, ease_out), (off, 16.0), (off + 12, 12.0),
                    (off + 40, 12.0), (off + 60, 0.0), (end, 0.0)],
        'lookX_R': [(0, 0.0), (lands + 14, 0.0), (lands + 26, -16.0, ease_out), (off, -16.0), (off + 12, 12.0),
                    (off + 40, 12.0), (off + 60, 0.0), (end, 0.0)],
        'wide': [(0, 0.0), (lands + 2, 0.0), (lands + 8, 0.08, ease_out), (lands + 26, 0.0), (off, 0.0),
                 (off + 6, 0.1, ease_out), (off + 30, 0.05), (off + 50, 0.0), (end, 0.0)],
        # The lids open wide, so the pupils stay in view while they look up; the brows go up.
        'lid': [(0, 0.0), (lands + 2, 0.0), (lands + 12, -1.1, ease_out), (off + 30, -1.0), (off + 50, 0.0),
                (end, 0.0)],
        'lidTurn': [(0, 0.0), (lands + 2, 0.0), (lands + 12, -10.0), (off + 40, -10.0), (off + 54, 0.0), (end, 0.0)],
        'low': [(0, 0.0), (lands + 2, 0.0), (lands + 12, -0.7), (off + 30, -0.6), (off + 50, 0.0), (end, 0.0)],
        'brow': [(0, 0.0), (lands + 2, 0.0), (lands + 12, 1.0), (off + 30, 1.0), (off + 46, 0.0), (end, 0.0)],
        'browY': [(0, 0.0), (lands + 2, 0.0), (lands + 12, -22.0), (off + 30, -22.0), (off + 46, 0.0), (end, 0.0)],
    }
    return distraction_clip('critter_ladybug', end, body, face, ladybug_extra)


# ---------------------------------------------------------------------------------------------------------------------
# 12. The soap bubble: it floats in from his left at the height of his beak, bobbing; he follows it, pecks it, it pops,
# and he jumps a little, wide-eyed, and blinks twice.

BUBBLE_FRAMES = 186
BUBBLE_POP = 104
# How long the burst (a ring and drops flying out) lasts after the pop, in frames.
BUBBLE_BURST = 20


def bubble_place(frame):
    """Where the bubble's middle is at [frame], in canvas pixels, until it pops: it drifts in from his left, slowing,
    bobbing gently."""
    progress = clamp(frame / float(BUBBLE_POP), 0.0, 1.0)
    eased = 1.0 - (1.0 - progress) * (1.0 - progress)
    x = -90.0 + 490.0 * eased
    y = 560.0 + 92.0 * eased + 14.0 * math.sin(2.0 * math.pi * frame / 52.0)
    return x, y


BUBBLE_GAZE = follow_amounts(bubble_place, BUBBLE_FRAMES, 4.0)


def bubble_extra(pose, face, frame):
    """He follows the bubble until he pecks it; after the pop, two blinks."""
    following = curve_value([(18, 0.0), (34, 1.0, ease_out), (BUBBLE_POP - 2, 1.0), (BUBBLE_POP + 10, 0.0)], frame)
    x, y = BUBBLE_GAZE[int(frame)]
    aim_at(pose, face, x, y, following)
    shut_eyes(face, max(blink_amount(frame, BUBBLE_POP + 16), blink_amount(frame, BUBBLE_POP + 38)))


def make_bubble():
    pop = BUBBLE_POP
    end = BUBBLE_FRAMES
    body = {
        # The peck: a wind-up, a quick lean to his left (the bubble's side), back up with a startled little hop.
        'body.rz': [(0, 0.0), (pop - 14, 0.0), (pop - 8, -3.0), (pop, 9.0, ease_in), (pop + 10, 0.0, ease_out),
                    (end, 0.0)],
        'body.y': [(0, 0.0), (pop - 14, 0.0), (pop - 8, 6.0), (pop, 4.0), (pop + 8, -4.0), (pop + 18, 0.0),
                   (end, 0.0)],
        'face.rx': [(0, 0.0), (pop - 10, 0.0), (pop, 6.0, ease_in), (pop + 10, -3.0), (pop + 22, 0.0), (end, 0.0)],
        'jaw.rx': [(0, 0.0), (pop - 8, 0.0), (pop - 3, 14.0, ease_out), (pop, 0.0, ease_in), (end, 0.0)],
        'root.y': [(0, 0.0), (pop + 2, 0.0), (pop + 8, -14.0, ease_out), (pop + 16, 0.0, ease_in), (end, 0.0)],
        'body.sy': [(0, 1.0), (pop + 2, 1.0), (pop + 8, 1.05), (pop + 16, 0.96), (pop + 24, 1.0), (end, 1.0)],
        'comb.rz': [(0, 0.0), (pop, -6.0), (pop + 10, 6.0), (pop + 20, -3.0), (pop + 30, 0.0), (end, 0.0)],
        'tail.rz': [(0, 0.0), (pop + 4, 0.0), (pop + 12, 6.0), (pop + 24, 0.0), (end, 0.0)],
    }
    face = {
        # Startled by the pop: wide eyes, then two blinks (bubble_extra).
        'wide': [(0, 0.0), (20, 0.0), (32, 0.04), (pop, 0.04), (pop + 4, 0.14, ease_out), (pop + 14, 0.12),
                 (pop + 54, 0.0), (end, 0.0)],
        'lid': [(0, 0.0), (pop, 0.0), (pop + 4, -1.0, ease_out), (pop + 14, -0.9), (pop + 54, 0.0), (end, 0.0)],
        'low': [(0, 0.0), (pop, 0.0), (pop + 4, -0.8), (pop + 54, 0.0), (end, 0.0)],
        'pupil': [(0, 0.0), (pop, 0.0), (pop + 4, -0.25), (pop + 54, 0.0), (end, 0.0)],
    }
    return distraction_clip('critter_bubble', end, body, face, bubble_extra)


# ---------------------------------------------------------------------------------------------------------------------
# 13. His own tail: it twitches; he glances at it, crouches and spins after it a full circle to his left with small
# quick steps (the tail sweeps behind him and comes round), and ends on DIZZY_POSE. The dizzy pieces follow.

TAIL_FRAMES = 96
SPIN_START = 36
SPIN_END = 86


def make_tail():
    end = TAIL_FRAMES
    body = {
        # The tail twitches by itself, then swings out while he spins.
        'tail.rz': [(0, 0.0), (5, 10.0, ease_out), (10, -6.0), (15, 8.0), (22, 0.0), (SPIN_START, -6.0),
                    (SPIN_START + 12, -16.0), (SPIN_END - 8, -16.0), (SPIN_END + 4, 4.0), (end, 0.0)],
        # A glance at it (his head turns to it), a crouch, the spin (a full turn to his left), settling.
        'face.ry': [(0, 0.0), (10, 0.0), (22, -12.0, ease_out), (SPIN_START, -12.0), (SPIN_START + 10, 0.0),
                    (end, 0.0)],
        'body.y': [(0, 0.0), (24, 0.0), (SPIN_START, 10.0, ease_out), (SPIN_START + 8, 4.0), (SPIN_END - 6, 4.0),
                   (SPIN_END + 4, 0.0), (end, 0.0)],
        'body.sy': [(0, 1.0), (24, 1.0), (SPIN_START, 0.94), (SPIN_START + 8, 1.02), (SPIN_END, 1.0), (end, 1.0)],
        'root.ry': [(0, 0.0), (SPIN_START, 0.0), (SPIN_END, 360.0, ease_in_out), (end, 360.0)],
        'comb.rz': [(0, 0.0), (SPIN_START, 0.0), (SPIN_START + 12, -8.0), (SPIN_END - 6, -8.0), (SPIN_END + 4, 5.0),
                    (end, 0.0)],
    }
    # The small quick steps while he spins: the feet lift in turn.
    left_steps = [(0, 0.0)]
    right_steps = [(0, 0.0)]
    for index in range(5):
        start = SPIN_START + 3 + index * 9
        left_steps += [(start, 0.0), (start + 3, -12.0), (start + 6, 0.0)]
        right_steps += [(start + 4, 0.0), (start + 7, -12.0), (start + 10, 0.0)]
    body['leg_L.y'] = left_steps + [(end, 0.0)]
    body['leg_R.y'] = right_steps + [(end, 0.0)]
    face = {
        # His eyes on his tail, interested; back to rest as he comes round.
        'lookX': [(0, 0.0), (8, 0.0), (18, 13.0, ease_out), (SPIN_START, 13.0), (SPIN_START + 10, 8.0),
                  (SPIN_END - 4, 8.0), (end, 0.0)],
        'lookY': [(0, 0.0), (8, 0.0), (18, 8.0, ease_out), (SPIN_START, 8.0), (SPIN_START + 10, 2.0), (end, 0.0)],
        'lid': [(0, 0.0), (8, 0.0), (18, -0.6), (SPIN_END - 4, -0.3), (end, 0.0)],
        'lidTurn': [(0, 0.0), (8, 0.0), (18, -10.0), (SPIN_END - 4, -10.0), (end, 0.0)],
        'low': [(0, 0.0), (8, 0.0), (18, -0.4), (SPIN_END - 4, -0.3), (end, 0.0)],
    }
    return distraction_clip('critter_tail', end, body, face, None, wings_go_away)


# ---------------------------------------------------------------------------------------------------------------------
# Dizzy, shared with the tap reactions (gallito-reactions' three-tap spin): both spins end on DIZZY_POSE, then play
# dizzy and dizzy_shake_off.

def dizzy_pose():
    """DIZZY_POSE, where the dizzy pieces join: standing at rest, his face at rest, his wings hidden (a spin may end
    turned a whole number of times: root.ry 360 or 720 draws the same)."""
    pose = rest_pose()
    wings_away(pose, 1.0)
    return pose


DIZZY_FRAMES = 66
SHAKE_OFF_FRAMES = 26


def dizzy_extra(pose, face, frame):
    """His body wobbles round in a circle and his eyes roll (each the other way round), fading in and out; his lids
    stay open so the rolling pupils show."""
    fade = curve_value([(0, 0.0), (6, 1.0), (40, 0.75), (DIZZY_FRAMES, 0.0, ease_in_out)], frame)
    circle = 2.0 * math.pi * frame / 34.0
    pose.add('body.rz', 7.0 * fade * math.sin(circle))
    pose.add('body.rx', 4.0 * fade * math.cos(circle))
    pose.add('comb.rz', -6.0 * fade * math.sin(circle - 0.8))
    roll = 2.0 * math.pi * frame / 26.0
    face['lookX_L'] = 13.0 * fade * math.cos(roll)
    face['lookY_L'] = 13.0 * fade * math.sin(roll)
    face['lookX_R'] = -13.0 * fade * math.cos(roll)
    face['lookY_R'] = 13.0 * fade * math.sin(roll)
    open_lids = curve_value([(0, 0.0), (8, 1.0), (DIZZY_FRAMES - 10, 1.0), (DIZZY_FRAMES, 0.0)], frame)
    face['lid'] = -0.5 * open_lids
    face['lidTurn'] = -10.0 * open_lids
    face['low'] = -0.3 * open_lids


def make_dizzy():
    return distraction_clip('dizzy', DIZZY_FRAMES, {}, {}, dizzy_extra, wings_stay_hidden)


def shake_off_extra(pose, face, frame):
    """A blink in the middle of the shake."""
    shut_eyes(face, blink_amount(frame, 7))


def make_shake_off():
    end = SHAKE_OFF_FRAMES
    body = {
        # A quick shake of the head, the comb flopping a little later; his wings come back over the last frames.
        'face.rz': [(0, 0.0), (4, 8.0), (9, -8.0), (14, 6.0), (19, -3.0), (24, 0.0), (end, 0.0)],
        'comb.rz': [(0, 0.0), (6, -6.0), (11, 6.0), (16, -4.0), (21, 2.0), (end, 0.0)],
        'body.sy': [(0, 1.0), (4, 1.02), (12, 0.99), (20, 1.0), (end, 1.0)],
    }
    return distraction_clip('dizzy_shake_off', end, body, {}, shake_off_extra, wings_come_back(end))


CLIPS = [make_butterfly(), make_leaf(), make_ladybug(), make_bubble(), make_tail(), make_dizzy(), make_shake_off()]


# ---------------------------------------------------------------------------------------------------------------------
# The critter paths file: where each critter is at each frame, for the app.
#
# One row per frame (0 to the clip's length) of each clip that has a critter: [x, y, turn, shown, extra] in canvas
# pixels of the full-body file, degrees (clockwise) and 0 to 1:
# - critter_butterfly: its body; turn: its tilt as it flies; extra 0;
# - critter_leaf: the leaf's middle; turn: its tilt (in his beak, the beak's turn); shown fades after the flick;
# - critter_ladybug: its feet; turn: its tilt (on the comb, the comb's turn plus its walk down the slope); extra: how
#   open its wings are (0 closed on the comb, 1 flying);
# - critter_bubble: its middle; shown: 1 until it pops; extra: the burst after the pop (0 to 1, then 1);
# - dizzy: the middle of the stars' circle over his head (riding his comb); shown: how much the stars show.

# His beak's tip on the beak bone (the 'beak' attach point), and the middle of the stars' circle on the comb bone, at
# rest in canvas pixels.
BEAK_TIP = (504.0, 616.0)
STARS_MIDDLE = (505.0, 300.0)


def point_on(model, transforms, bone_name, x, y, z):
    """Where the rest canvas point ([x], [y], [z]) on the bone [bone_name] is in the pose whose bone transforms are
    [transforms]: (x, y, the bone's turn in the screen's plane in degrees)."""
    bone = model.bones_by_name[bone_name]
    transform = transforms[bone_name]
    moved = transform.point([x - bone.pivot[0], y - bone.pivot[1], z - bone.pivot[2]])
    matrix = transform.matrix
    angle = math.degrees(math.atan2(matrix[1][0], matrix[0][0]))
    return moved[0], moved[1], angle


def rounded(values):
    """[values] with one decimal (the file stays small)."""
    result = []
    for value in values:
        result.append(round(value, 1))
    return result


def butterfly_rows():
    rows = []
    before_x, before_y = butterfly_place(0)
    for frame in range(BUTTERFLY_FRAMES + 1):
        x, y = butterfly_place(frame)
        # It tilts the way it flies.
        tilt = clamp((x - before_x) * 1.2, -25.0, 25.0)
        before_x = x
        rows.append(rounded([x, y, tilt, 1.0, 0.0]))
    return rows


def leaf_rows(model, clip, transforms_of):
    rows = []
    beak_z = model.attach_points['beak'][1][2]
    released = None
    for frame in range(LEAF_FRAMES + 1):
        transforms = transforms_of(clip.pose_at(frame))
        beak_x, beak_y, beak_angle = point_on(model, transforms, 'beak_top', BEAK_TIP[0], BEAK_TIP[1], beak_z)
        # In his beak: the stem in the beak's tip, the leaf sticking out to his right, turning with his head.
        hold_turn = beak_angle + 16.0
        held_x = beak_x + 4.0 + 47.0 * math.cos(math.radians(hold_turn))
        held_y = beak_y + 2.0 + 47.0 * math.sin(math.radians(hold_turn))
        if frame <= LEAF_CATCH:
            x, y, tilt = leaf_place(frame)
            # The last part of its fall: into his beak.
            blend = 0.0
            if frame > LEAF_CATCH - 16:
                blend = smoothstep((frame - (LEAF_CATCH - 16)) / 16.0)
            x = x + (held_x - x) * blend
            y = y + (held_y - y) * blend
            tilt = tilt + (hold_turn - tilt) * blend
            rows.append(rounded([x, y, tilt, 1.0, 0.0]))
        elif frame <= LEAF_LET_GO:
            rows.append(rounded([held_x, held_y, hold_turn, 1.0, 0.0]))
            released = (held_x, held_y, hold_turn)
        else:
            # Flicked away: it flies out to his right, then flutters down, turning, and fades.
            gone = frame - LEAF_LET_GO
            x = released[0] + 5.0 * gone + 40.0 * math.sin(gone / 9.0)
            y = released[1] - 34.0 * math.sin(min(gone, 14) / 14.0 * math.pi / 2.0) + 0.22 * gone * gone
            turn = released[2] + 9.0 * gone
            shown = max(0.0, 1.0 - max(0, gone - 14) / 26.0)
            rows.append(rounded([x, y, turn, shown, 0.0]))
    return rows


def ladybug_rows(model, clip, transforms_of):
    rows = []
    lands = LADYBUG_LANDS
    off = LADYBUG_TAKES_OFF
    take_off = None
    for frame in range(LADYBUG_FRAMES + 1):
        transforms = transforms_of(clip.pose_at(frame))
        comb_x, comb_y, comb_angle = point_on(model, transforms, 'comb', LADYBUG_ON_COMB[0], LADYBUG_ON_COMB[1], 6.0)
        if frame < lands:
            # Flying in, its wings open, closing them as it lands on where his comb is now.
            x, y = path_point(LADYBUG_PATH_IN, frame)
            tilt = 18.0
            wings = 1.0
            if frame > lands - 8:
                wings = (lands - frame) / 8.0
            if frame > lands - 14:
                blend = smoothstep((frame - (lands - 14)) / 14.0)
                x = x + (comb_x - x) * blend
                y = y + (comb_y - y) * blend
                tilt = tilt + (comb_angle - tilt) * blend
            rows.append(rounded([x, y, tilt, 1.0, wings]))
        elif frame < off + 8:
            # On his comb: riding it, walking a little way down the spike; its wings open as it takes off.
            on_x, on_y = ladybug_on_comb(frame)
            x, y, angle = point_on(model, transforms, 'comb', on_x, on_y, 6.0)
            tilt = angle + LADYBUG_SLOPE * ladybug_walked(frame)
            wings = 0.0
            if frame > off:
                wings = (frame - off) / 8.0
            rows.append(rounded([x, y, tilt, 1.0, wings]))
            take_off = (x, y, tilt)
        else:
            # Flying away up to his right, leveling out.
            moved_x, moved_y = path_point(LADYBUG_PATH_OUT, frame)
            tilt = take_off[2] * max(0.0, 1.0 - (frame - off - 8) / 16.0)
            rows.append(rounded([take_off[0] + moved_x, take_off[1] + moved_y, tilt, 1.0, 1.0]))
    return rows


def bubble_rows():
    rows = []
    pop_x, pop_y = bubble_place(BUBBLE_POP)
    for frame in range(BUBBLE_FRAMES + 1):
        if frame < BUBBLE_POP:
            x, y = bubble_place(frame)
            rows.append(rounded([x, y, 0.0, 1.0, 0.0]))
        else:
            burst = min(1.0, (frame - BUBBLE_POP) / float(BUBBLE_BURST))
            rows.append(rounded([pop_x, pop_y, 0.0, 0.0, burst]))
    return rows


def stars_rows(model, clip, transforms_of):
    rows = []
    for frame in range(DIZZY_FRAMES + 1):
        transforms = transforms_of(clip.pose_at(frame))
        x, y, angle = point_on(model, transforms, 'comb', STARS_MIDDLE[0], STARS_MIDDLE[1], 6.0)
        shown = curve_value([(0, 0.0), (10, 1.0), (DIZZY_FRAMES - 16, 1.0), (DIZZY_FRAMES - 4, 0.0)], frame)
        rows.append(rounded([x, y, 0.0, shown, 0.0]))
    return rows


def write_paths(path):
    """Writes the critter paths file to [path] (JSON: clip name -> {"frames": length, "rows": one row per frame})."""
    from engine.rig import bone_transforms
    from model.gallito import build
    model = build()

    def transforms_of(pose):
        return bone_transforms(model.bones, pose)

    clips = {}
    for clip in CLIPS:
        clips[clip.name] = clip
    paths = {
        'critter_butterfly': butterfly_rows(),
        'critter_leaf': leaf_rows(model, clips['critter_leaf'], transforms_of),
        'critter_ladybug': ladybug_rows(model, clips['critter_ladybug'], transforms_of),
        'critter_bubble': bubble_rows(),
        'dizzy': stars_rows(model, clips['dizzy'], transforms_of),
    }
    written = {}
    for name in paths:
        written[name] = {'frames': clips[name].frames, 'rows': paths[name]}
    with open(path, 'w') as out:
        json.dump(written, out, separators=(',', ':'))
