"""The worm snack's clips: Gallito notices a little inchworm, stalks it, pecks it up, chews with full cheeks, gulps
and hops home.

What this file does: each clip is new acting on the 3D rig (no designers' clip behind it), written as keyframed curves
on the rig's channels, plus a few shared channels for the face (both eyes at once), the cheeks and the wings. The
clips join without a jump, through shared poses:

- REST: standing, as in the designers' rest drawing (the stage's stand pose): the start of bug_wait and bug_notice,
  the end of bug_wait and bug_hop;
- STALK: crouched, turned toward the worm on his right, eyes narrowed, wings hidden: the end of bug_notice, the start
  and end of bug_step and bug_chase_hop, the start of bug_pounce and bug_stand;
- CHEWING: facing the viewer, cheeks full, eyes closed in happy arches, beak pursed, wings hidden: the end of
  bug_pounce, the start and end of bug_chew, the start of bug_gulp;
- HOMEWARD: standing, his wings still hidden: the end of bug_gulp, bug_stand and bug_hop_on, the start of bug_hop_on
  and bug_hop.

His wings are hidden in every move of his own:
they go away in bug_notice's first 12 frames and come back in bug_hop's last 12; only the near wing comes out in the
gulp, to pat his belly (the chosen design). His eyes close with the upper lid alone. The worm is not in these clips:
the app draws it (view/core/WormDrawing.kt). The clips face the worm on his right; the app mirrors them when the worm
comes from his left.

bug_step moves him one tiptoe step (STEP_PIXELS) to the right and bug_chase_hop one hop (CHASE_PIXELS); bug_hop_on and
bug_hop (the last hop home) hop in place while the app carries him home during HOP_AIR. The app reads these distances and where the beak closes on
the worm (CATCH_FRAME) from the clips' attach points, and copies the frame numbers (BugMove.kt).

How it fits: build.py lists CLIPS with the others and writes them to res/raw/gallito_bug_*.json; the cheeks are the
face rig's (model/face.py: cheek_L, cheek_R and their creases). The app's BugMove (view/core) plays them on
gallito-3d's layer.
"""
import math

from clips.stage import wings_away
from engine.animation import Clip, Curve, cycle, ease_in, ease_in_out, ease_out, smooth
from model.face import CHEEK_MIDDLE_OUT, CHEEK_MIDDLE_Y, CHEEK_PIVOT_OUT, CHEEK_PIVOT_Y
from model.gallito import rest_pose

# One tiptoe step of bug_step, in canvas pixels to the right.
STEP_PIXELS = 50.0

# The frame of bug_pounce where the beak closes on the worm (BugMove.kt copies it).
CATCH_FRAME = 31

# One chasing hop of bug_chase_hop, in canvas pixels to the right.
CHASE_PIXELS = 100.0

# The shared poses, as channel values (missing channels are at rest). Face channels: "lids" moves both upper lids
# down (102 closes them), "lowlids" moves both lower lids (negative is up), "pupils_x" / "pupils_y" move both pupils,
# "eyes_scale" scales both eyes, "eyes_sy" flattens them, "eyes_y" moves both eyes up or down, "arches" and "closed"
# show the happy arches and the closed lines; "puff", "squash_L", "squash_R", "buns_x" and "buns_y" set the cheeks
# (set_cheeks), "buns_L_x", "buns_L_y", "buns_R_x" and "buns_R_y" move one cheek more; "beak_x" and "beak_y" move the
# whole beak on his face; "wings_away_L" / "wings_away_R" hide a wing (0 shown, 1 hidden).
STALK = {
    'body.y': 26.0, 'body.sy': 0.93, 'body.sx': 1.04, 'body.ry': -32.0,
    'face.rz': 8.0, 'face.ry': -10.0, 'tail.rz': -12.0,
    'lids': 12.0, 'lowlids': -14.0, 'pupils_x': 8.0,
    'wings_away_L': 1.0, 'wings_away_R': 1.0,
}
CHEWING = {
    'puff': 1.0, 'lids': 102.0, 'arches': 1.0,
    # A small, pursed beak between the full cheeks.
    'beak_top.sx': 0.84, 'jaw.sx': 0.84,
    'wings_away_L': 1.0, 'wings_away_R': 1.0,
}
# After the gulp, on his way home: standing as at rest, his wings still hidden (the hop home brings them back).
HOMEWARD = {
    'wings_away_L': 1.0, 'wings_away_R': 1.0,
}


def value_of(pose_values, channel):
    """The value of [channel] in a shared pose (the rest value when the pose does not set it)."""
    if channel in pose_values:
        return pose_values[channel]
    # Scales rest at 1: a bone's (.sx, .sy, .sz), a part's own (.lsx, .lsy) and both eyes'.
    for ending in ('.sx', '.sy', '.sz', '.lsx', '.lsy'):
        if channel.endswith(ending):
            return 1.0
    if channel == 'eyes_scale' or channel == 'eyes_sy':
        return 1.0
    return 0.0


def set_cheeks(pose, puff, squash_left=0.0, squash_right=0.0, offset_x=0.0, offset_y=0.0, own_offsets=None):
    """Sets the face rig's cheeks (model/face.py) in [pose], in the look of the design reference: [puff]
    from 0 (hidden) to 1 (a full cheek), shown from a quarter of its size; [squash_left] and [squash_right] (-1 to 1)
    press a cheek flat and wide (positive) or tall and round (negative), keeping its size; [offset_x] and [offset_y]
    move both cheeks on his face (pixels), so they can circle behind his head as he chews; [own_offsets] (side ->
    (x, y), or None) moves one cheek more, so it can bulge out or rise on its own. A full cheek rides a little up,
    into the eye."""
    for side, squash in (('L', squash_left), ('R', squash_right)):
        mirror = 1.0 if side == 'L' else -1.0
        # The cheek's size: hidden, or from a quarter up to a full cheek.
        size = 0.0
        if puff > 0.02:
            size = 0.25 + 0.75 * max(0.0, puff)
        scale_x = size * (1.0 + 0.14 * squash)
        scale_y = size * (1.0 - 0.16 * squash)
        # The face rig grows a cheek from a point beside the beak; the design reference grew it from its own middle. The move
        # (1 - scale) times the way from that point to the middle keeps the middle where the design reference had it.
        middle_from_pivot_x = -(CHEEK_MIDDLE_OUT - CHEEK_PIVOT_OUT) * mirror
        middle_from_pivot_y = CHEEK_MIDDLE_Y - CHEEK_PIVOT_Y
        pose.set('cheek_%s.lsx' % side, scale_x)
        pose.set('cheek_%s.lsy' % side, scale_y)
        own_x = 0.0
        own_y = 0.0
        if own_offsets is not None:
            own_x, own_y = own_offsets[side]
        pose.set('cheek_%s.lx' % side, offset_x + own_x + (1.0 - scale_x) * middle_from_pivot_x)
        pose.set('cheek_%s.ly' % side, -6.0 * puff + offset_y + own_y + (1.0 - scale_y) * middle_from_pivot_y)


def apply_face(pose, values):
    """Sets the shared face channels of [values] (a dict) on [pose]: both eyes at once and the cheeks."""
    for side in ('L', 'R'):
        pose.set('lid_%s.ly' % side, values.get('lids', 0.0))
        pose.set('lowlid_%s.ly' % side, values.get('lowlids', 0.0))
        pose.set('pupil_%s.lx' % side, values.get('pupils_x', 0.0))
        pose.set('pupil_%s.ly' % side, values.get('pupils_y', 0.0))
        scale = values.get('eyes_scale', 1.0)
        pose.set('eye_%s.sx' % side, scale)
        pose.set('eye_%s.sy' % side, scale * values.get('eyes_sy', 1.0))
        pose.set('eye_%s.y' % side, values.get('eyes_y', 0.0))
        pose.set('arch_%s.o' % side, values.get('arches', 0.0))
        pose.set('closed_%s.o' % side, values.get('closed', 0.0))
    own_offsets = {
        'L': (values.get('buns_L_x', 0.0), values.get('buns_L_y', 0.0)),
        'R': (values.get('buns_R_x', 0.0), values.get('buns_R_y', 0.0)),
    }
    set_cheeks(pose, values.get('puff', 0.0), values.get('squash_L', 0.0), values.get('squash_R', 0.0),
               values.get('buns_x', 0.0), values.get('buns_y', 0.0), own_offsets)
    # The whole beak (both halves, the mouth inside and the wattles under it) moves on his face.
    beak_x = values.get('beak_x', 0.0)
    beak_y = values.get('beak_y', 0.0)
    if beak_x != 0.0 or beak_y != 0.0:
        for bone in ('beak_top', 'jaw', 'mouth', 'wattles'):
            pose.set(bone + '.x', pose.get(bone + '.x') + beak_x)
            pose.set(bone + '.y', pose.get(bone + '.y') + beak_y)


FACE_CHANNELS = ['lids', 'lowlids', 'pupils_x', 'pupils_y', 'eyes_scale', 'eyes_sy', 'eyes_y', 'arches', 'closed',
                 'puff', 'squash_L', 'squash_R', 'buns_x', 'buns_y', 'buns_L_x', 'buns_L_y', 'buns_R_x', 'buns_R_y',
                 'beak_x', 'beak_y']


WING_CHANNELS = ['wings_away_L', 'wings_away_R']


def hide_wings(pose, values):
    """Hides each wing by its "wings_away" amount in [values] (0 shown as the pose has it, 1 hidden), with
    gallito-3d's wings_away() of clips/stage.py, one side at a time (for the pat on the belly only the near wing
    comes out)."""
    for side in ('L', 'R'):
        amount = values.get('wings_away_' + side, 0.0)
        if amount > 0.0:
            wings_away(pose, amount, (side,))


def keyed_clip(name, frames, start, end, keys, wave=None, loop=False):
    """A clip [frames] long that starts on the shared pose [start] and ends on [end] (dicts of channel values).
    [keys]: channel -> list of (frame, value) or (frame, value, easing) in between; every channel of [start] or [end]
    without keys simply eases from its start value to its end value over the whole clip. [wave]: a function of
    (values, frame) that adds a motion on top (a breath, a chew), or None."""
    channels = []
    for channel in list(start.keys()) + list(end.keys()) + list(keys.keys()):
        if channel not in channels:
            channels.append(channel)
    curves = {}
    for channel in channels:
        first = (0, value_of(start, channel))
        last = (frames, value_of(end, channel))
        if channel in keys:
            curves[channel] = Curve([first] + keys[channel] + [last])
        else:
            curves[channel] = Curve([first, (frames, last[1], ease_in_out)])

    def pose_at(frame):
        values = {}
        for channel in channels:
            values[channel] = curves[channel].at(frame)
        if wave is not None:
            wave(values, frame)
        pose = rest_pose()
        for channel in values:
            if channel not in FACE_CHANNELS and channel not in WING_CHANNELS:
                pose.set(channel, values[channel])
        apply_face(pose, values)
        hide_wings(pose, values)
        return pose

    return Clip(name, frames, pose_at, avatar=False, loop=loop)


def add(values, channel, amount, rest=0.0):
    """Adds [amount] to [channel] in [values] (from [rest] when it is not set)."""
    if channel in values:
        values[channel] = values[channel] + amount
    else:
        values[channel] = rest + amount


# ---------------------------------------------------------------------------------------------------------------------
# Waiting while the worm pops up behind the card: standing, two breaths and one blink (3 seconds, rest at both ends).

def wait_wave(values, frame):
    """Breathing (two breaths), a small sway of the comb and tail, one blink at frame 120. Every wave is at rest at
    both ends, so the clip joins the idle loop and the notice without a jump."""
    add(values, 'body.sy', 0.012 * cycle(frame, 90, 0.0), 1.0)
    add(values, 'body.sx', -0.006 * cycle(frame, 90, 0.0), 1.0)
    add(values, 'comb.rz', 1.5 * cycle(frame, 180, 0.5))
    add(values, 'tail.rz', 2.0 * cycle(frame, 180, 0.0))
    blink = Curve([(118, 0.0), (123, 1.0, ease_in), (126, 1.0), (133, 0.0, ease_out)]).at(frame)
    add(values, 'lids', 102.0 * blink)
    add(values, 'closed', 1.0 if 0.8 < blink else 0.0)


def make_wait():
    return keyed_clip('bug_wait', 180, {}, {}, {'body.sy': [], 'lids': []}, wave=wait_wave)


# ---------------------------------------------------------------------------------------------------------------------
# Noticing: a perk-up, a head tilt toward the bug, a narrowed suspicious look, then down into the stalking crouch.

def make_notice():
    keys = {
        'wings_away_L': [(12, 1.0, ease_in_out)],
        'wings_away_R': [(12, 1.0, ease_in_out)],
        'body.sy': [(8, 1.03, ease_out), (56, 1.03), (88, 0.93, ease_in_out)],
        'eyes_scale': [(8, 1.08, ease_out), (40, 1.08), (60, 1.0)],
        'pupils_x': [(7, 12.0, ease_out), (44, 12.0), (62, 8.0)],
        'face.rz': [(10, 0.0), (34, 12.0, ease_in_out), (60, 12.0), (88, 8.0)],
        'face.ry': [(10, 0.0), (34, -14.0, ease_in_out), (60, -14.0), (88, -10.0)],
        'body.ry': [(10, 0.0), (34, -12.0, ease_in_out), (58, -12.0), (88, -32.0, ease_in_out)],
        'lids': [(40, 0.0), (60, 12.0, ease_in_out)],
        'lowlids': [(40, 0.0), (60, -14.0, ease_in_out)],
        'body.y': [(56, 0.0), (88, 26.0, ease_in_out)],
        'body.sx': [(56, 1.0), (88, 1.04, ease_in_out)],
        'tail.rz': [(56, 0.0), (88, -12.0, ease_in_out)],
        # The comb lags the head's tilt a little.
        'comb.rz': [(14, 0.0), (40, -5.0, ease_out), (60, 1.0), (92, 0.0)],
    }
    return keyed_clip('bug_notice', 96, {}, STALK, keys)


# ---------------------------------------------------------------------------------------------------------------------
# Stalking: one tiptoe step to the right, front foot then back foot; the body follows the feet and bobs up as each
# foot lifts. Played several times in a row (the player moves his place by STEP_PIXELS each time).

def step_wave(values, frame):
    """The feet: each foot is planted (it stays where it is on the card) except while it swings forward."""
    front = Curve([(4, 0.0), (20, 1.0, ease_in_out)]).at(frame)
    back = Curve([(26, 0.0), (42, 1.0, ease_in_out)]).at(frame)
    front_world = STEP_PIXELS * front
    back_world = STEP_PIXELS * back
    body_world = (front_world + back_world) / 2.0
    values['root.x'] = body_world
    # Facing right, the right leg on the screen is the front one.
    values['leg_R.x'] = front_world - body_world
    values['leg_L.x'] = back_world - body_world
    front_lift = 0.0
    if 0.0 < front < 1.0:
        front_lift = Curve([(4, 0.0), (12, 1.0, ease_out), (20, 0.0, ease_in)]).at(frame)
    back_lift = 0.0
    if 0.0 < back < 1.0:
        back_lift = Curve([(26, 0.0), (34, 1.0, ease_out), (42, 0.0, ease_in)]).at(frame)
    values['leg_R.y'] = -24.0 * front_lift
    values['leg_L.y'] = -24.0 * back_lift
    values['foot_R.rz'] = 18.0 * front_lift
    values['foot_L.rz'] = 18.0 * back_lift
    # The body rises a little with each lifted foot and leans into the step.
    lift = max(front_lift, back_lift)
    add(values, 'body.y', -7.0 * lift)
    add(values, 'body.rz', 3.0 * front_lift - 2.0 * back_lift)
    add(values, 'tail.rz', -5.0 * lift)
    # His eyes stay on the bug; the pupils dart once.
    add(values, 'pupils_x', 3.0 * Curve([(8, 0.0), (14, 1.0), (30, 1.0), (40, 0.0)]).at(frame))


def make_step():
    return keyed_clip('bug_step', 48, STALK, STALK, {}, wave=step_wave)


# ---------------------------------------------------------------------------------------------------------------------
# The catch: a wiggle, a wind-up, a quick dive to the bug on the card, back up facing the viewer with full cheeks.

def make_pounce():
    keys = {
        # The wiggle before the pounce, then the wind-up back, the dive and the way back up.
        'body.rz': [(4, 4.0), (8, -4.0), (12, 4.0), (16, 0.0), (24, -10.0, ease_out), (31, 68.0, ease_in),
                    (36, 66.0), (54, -5.0, ease_out), (66, 0.0)],
        'body.y': [(16, 32.0), (24, 16.0, ease_out), (31, 24.0, ease_in), (36, 22.0), (54, -4.0, ease_out),
                   (66, 0.0)],
        'body.ry': [(36, -32.0), (58, 0.0, ease_in_out)],
        'body.sy': [(24, 0.93), (31, 0.97), (35, 0.9), (56, 1.05, ease_out), (68, 0.98), (78, 1.0)],
        'body.sx': [(36, 1.04), (56, 0.98), (70, 1.0)],
        'face.rx': [(16, 0.0), (24, -8.0), (31, 6.0, ease_in), (40, 4.0), (60, 0.0)],
        'face.rz': [(36, 8.0), (58, 0.0)],
        'face.ry': [(36, -10.0), (58, 0.0)],
        'tail.rz': [(4, -18.0), (8, -6.0), (12, -18.0), (16, -12.0), (31, -24.0), (40, -20.0), (62, 4.0),
                    (74, 0.0)],
        # The beak opens for the catch and snaps shut on the bug.
        'jaw.rx': [(24, 0.0), (28, 20.0, ease_out), (31, 0.0, ease_in)],
        'jaw.y': [(24, 0.0), (28, 6.0, ease_out), (31, 0.0, ease_in)],
        'lids': [(16, 16.0), (26, 0.0), (40, 0.0), (50, 102.0, ease_in)],
        'arches': [(49, 0.0), (50, 1.0)],
        'lowlids': [(16, -16.0), (26, 0.0)],
        'eyes_scale': [(24, 1.0), (28, 1.08), (36, 1.08), (50, 1.0)],
        'pupils_x': [(24, 8.0), (30, 10.0), (38, 6.0), (54, 0.0)],
        'pupils_y': [(24, 0.0), (30, 10.0), (38, 4.0), (54, 0.0)],
        'puff': [(36, 0.0), (52, 1.12, ease_out), (64, 0.96), (74, 1.0)],
        'comb.rz': [(24, 4.0), (31, -10.0), (40, -6.0), (56, 8.0), (66, -3.0), (76, 0.0)],
        'wattles.rz': [(31, 10.0), (44, 6.0), (58, -8.0), (68, 3.0), (78, 0.0)],
    }
    return keyed_clip('bug_pounce', 84, STALK, CHEWING, keys)


# ---------------------------------------------------------------------------------------------------------------------
# Chewing. It starts and ends on the chewing pose, so it can also loop.

# The chew copied from the reference gif, measured frame by frame: 129 frames at 80 ms of a cycle
# that repeats every 934 ms, folded into one cycle and smoothed. Each row is one moment of the cycle (every 67 ms); the
# values are how far each thing is from its average, in pixels of the reference (its face is 127 pixels wide at the
# cheeks) or in degrees:
# - head_x, head_y: where the middle between the eyes is (y grows downward);
# - roll: the head's tilt, clockwise;
# - jaw_x, jaw_y: the mouth, seen from the head (it travels two loops a cycle, clockwise: a big one up into the
#   eyes, then a flat one low);
# - left_out, right_out: how far each cheek bulges out sideways, 40 pixels below the eyes;
# - left_up, right_up: how far each cheek bulges at 20 pixels below the eyes (it rises toward the eye);
# - squeeze: how much the cheeks squeeze the closed eyes (0 to 1).
REFERENCE_COLUMNS = ['head_x', 'head_y', 'roll', 'jaw_x', 'jaw_y', 'left_out', 'right_out', 'left_up', 'right_up',
                     'squeeze']
REFERENCE_CHEW = [
    # ms   head_x head_y  roll  jaw_x  jaw_y left_out right_out left_up right_up squeeze
    [0,     3.5,   0.0,   1.7,   8.2,   4.3,  -6.4,   -2.1,    0.6,   -2.5,    0.47],
    [67,    4.9,   3.0,   2.9,   6.2,   8.5,  -6.8,   -0.6,    1.0,   -6.7,    0.0],
    [133,   5.7,   3.6,   3.6,  -0.3,   6.8,  -1.7,    2.9,   -1.4,   -2.0,    0.0],
    [200,   5.4,   1.5,   3.2,  -7.5,  -1.4,   5.7,    2.2,    0.3,    3.3,    0.44],
    [267,   3.7,  -1.2,   2.0,  -9.7,  -9.4,   8.3,   -1.6,    4.0,    4.8,    0.89],
    [334,   1.0,  -2.4,   0.3,  -4.9, -11.4,   2.8,    0.3,    1.3,    9.0,    1.0],
    [400,  -2.2,  -1.6,  -1.2,   2.4,  -8.3,  -5.2,    5.5,   -3.7,   12.4,    0.89],
    [467,  -4.7,   0.3,  -2.2,   7.3,  -4.1,  -8.9,    5.2,   -1.5,    6.4,    0.25],
    [534,  -6.0,   1.8,  -2.7,   7.2,  -0.5,  -7.4,    1.7,    3.0,   -1.8,    0.0],
    [600,  -5.8,   2.2,  -2.7,   2.1,   2.9,  -1.9,    0.8,    2.0,   -4.2,    0.0],
    [667,  -4.4,   0.9,  -2.4,  -5.0,   5.3,   5.7,   -1.1,   -0.7,   -6.5,    0.0],
    [734,  -2.5,  -1.7,  -1.8,  -7.6,   4.7,  10.0,   -5.1,   -1.1,   -9.0,    0.0],
    [801,  -0.3,  -3.6,  -1.0,  -2.9,   1.7,   6.8,   -5.4,   -1.8,   -4.4,    0.36],
    [867,   1.7,  -3.0,   0.2,   4.5,   0.7,  -0.8,   -2.8,   -1.9,    1.1,    0.76],
]

# One cycle of the chew in frames (60 a second: 0.93 seconds, as the reference), and how many cycles the clip plays:
# six, 5.6 seconds.
CHEW_PERIOD = 56.0
CHEW_CYCLES = 6

# How far the cheeks travel from where they rest, as a part of the measured travel (1 is all of it): their loops with
# the jaw and each one's own bulge. The rhythm stays the reference's. The design uses 70 percent.
CHEEK_TRAVEL = 0.7

# How the reference's motion is carried onto Gallito, in canvas pixels per pixel of the reference: his face is about
# three times as wide as its face, and each of his cheeks about 2.7 times as wide as its half of the lower face. The
# team chose the stronger of two versions: the tilt, the bob, the cheeks' sideways travel and the beak a
# third bigger than that, so it reads at phone size. Up and down the cheeks move less, so at the big chomp they reach
# his closed eyes without covering them.
STRONGER = 1.3
ROLL = 1.0 * STRONGER
HEAD_BOB = 3.0 * STRONGER
CHEEKS_FOLLOW_JAW_ACROSS = 2.7 * 1.35
CHEEKS_FOLLOW_JAW_UP = 2.0
CHEEK_BULGE = 2.7 * 1.35
CHEEK_RISE = 1.0
BEAK_FOLLOWS_JAW = 1.8 * STRONGER
SQUEEZE_EYES_UP = 10.0
SQUEEZE_EYES_FLAT = 0.5
SQUEEZE_CHEEKS_WIDE = 0.35


def reference_value(column, phase):
    """The value of [column] of REFERENCE_CHEW at [phase] of the cycle (0 to 1, it wraps around), smoothly between
    its rows (a Catmull-Rom curve through them, so the motion has no corners)."""
    index = REFERENCE_COLUMNS.index(column) + 1
    rows = len(REFERENCE_CHEW)
    position = (phase % 1.0) * rows
    row = int(math.floor(position))
    t = position - row
    before = REFERENCE_CHEW[(row - 1) % rows][index]
    first = REFERENCE_CHEW[row % rows][index]
    second = REFERENCE_CHEW[(row + 1) % rows][index]
    after = REFERENCE_CHEW[(row + 2) % rows][index]
    return 0.5 * (2.0 * first + (second - before) * t + (2.0 * before - 5.0 * first + 4.0 * second - after) * t * t
                  + (3.0 * first - before - 3.0 * second + after) * t * t * t)


def chew_motion(values, frame, follow):
    """Adds the reference's chew at [frame] to [values], by [follow] (0 none, 1 all of it): the head sways, tilts and
    bobs; both cheeks travel the jaw's loops and each bulges on its own; the beak rides the jaw; at the big chomp the
    cheeks squeeze the closed eyes up and flat."""
    phase = frame / CHEW_PERIOD
    # The head: the body tilts about his feet (the reference's tilt moves his eyes as far as its head moves), and bobs.
    add(values, 'body.rz', ROLL * reference_value('roll', phase) * follow)
    add(values, 'body.y', HEAD_BOB * reference_value('head_y', phase) * follow)
    # Both cheeks travel the jaw's loops; each one also bulges out and rises on its own.
    travel = CHEEK_TRAVEL * follow
    add(values, 'buns_x', CHEEKS_FOLLOW_JAW_ACROSS * reference_value('jaw_x', phase) * travel)
    add(values, 'buns_y', CHEEKS_FOLLOW_JAW_UP * reference_value('jaw_y', phase) * travel)
    add(values, 'buns_L_x', -CHEEK_BULGE * reference_value('left_out', phase) * travel)
    add(values, 'buns_R_x', CHEEK_BULGE * reference_value('right_out', phase) * travel)
    add(values, 'buns_L_y', -CHEEK_RISE * reference_value('left_up', phase) * travel)
    add(values, 'buns_R_y', -CHEEK_RISE * reference_value('right_up', phase) * travel)
    # The beak rides the jaw.
    add(values, 'beak_x', BEAK_FOLLOWS_JAW * reference_value('jaw_x', phase) * follow)
    add(values, 'beak_y', BEAK_FOLLOWS_JAW * reference_value('jaw_y', phase) * follow)
    # The squeeze: the cheeks press up and wide, the closed eyes go up and flatter.
    squeeze = max(0.0, min(1.0, reference_value('squeeze', phase))) * follow
    add(values, 'squash_L', SQUEEZE_CHEEKS_WIDE * squeeze)
    add(values, 'squash_R', SQUEEZE_CHEEKS_WIDE * squeeze)
    add(values, 'eyes_y', -SQUEEZE_EYES_UP * squeeze)
    add(values, 'eyes_sy', -SQUEEZE_EYES_FLAT * squeeze, 1.0)
    # The comb and the wattles swing a little behind the tilt.
    late_roll = reference_value('roll', phase - 0.15)
    add(values, 'comb.rz', -1.2 * late_roll * follow)
    add(values, 'wattles.rz', -2.0 * late_roll * follow)


def gif_chew(values, frame):
    """CHEW_CYCLES cycles of the reference's chew. It eases in over the first frames and out over the last, so the
    clip joins the pounce and the gulp on the chewing pose."""
    frames = CHEW_CYCLES * CHEW_PERIOD
    edge = 12.0
    follow = smooth(min(1.0, frame / edge, (frames - frame) / edge))
    chew_motion(values, frame, follow)


def make_chew():
    return keyed_clip('bug_chew', int(CHEW_CYCLES * CHEW_PERIOD), CHEWING, CHEWING, {}, wave=gif_chew, loop=True)


# ---------------------------------------------------------------------------------------------------------------------
# The chase: the learner's tap made the worm dash away, so he hops after it, low and quick, his wings hidden.
# One hop moves him CHASE_PIXELS to the right; the player plays as many as it needs.

def make_chase_hop():
    keys = {
        'body.y': [(6, 34.0, ease_out), (13, 16.0), (22, 30.0), (25, 34.0), (30, 26.0)],
        'body.sy': [(6, 0.9, ease_out), (12, 1.04), (21, 0.98), (24, 0.88), (30, 0.93)],
        'root.x': [(6, 0.0), (22, CHASE_PIXELS, ease_in_out)],
        'root.y': [(6, 0.0), (14, -46.0, ease_out), (22, 0.0, ease_in)],
        'leg_L.y': [(7, 0.0), (11, -14.0), (19, -14.0), (22, 0.0)],
        'leg_R.y': [(7, 0.0), (11, -14.0), (19, -14.0), (22, 0.0)],
        'body.rz': [(6, 0.0), (12, 6.0), (22, -2.0), (30, 0.0)],
        'tail.rz': [(6, -12.0), (14, -2.0), (22, -20.0), (30, -12.0)],
        'comb.rz': [(6, 0.0), (14, -5.0), (24, 4.0), (30, 0.0)],
    }
    # It ends CHASE_PIXELS ahead (the app measures the hop from frame 0 to the end and carries him on by as much).
    landed = dict(STALK)
    landed['root.x'] = CHASE_PIXELS
    return keyed_clip('bug_chase_hop', 30, STALK, landed, keys)


# ---------------------------------------------------------------------------------------------------------------------
# The gulp: chin up, a big swallow (the cheeks empty, the body squashes, the belly pops), a satisfied face with happy
# arches, a pat on the belly with the near wing (it comes out for the pat, as it does to preen, and hides again; the
# the chosen design), then standing with his wings still hidden for the hop home.

def make_gulp():
    keys = {
        'face.rx': [(10, -8.0, ease_out), (20, 7.0, ease_in), (32, 4.0), (44, -5.0, ease_out), (104, -4.0),
                    (124, 0.0)],
        'puff': [(10, 1.04), (20, 0.0, ease_in)],
        'squash_L': [(10, 0.45), (20, 0.0)],
        'squash_R': [(10, 0.45), (20, 0.0)],
        'body.sy': [(10, 1.03), (20, 0.92, ease_in), (32, 1.05, ease_out), (42, 0.99), (52, 1.0)],
        'body.sx': [(10, 1.0), (20, 1.06, ease_in), (32, 0.98), (44, 1.03, ease_out), (108, 1.03), (126, 1.0)],
        'belly.lsx': [(20, 1.0), (28, 1.12, ease_out), (38, 0.98), (46, 1.0)],
        'belly.lsy': [(20, 1.0), (28, 1.1, ease_out), (38, 0.98), (46, 1.0)],
        # Eyes: squeezed shut for the swallow (gallito-face's squeeze: the lids all the way down, the closed line, the
        # eye a fifth flatter, no lower lid), then happy arches, then open again.
        'lids': [(110, 102.0), (124, 0.0, ease_in_out)],
        'closed': [(12, 0.0), (13, 1.0), (30, 1.0), (31, 0.0)],
        'eyes_sy': [(12, 1.0), (13, 0.8), (30, 0.8), (31, 1.0)],
        'arches': [(12, 1.0), (13, 0.0), (30, 0.0), (31, 1.0), (110, 1.0), (111, 0.0)],
        # The pat: the near wing comes out, pats twice, and hides again.
        'wings_away_R': [(32, 1.0), (44, 0.0, ease_out), (100, 0.0), (114, 1.0, ease_in)],
        'wing_R.rz': [(34, 0.0), (48, 56.0, ease_out), (58, 44.0), (66, 56.0), (74, 44.0), (82, 52.0),
                      (100, 52.0), (118, 0.0, ease_in_out)],
        'wing_R.rx': [(34, 0.0), (48, 30.0, ease_out), (100, 30.0), (118, 0.0, ease_in_out)],
        'body.rz': [(44, 0.0), (64, 2.0), (84, -2.0), (104, 1.0), (124, 0.0)],
        'comb.rz': [(10, 3.0), (20, -6.0), (34, 6.0), (46, -3.0), (58, 0.0)],
        'wattles.rz': [(20, 8.0), (34, -6.0), (46, 2.0), (56, 0.0)],
    }
    return keyed_clip('bug_gulp', 132, CHEWING, HOMEWARD, keys)


# ---------------------------------------------------------------------------------------------------------------------
# Standing up: a touch ended the stalk or the chase; he rises from the crouch, faces the viewer again and relaxes his
# eyes, his wings still hidden for the hop home.

def make_stand():
    keys = {
        'body.y': [(10, 30.0, ease_out), (22, -3.0, ease_out)],
        'body.sy': [(10, 0.92), (20, 1.03, ease_out), (30, 1.0)],
        'comb.rz': [(10, 3.0), (20, -3.0), (30, 0.0)],
    }
    return keyed_clip('bug_stand', 30, STALK, HOMEWARD, keys)


# ---------------------------------------------------------------------------------------------------------------------
# The hop back to his place: a crouch, a hop with the feet tucked, a landing squash. He hops in place; the player
# carries him across while he is in the air (frames HOP_AIR).

HOP_AIR = (10, 34)


def make_hop(last):
    """A hop home; the [last] one brings his wings back as he lands (bug_hop), the others keep them hidden
    (bug_hop_on), so they join without the wings showing in between."""
    keys = {
        'body.ry': [(6, 26.0, ease_in_out), (38, 26.0), (48, 0.0, ease_in_out)],
        'body.y': [(8, 14.0, ease_out), (12, 0.0), (36, 14.0), (42, 0.0, ease_out)],
        'body.sy': [(8, 0.92, ease_out), (13, 1.06), (22, 1.0), (34, 1.03), (37, 0.92), (44, 1.0)],
        'root.y': [(10, 0.0), (22, -56.0, ease_out), (34, 0.0, ease_in)],
        'leg_L.y': [(10, 0.0), (16, -16.0), (30, -16.0), (34, 0.0)],
        'leg_R.y': [(10, 0.0), (16, -16.0), (30, -16.0), (34, 0.0)],
        'tail.rz': [(10, 0.0), (20, 8.0), (34, -8.0), (44, 0.0)],
        'comb.rz': [(12, 5.0), (24, -4.0), (38, 4.0), (48, 0.0)],
    }
    if last:
        keys['wings_away_L'] = [(36, 1.0)]
        keys['wings_away_R'] = [(36, 1.0)]
        return keyed_clip('bug_hop', 48, HOMEWARD, {}, keys)
    return keyed_clip('bug_hop_on', 48, HOMEWARD, HOMEWARD, keys)


CLIPS = [make_wait(), make_notice(), make_step(), make_chase_hop(), make_pounce(), make_chew(), make_gulp(),
         make_stand(), make_hop(False), make_hop(True)]
