"""Gallito's playful extras on the living stage: he knocks on the glass, tugs a card's corner and crows in the morning
.

What this file does: it makes the extras' clips as keyed poses of the 3D rig (no designers' clip behind them), short
and quick:

- playful_knock (1.4 s): he squares up to the viewer, leans back and knocks on the screen's glass twice with his beak,
  then tilts his head with interest, his eyes open and level. He keeps his size. The layer draws
  the knock marks where the beak is at KNOCK_FRAMES.
- playful_tug (1.5 s): he turns to the card's corner on his left, dives to it as the worm snack's catch does (mirrored),
  takes the edge in his beak at GRAB_FRAME, pulls it up with two little tugs, lets go at RELEASE_FRAME and rocks back,
  surprised, as it snaps back. The layer moves only the card's corner with his beak (the beak attach point; pick A).
- playful_crow (1.5 s): the silent morning crow: up on his toes, chest out, head back and turned a little, beak wide
  open for four beats ("cock-a-doo-dle-doo"), eyes shut with joy, then a proud settle; his wings stay hidden (pick A).
  The layer shows the sun bubble from SUN_FROM to SUN_UNTIL.

Every clip starts and ends on the rest pose (the stage's stand pose), so it joins his idle without a jump. His wings
fold away in the first 10 frames and come back in the last 10. His eyes close with the upper lid alone. The nightcap's yawn is the idle work's (clips/idle.py).

How it fits: build.py lists CLIPS with the others and writes them to res/raw as gallito_playful_*.json. The app's
KnockMove, TugMove and CrowMove (view/core) play them on the stage and copy the frame numbers above.
"""
from clips.face import apply_controls, blink, full_state, look, mixed_state, wide_eyes
from clips.stage import keyed, wings_away, wings_away_during
from engine.animation import Clip, Curve, cycle, ease_in, ease_in_out, ease_out
from model.gallito import rest_pose

# The frames where the beak meets the glass (the layer draws a knock mark at the beak there).
KNOCK_FRAMES = (27, 43)

# The frames where the beak takes the card's corner and lets it go.
GRAB_FRAME = 30
RELEASE_FRAME = 56

# The crow's four beats (the frames where the beak opens widest) and when the sun bubble shows.
CROW_BEATS = (24, 33, 42, 54)
SUN_FROM = 16
SUN_UNTIL = 70


# His wings fold away over this many frames at the start and come back over as many at the end (the idle work's
# tempo for short clips).
WINGS_FADE = 10

# An open, level look for interest (the critters work's finding: his resting lids read as cross at phone size).
CURIOUS = {'lid': -0.6, 'lidTurn': -10, 'low': -0.4}


def eyes(pose, closed, x=0.0, y=0.0):
    """Both eyes [closed] (0 open, 1 shut, the upper lid alone) and looking [x] sideways and [y] down."""
    blink(pose, closed)
    look(pose, x, y)


# ---------------------------------------------------------------------------------------------------------------------
# Knocking on the glass.

KNOCK_LENGTH = 84


def knock_pose(frame):
    """The knock at [frame] (84 frames, rest at both ends)."""
    pose = rest_pose()
    first, second = KNOCK_FRAMES
    table = {
        # Up a little, then back for the wind-up, two quick nods into the glass, a bounce off each.
        'body.rx': [(0, 0.0), (10, -3.0), (20, -9.0, ease_out), (first, 12.0, ease_in), (first + 8, -6.0, ease_out),
                    (second, 12.0, ease_in), (second + 8, -3.0, ease_out), (60, 0.0), (KNOCK_LENGTH, 0.0)],
        'body.y': [(0, 0.0), (20, -6.0), (first, 6.0, ease_in), (first + 8, -2.0), (second, 6.0, ease_in),
                   (second + 10, 0.0), (KNOCK_LENGTH, 0.0)],
        'body.sy': [(0, 1.0), (10, 1.03, ease_out), (20, 1.04), (first, 0.97, ease_in), (first + 6, 1.02),
                    (second, 0.97, ease_in), (second + 8, 1.01), (62, 1.0), (KNOCK_LENGTH, 1.0)],
        # Then a curious tilt, as if he looked in through the window.
        'body.rz': [(0, 0.0), (second + 6, 0.0), (58, -9.0, ease_out), (70, -8.0), (KNOCK_LENGTH, 0.0, ease_in_out)],
        'face.rz': [(0, 0.0), (second + 6, 0.0), (58, -4.0, ease_out), (70, -4.0), (KNOCK_LENGTH, 0.0)],
        'comb.rz': [(0, 0.0), (first, -5.0), (first + 6, 4.0), (second, -5.0), (second + 6, 5.0), (60, 6.0),
                    (KNOCK_LENGTH, 0.0)],
        'tail.rz': [(0, 0.0), (first, 4.0), (second + 8, -3.0), (66, 2.0), (KNOCK_LENGTH, 0.0)],
    }
    keyed(pose, frame, table)
    # The beak squashes a little against the glass at each knock.
    press = 0.0
    for knock in KNOCK_FRAMES:
        if knock - 2 <= frame <= knock + 4:
            press = max(press, 1.0 - abs(frame - knock) / 4.0)
    pose.set('beak_top.sy', 1.0 - 0.12 * press)
    pose.set('beak_top.sx', 1.0 + 0.08 * press)
    pose.set('jaw.sy', 1.0 - 0.12 * press)
    pose.set('jaw.sx', 1.0 + 0.08 * press)
    # His eyes: wide as he squares up, crossed a little on the glass right in front of him (each pupil toward the
    # middle), a blink at each knock, then a curious look.
    wide = Curve([(0, 0.0), (10, 0.6, ease_out), (20, 0.6), (first, 0.2), (60, 0.0), (KNOCK_LENGTH, 0.0)]).at(frame)
    if wide > 0.0:
        wide_eyes(pose, wide)
    cross = Curve([(0, 0.0), (16, 6.0), (second + 4, 6.0), (54, 0.0)]).at(frame)
    pose.set('pupil_L.lx', pose.get('pupil_L.lx') + cross)
    pose.set('pupil_R.lx', pose.get('pupil_R.lx') - cross)
    curious = Curve([(0, 0.0), (second + 6, 0.0), (56, 1.0, ease_out), (72, 1.0), (KNOCK_LENGTH, 0.0)]).at(frame)
    if curious > 0.0:
        apply_controls(pose, mixed_state(full_state({}), full_state(CURIOUS), curious))
        pose.set('pupil_L.lx', pose.get('pupil_L.lx') + cross)
        pose.set('pupil_R.lx', pose.get('pupil_R.lx') - cross)
    shut = 0.0
    for knock in KNOCK_FRAMES:
        shut = max(shut, Curve([(knock - 1, 0.0), (knock + 1, 0.7), (knock + 5, 0.0)]).at(frame))
    shut = max(shut, Curve([(64, 0.0), (67, 1.0), (69, 1.0), (75, 0.0)]).at(frame))
    if shut > 0.0:
        blink(pose, shut)
    wings_away(pose, wings_away_during(frame, KNOCK_LENGTH, fade=WINGS_FADE))
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# Tugging a card's corner (on his left: the app mirrors the clip for a corner on his right).

TUG_LENGTH = 90

# How far he turns toward the corner and dives to reach it (degrees), as the worm snack's catch does (its dive,
# mirrored): turned a little toward the corner, he tips over about the bottom of his body, so his beak meets the
# card's edge beside him.
TUG_TURN = 32.0
TUG_REACH = -68.0
TUG_PULL = -62.0


def tug_pose(frame):
    """The tug at [frame] (90 frames, rest at both ends)."""
    pose = rest_pose()
    grab = GRAB_FRAME
    let_go = RELEASE_FRAME
    table = {
        'body.ry': [(0, 0.0), (12, TUG_TURN, ease_out), (let_go + 10, TUG_TURN), (80, 0.0, ease_in_out),
                    (TUG_LENGTH, 0.0)],
        # A wiggle, the wind-up, the dive to the corner, the pull up with two small tugs, the rock back.
        'body.rz': [(0, 0.0), (8, 0.0), (12, -4.0), (16, 4.0), (20, 0.0), (24, 8.0, ease_out),
                    (grab, TUG_REACH, ease_in), (grab + 4, TUG_REACH + 2.0), (40, TUG_PULL, ease_out),
                    (44, TUG_PULL - 4.0), (48, TUG_PULL + 1.0), (52, TUG_PULL - 3.0), (let_go, TUG_PULL),
                    (let_go + 8, 12.0, ease_out), (let_go + 16, -4.0), (let_go + 24, 0.0), (TUG_LENGTH, 0.0)],
        'body.y': [(0, 0.0), (12, 18.0), (24, 14.0), (grab, 24.0, ease_in), (let_go, 20.0), (let_go + 8, -6.0),
                   (let_go + 18, 0.0), (TUG_LENGTH, 0.0)],
        'body.sy': [(0, 1.0), (12, 0.94), (24, 0.93), (grab, 0.97), (let_go, 1.0), (let_go + 6, 1.05),
                    (let_go + 14, 0.98), (74, 1.0), (TUG_LENGTH, 1.0)],
        'face.rz': [(0, 0.0), (grab, -8.0), (let_go, -8.0), (let_go + 12, 0.0), (TUG_LENGTH, 0.0)],
        'face.ry': [(0, 0.0), (grab, 10.0), (let_go, 10.0), (let_go + 12, 0.0), (TUG_LENGTH, 0.0)],
        'tail.rz': [(0, 0.0), (8, 12.0), (12, 4.0), (16, 12.0), (24, 6.0), (grab, 18.0), (44, 10.0), (52, 16.0),
                    (let_go + 8, -10.0), (let_go + 20, 4.0), (80, 0.0), (TUG_LENGTH, 0.0)],
        'comb.rz': [(0, 0.0), (24, -4.0), (grab, 10.0), (44, 4.0), (52, 8.0), (let_go + 6, -10.0),
                    (let_go + 16, 5.0), (80, 0.0), (TUG_LENGTH, 0.0)],
        # The beak opens to take the corner and snaps shut on it; it opens again to let go.
        'jaw.rx': [(0, 0.0), (grab - 7, 0.0), (grab - 3, 22.0, ease_out), (grab, 2.0, ease_in), (let_go - 2, 2.0),
                   (let_go + 2, 18.0, ease_out), (let_go + 10, 0.0), (TUG_LENGTH, 0.0)],
        'jaw.y': [(0, 0.0), (grab - 7, 0.0), (grab - 3, 6.0, ease_out), (grab, 0.0, ease_in), (let_go - 2, 0.0),
                  (let_go + 2, 6.0, ease_out), (let_go + 10, 0.0), (TUG_LENGTH, 0.0)],
    }
    keyed(pose, frame, table)
    # His eyes: on the corner, squeezed with effort while he pulls, wide when it snaps back, then a happy blink.
    look_x = Curve([(0, 0.0), (10, -8.0), (let_go + 10, -8.0), (80, 0.0)]).at(frame)
    look_y = Curve([(0, 0.0), (14, 8.0), (let_go, 8.0), (let_go + 6, 0.0)]).at(frame)
    effort = Curve([(grab, 0.0), (grab + 6, 0.4), (let_go - 2, 0.4), (let_go, 0.0)]).at(frame)
    surprise = Curve([(let_go, 0.0), (let_go + 4, 1.0, ease_out), (let_go + 18, 0.8), (76, 0.0)]).at(frame)
    if surprise > 0.0:
        wide_eyes(pose, surprise)
    shut = max(effort, Curve([(76, 0.0), (79, 1.0), (81, 1.0), (86, 0.0)]).at(frame))
    if shut > 0.0:
        blink(pose, shut)
    pose.set('pupil_L.lx', pose.get('pupil_L.lx') + look_x)
    pose.set('pupil_R.lx', pose.get('pupil_R.lx') + look_x)
    pose.set('pupil_L.ly', pose.get('pupil_L.ly') + look_y)
    pose.set('pupil_R.ly', pose.get('pupil_R.ly') + look_y)
    wings_away(pose, wings_away_during(frame, TUG_LENGTH, fade=WINGS_FADE))
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# The morning crow (silent: the sun bubble is the layer's).

CROW_LENGTH = 92


def crow_beat(frame):
    """How wide the beak is open at [frame] of the crow: four beats, the last one held longest."""
    opening = Curve([(0, 0.0), (16, 0.0), (CROW_BEATS[0], 1.0, ease_out), (28, 0.7), (CROW_BEATS[1], 1.0),
                     (37, 0.7), (CROW_BEATS[2], 1.0), (46, 0.75), (CROW_BEATS[3], 1.0), (64, 0.9),
                     (70, 0.0, ease_in), (CROW_LENGTH, 0.0)])
    return opening.at(frame)


def crow_pose(frame):
    """The crow at [frame] (92 frames, rest at both ends)."""
    pose = rest_pose()
    table = {
        # Breathe in and rise on his toes, chest out, head back, then the crow, a proud settle.
        'root.y': [(0, 0.0), (8, 6.0), (18, -10.0, ease_out), (64, -10.0), (74, 2.0), (82, 0.0),
                   (CROW_LENGTH, 0.0)],
        'body.sy': [(0, 1.0), (8, 0.95), (18, 1.07, ease_out), (64, 1.06), (72, 0.98), (80, 1.0),
                    (CROW_LENGTH, 1.0)],
        'body.sx': [(0, 1.0), (8, 1.03), (18, 0.98), (64, 0.98), (72, 1.01), (CROW_LENGTH, 1.0)],
        'body.rx': [(0, 0.0), (8, 3.0), (20, -16.0, ease_out), (64, -16.0), (74, 2.0), (84, 0.0),
                    (CROW_LENGTH, 0.0)],
        'face.y': [(0, 0.0), (20, -26.0, ease_out), (64, -26.0), (76, 0.0), (CROW_LENGTH, 0.0)],
        'tail.rz': [(0, 0.0), (18, -8.0), (64, -8.0), (76, 4.0), (86, 0.0), (CROW_LENGTH, 0.0)],
        'tail.rx': [(0, 0.0), (18, -12.0), (64, -12.0), (80, 0.0), (CROW_LENGTH, 0.0)],
        # He turns a little to one side, so the open beak shows in three quarters.
        'body.ry': [(0, 0.0), (20, 16.0, ease_out), (64, 16.0), (80, 0.0, ease_in_out), (CROW_LENGTH, 0.0)],
    }
    keyed(pose, frame, table)
    # The beat: the beak opens wide on each syllable; the body and the comb shake a little with it.
    opening = crow_beat(frame)
    pose.set('jaw.rx', 20.0 * opening)
    pose.set('jaw.y', 40.0 * opening)
    pose.set('beak_top.rx', -12.0 * opening)
    pose.set('beak_top.y', -10.0 * opening)
    shake = 0.0
    if 20 <= frame <= 66:
        shake = Curve([(20, 0.0), (24, 1.0), (60, 1.0), (66, 0.0)]).at(frame)
    pose.set('body.rz', 1.5 * shake * cycle(frame, 9.0))
    pose.set('comb.rz', 4.0 * shake * cycle(frame, 9.0, 0.25) + Curve([(0, 0.0), (20, -6.0), (64, -6.0),
                                                                       (80, 3.0), (CROW_LENGTH, 0.0)]).at(frame))
    pose.set('wattles.rz', 6.0 * shake * cycle(frame, 9.0, 0.5))
    # His eyes: shut with joy while he crows, a happy look after.
    shut = Curve([(0, 0.0), (14, 0.0), (20, 1.0), (66, 1.0), (72, 0.0), (CROW_LENGTH, 0.0)]).at(frame)
    if shut > 0.0:
        blink(pose, shut)
    wings_away(pose, wings_away_during(frame, CROW_LENGTH, fade=WINGS_FADE))
    return pose


CLIPS = [
    Clip('playful_knock', KNOCK_LENGTH, knock_pose),
    Clip('playful_tug', TUG_LENGTH, tug_pose),
    Clip('playful_crow', CROW_LENGTH, crow_pose),
]
