"""Gallito shows off the theme on Settings' Look page: two parts of the app rest on his open wings, like trays.

What this file does: it makes the Look page's pieces as poses of the 3D rig over time (no designers' file has them),
short and quick like his reactions. He holds both wings out to his sides, open and turned up toward the viewer like
the palms of a waiter carrying two trays. The app sets
a part of the app on each wing (in turns: the main key and a chip, the second key and an option row, the finish key
and the quiet button), drawn in the theme that is shown, so what he carries changes with the theme. The pieces start
and end on the carrying pose or on the rest pose:

    look_show 18 frames, 0.3 s: the wings come up from rest and open; the parts appear on them as they arrive.
    look_hold 120 frames, 2 s, a loop: he carries both, still (only his breath and his eyes move), and looks from
                one to the other.
    look_swap 24 frames, 0.4 s: the next pair: the wings dip a little and come back up; the app changes the parts at
                SWAP_FRAME, while they are lowest.
    look_happy 36 frames, 0.6 s: a tap on him: a small hop with happy arch eyes, the wings carrying level.
    look_hide 18 frames, 0.3 s: the parts go (the app), then the wings go down to rest (the learner leaves the page).

With "Remove animations" the app shows look_hold's first frame, still, with the first pair: he carries both and looks
at the learner, so the still picture makes sense too.

Where a part rests (the app copies these numbers into view/core/ShowcaseMove.kt: change them in both places): a part
stands with the middle of its bottom edge on the top side of the wing, TRAY_BACK canvas pixels in from the wing's tip
(toward the shoulder) and TRAY_UP pixels up from it, both measured in the wing's own frame from the attach point
wing_L_tip or wing_R_tip, so the point turns with the wing. A wide part moves out, away from him, until its inner edge
is BODY_CLEAR pixels from his middle (500), so it never covers his face; it tilts with the wing's angle away from
HOLD_ANGLE.

How it fits: build.py lists CLIPS and writes them to res/raw as gallito_look_*.json; the app's ShowcaseMove plays them
on the Look page and draws the two parts (the app's own views) at the points above.
"""
import math

from clips.face import HAPPY, OPEN
from clips.react import curve, depth_layer, face, look, squash
from engine.animation import Clip, ease_in, ease_in_out, ease_out
from model.gallito import rest_pose


# The carrying pose: both wings out to his sides, a little below level, and turned toward the viewer so their flat
# faces look up like open palms.
CARRY_LIFT = 82.0
CARRY_OPEN = 42.0

# The angle of the wing_L_tip bone in the carrying pose (wing_R_tip has its opposite), for the parts' tilt.
HOLD_ANGLE = 82.4

# Where a part rests, from the wing's tip in the wing's own frame, and how far from his middle its inner edge stays (all
# in canvas pixels; see above).
TRAY_BACK = 40.0
TRAY_UP = 24.0
BODY_CLEAR = 170.0

SHOW_FRAMES = 18
HOLD_FRAMES = 120
SWAP_FRAMES = 24
HAPPY_FRAMES = 36
HIDE_FRAMES = 18

# The frame of look_swap at which the app puts the next pair on his wings (the wings are lowest).
SWAP_FRAME = 9


def carry_amount(pose, amount):
    """The carrying pose by [amount] (0 rest, 1 carrying): the wings out and open, his body a little taller."""
    pose.set('wing_L.rz', CARRY_LIFT * amount)
    pose.set('wing_R.rz', -CARRY_LIFT * amount)
    pose.set('wing_L.rx', CARRY_OPEN * amount)
    pose.set('wing_R.rx', CARRY_OPEN * amount)
    pose.multiply('body.sy', 1.0 + 0.015 * amount)


def show(pose, frame):
    """The wings come up and open (18 frames, 0.3 s): a small dip first, then up with a little overshoot; his eyes open
    a little."""
    lift = curve([(0, 0), (3, -0.04), (13, 1.05, ease_out), (SHOW_FRAMES, 1.0)], frame)
    carry_amount(pose, lift)
    squash(pose, curve([(0, 1), (3, 0.97), (12, 1.02, ease_out), (SHOW_FRAMES, 1)], frame),
           curve([(0, 1), (3, 1.02), (12, 0.99, ease_out), (SHOW_FRAMES, 1)], frame))
    face(pose, OPEN, curve([(0, 0), (10, 0.5, ease_out), (SHOW_FRAMES, 0.3)], frame))


def hold(pose, frame):
    """Carrying both (a 120-frame loop, 2 s): the wings stay still, so the parts on them do; he breathes, and he looks
    at the left part, then the right one, then back at the learner. Frame 0 looks at the learner (the still picture)."""
    carry_amount(pose, 1.0)
    pose.multiply('body.sy', 1.0 + 0.006 * (0.5 - 0.5 * math.cos(2.0 * math.pi * frame / HOLD_FRAMES)))
    face(pose, OPEN, 0.3)
    side = curve([(0, 0), (14, 0), (24, -9, ease_out), (46, -9), (58, 9, ease_in_out), (80, 9), (92, 0, ease_in_out),
                  (HOLD_FRAMES, 0)], frame)
    look(pose, side, 0.0)
    pose.add('face.rz', curve([(0, 0), (14, 0), (24, 3), (46, 3), (58, -3), (80, -3), (92, 0), (HOLD_FRAMES, 0)],
                              frame))


def swap(pose, frame):
    """The next pair (24 frames, 0.4 s): both wings dip a little at once, lowest at SWAP_FRAME, and come back up with a
    small settle, so the new parts arrive as the wings rise; a quick nod goes with it."""
    carry_amount(pose, 1.0)
    dip = curve([(0, 0), (SWAP_FRAME, -7, ease_in_out), (17, 1.5, ease_out), (SWAP_FRAMES, 0)], frame)
    pose.add('wing_L.rz', dip)
    pose.add('wing_R.rz', -dip)
    squash(pose, curve([(0, 1), (SWAP_FRAME, 0.985), (17, 1.008), (SWAP_FRAMES, 1)], frame),
           curve([(0, 1), (SWAP_FRAME, 1.01), (17, 0.996), (SWAP_FRAMES, 1)], frame))
    face(pose, OPEN, 0.3)
    pose.add('face.rx', curve([(0, 0), (SWAP_FRAME, 4), (SWAP_FRAMES, 0)], frame))


def happy(pose, frame):
    """A tap on him (36 frames, 0.6 s): a little crouch, a small hop with happy arch eyes, the wings carrying level all
    the way (the parts ride along), then back to the carrying pose (look_hold's frame 0)."""
    carry_amount(pose, 1.0)
    squash(pose, curve([(0, 1), (5, 0.93, ease_out), (11, 1.05, ease_out), (20, 0.98), (28, 1)], frame),
           curve([(0, 1), (5, 1.05, ease_out), (11, 0.97, ease_out), (20, 1.01), (28, 1)], frame))
    pose.add('root.y', curve([(0, 0), (6, 0), (13, -12, ease_out), (21, 0, ease_in), (HAPPY_FRAMES, 0)], frame))
    pose.set('comb.rz', curve([(0, 0), (10, 0), (16, 6), (24, -3), (32, 0)], frame))
    pose.set('tail.rz', curve([(0, 0), (10, 0), (16, -6), (24, 3), (32, 0)], frame))
    if frame < 6:
        face(pose, OPEN, curve([(0, 0.3), (5, 0)], frame))
    else:
        face(pose, HAPPY, curve([(5, 0), (8, 1, ease_out), (26, 1), (HAPPY_FRAMES, 0)], frame))
        if frame > 26:
            face(pose, OPEN, curve([(26, 0), (HAPPY_FRAMES, 0.3)], frame))


def hide(pose, frame):
    """The wings go down to rest (18 frames, 0.3 s): they wait while the app takes the parts away (frames 0 to 6),
    then close and lower."""
    amount = curve([(0, 1), (5, 1), (HIDE_FRAMES, 0, ease_in_out)], frame)
    carry_amount(pose, amount)
    face(pose, OPEN, 0.3 * amount)


def piece(name, frames, pose_of, loop=False):
    """A clip named [name] (written as gallito_<name>.json), [frames] long; [pose_of] sets its pose at a frame on the
    rest pose, then the 3D layer every clip has follows it (as clips/react.py). His ground shadow stays."""
    def pose_at(frame):
        pose = rest_pose()
        pose_of(pose, frame)
        depth_layer(pose)
        return pose
    return Clip(name, frames, pose_at, avatar=False, loop=loop)


CLIPS = [
    piece('look_show', SHOW_FRAMES, show),
    piece('look_hold', HOLD_FRAMES, hold, loop=True),
    piece('look_swap', SWAP_FRAMES, swap),
    piece('look_happy', HAPPY_FRAMES, happy),
    piece('look_hide', HIDE_FRAMES, hide),
]
