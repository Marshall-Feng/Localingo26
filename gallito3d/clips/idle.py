"""Gallito's little shows on his perch: a yawn and stretch, a shake, a one-leg balance, nodding off, a sneeze, humming.

What this file does: it makes six new clips of the 3D rig (no designers' clip behind them), each a short one-shot that
starts and ends on the rest pose, so the app can play them between his idle loops like the stage's look, peck and
preen. Each clip is keyed curves on the rig's channels (as in clips/stage.py), plus the eyes and the wings with the
stage's helpers. They are short and quick.

- idle_yawn: a big beak-wide yawn with his eyes squeezed shut, then one leg and one wing stretched back.
- idle_shake: a full-body feather shake that ends fluffy, then smooths down.
- idle_balance: he tucks one leg up, wobbles, tips and catches himself with a quick flap of both wings.
- idle_nod: his head droops slowly, snaps up wide-eyed, and he looks around as if nothing happened.
- idle_sneeze: a tiny build-up, then a sneeze (the app drops one feather at SNEEZE_FRAME).
- idle_hum: he sways to a tune with his eyes closed and a foot tapping (the app draws the music notes, NOTE_FRAMES).

The team's rules: his wings are hidden in a move of his own and show only when he stands still, waves, preens or
flies. The yawn's stretch and the shake show them (they are a wing stretch and a fluff, like the preen);
the other moves hide them in their first frames and bring them back in their last; the balance shows them only for
its catching flap. His eyes close with the upper lid alone (clips/stage.py's lids).

Channel directions (the rig's, as in clips/stage.py): root.ry and body.ry above 0 turn him to the viewer's left;
body.rz above 0 leans him to the viewer's left; body.rx above 0 bows his top toward the viewer; wing_L.rz above 0 and
wing_R.rz below 0 lift the wings out; a pupil's lx below 0 looks to the viewer's left, its ly below 0 looks up; a
leg's y below 0 lifts it and its z above 0 moves it back.

How it fits: build.py lists CLIPS and writes them to res/raw/gallito_idle_*.json; the app's stage Gallito plays them
(view/core), and copies SNEEZE_FRAME and NOTE_FRAMES.
"""
import math

from clips.face import HAPPY, WIDE, apply_controls, full_state, mixed_state
from clips.stage import SHUT_FROM, blink_at, lids, look, wings_away
from engine.animation import Clip, Curve, ease_in, ease_in_out, ease_out
from model.gallito import rest_pose


# An open, level look (the lids up and straight): at phone size his resting lids read as a little cross, so a move
# that ends "as if nothing happened" passes through this look on its way back to rest.
OPEN_LEVEL = {'lid': -0.6, 'lidTurn': -10, 'low': -0.4}


def face_toward(pose, brief, amount):
    """Moves his face from rest toward the face state [brief] (face controls, clips/face.py) by [amount] (0 to 1). The
    happy arches and the closed lines do not fade: they show from half way."""
    face_between(pose, {}, brief, amount)


def face_between(pose, first, second, amount):
    """Sets his face between the face states [first] and [second] (face controls) at [amount] (0 is [first]). The
    happy arches and the closed lines do not fade: they show from half way."""
    state = mixed_state(full_state(first), full_state(second), amount)
    for side in ('L', 'R'):
        for control in ('arch', 'closed'):
            shown = 0.0
            if state[0][side][control] >= 0.5:
                shown = 1.0
            state[0][side][control] = shown
    apply_controls(pose, state)


def eyes_closing(pose, amount, arches=False, cheeks=0.0):
    """Closes both eyes by [amount] (0 open, 1 shut) the clean way: a partly closed eye is the upper lid alone, as in a
    blink, and a shut eye shows the closed line, or the happy arches when [arches] (with the cheeks puffed by
    [cheeks], 0 to 1). A partly closed eye with its lower lid raised too read as a slit with white corners at phone
    size, so the arches come only once the eye is
    shut."""
    if arches and amount >= SHUT_FROM:
        face_toward(pose, {'lid': HAPPY['lid'], 'arch': 1, 'low': 0.3, 'cheek': cheeks}, 1.0)
        return
    lids(pose, amount)


def wings_hidden(frame, frames, fade=10):
    """How hidden the wings are at [frame] of a one-shot [frames] long: they go away in its first [fade] frames and
    come back in its last [fade], so it starts and ends at rest."""
    return Curve([(0, 0.0), (fade, 1.0), (frames - fade, 1.0), (frames, 0.0)]).at(frame)


# ---------------------------------------------------------------------------------------------------------------------
# 1. The yawn and stretch (100 frames): the beak opens wide as his head goes back and his eyes squeeze shut, it closes
# with a little smack, then he turns a little and stretches his right leg and wing back together, the way a chicken
# does, and stands at rest.

YAWN_FRAMES = 100


def yawn_pose(frame):
    """The yawn and stretch at [frame]."""
    pose = rest_pose()
    # The yawn: open from 4 to 16, held to 30, closed by 40 (a short smack at 42).
    opening = Curve([(0, 0.0), (4, 0.12), (16, 1.0, ease_out), (30, 0.92), (40, 0.0, ease_in_out),
                     (YAWN_FRAMES, 0.0)]).at(frame)
    pose.set('jaw.y', 62.0 * opening)
    pose.set('jaw.sx', 1.0 + 0.3 * opening)
    pose.set('mouth.sx', 1.0 + 0.3 * opening)
    pose.set('beak_top.y', -10.0 * opening)
    pose.set('beak_top.sx', 1.0 + 0.12 * opening)
    pose.set('body.rx', -7.0 * opening)
    pose.set('body.sy', 1.0 + 0.05 * opening)
    pose.set('body.sx', 1.0 - 0.02 * opening)
    pose.set('face.y', -6.0 * opening)
    pose.set('comb.rz', -4.0 * opening)
    smack = Curve([(38, 0.0), (42, 1.0), (46, 0.0), (YAWN_FRAMES, 0.0)]).at(frame)
    pose.set('jaw.y', pose.get('jaw.y') + 3.0 * smack)
    # The eyes: shut through the yawn and the stretch (the full-body closed eye, as in a blink), opening as he lets the
    # stretch go.
    # closed (with a glitch seam)").
    lids(pose, Curve([(0, 0.0), (8, 1.0), (84, 1.0), (92, 0.0, ease_out), (YAWN_FRAMES, 0.0)]).at(frame))
    # The stretch: he turns a little to the viewer's left, his right leg reaches back and up, his right wing fans
    # down and back over it; a little tremble at full stretch.
    stretch = Curve([(0, 0.0), (44, 0.0), (58, 1.0, ease_out), (76, 1.0), (90, 0.0, ease_in_out),
                     (YAWN_FRAMES, 0.0)]).at(frame)
    tremble = 0.0
    if 58 <= frame <= 76:
        tremble = math.sin(2.0 * math.pi * (frame - 58) / 6.0) * math.sin(math.pi * (frame - 58) / 18.0)
    pose.set('root.ry', 22.0 * stretch)
    pose.set('body.rx', pose.get('body.rx') + 6.0 * stretch)
    pose.set('body.x', -6.0 * stretch)
    pose.set('leg_R.z', 58.0 * stretch)
    pose.set('leg_R.y', -22.0 * stretch)
    pose.set('leg_R.rx', 48.0 * stretch + 2.0 * tremble)
    pose.set('wing_R.rz', -38.0 * stretch - 2.0 * tremble)
    pose.set('wing_R.ry', 30.0 * stretch)
    pose.set('wing_R.sx', 1.0 + 0.3 * stretch)
    pose.set('wing_R.sy', 1.0 + 0.15 * stretch)
    pose.set('tail.rz', -8.0 * stretch)
    pose.set('tail.sx', 1.0 + 0.1 * stretch)
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# 2. The shake off (84 frames): a quick squash, a full-body shake that twists him left and right, each twist a little
# smaller, his feathers puffing up as he shakes; he stays fluffy for a moment with happy eyes, then smooths down.

SHAKE_FRAMES = 84
SHAKE_PERIOD = 9.0


def shake_pose(frame):
    """The shake off at [frame]."""
    pose = rest_pose()
    # The gathering squash (frames 0 to 6).
    gather = 0.0
    if frame < 6:
        gather = math.sin(math.pi * frame / 6.0)
    # The shake: from 4 to 40, strongest at first.
    strength = Curve([(0, 0.0), (4, 0.0), (8, 1.0, ease_out), (40, 0.0, ease_in_out),
                      (SHAKE_FRAMES, 0.0)]).at(frame)
    twist = math.sin(2.0 * math.pi * (frame - 4) / SHAKE_PERIOD)
    late = math.sin(2.0 * math.pi * (frame - 6) / SHAKE_PERIOD)
    # The fluff: his feathers puff up during the shake, hold, and smooth down from 54 to 74 (a small settle after).
    fluff = Curve([(0, 0.0), (8, 0.0), (36, 1.0, ease_out), (54, 1.0), (74, -0.08, ease_in_out), (80, 0.0),
                   (SHAKE_FRAMES, 0.0)]).at(frame)
    pose.set('body.sy', 1.0 - 0.05 * gather + 0.05 * fluff)
    pose.set('body.sx', 1.0 + 0.04 * gather + 0.13 * fluff)
    pose.set('body.rz', 8.0 * strength * twist)
    pose.set('body.ry', 10.0 * strength * twist)
    pose.set('face.ry', -12.0 * strength * late)
    pose.set('comb.rz', -10.0 * strength * late + 3.0 * fluff)
    pose.set('tail.rz', 8.0 * strength * late)
    pose.set('tail.rx', -8.0 * fluff)
    pose.set('tail.sx', 1.0 + 0.12 * fluff)
    pose.set('tail.sy', 1.0 + 0.08 * fluff)
    # The wings flick out on every twist and stand a little out while he is fluffy.
    flick = 20.0 * strength * abs(twist) + 9.0 * max(0.0, fluff)
    pose.set('wing_L.rz', flick)
    pose.set('wing_R.rz', -flick)
    pose.set('wing_L.sx', 1.0 + 0.06 * max(0.0, fluff))
    pose.set('wing_R.sx', 1.0 + 0.06 * max(0.0, fluff))
    # The eyes: shut tight while he shakes, then happy arches with puffed cheeks while he is fluffy (the eyes stay shut
    # in between), opening as he smooths down.
    closing = Curve([(0, 0.0), (5, 1.0), (60, 1.0), (66, 0.0, ease_out), (SHAKE_FRAMES, 0.0)]).at(frame)
    cheeks = Curve([(42, 0.0), (47, 0.5), (54, 0.5), (60, 0.0)]).at(frame)
    eyes_closing(pose, closing, 42 <= frame < 60, cheeks)
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# 3. The one-leg balance (96 frames): his weight goes onto his left foot and he tucks his right one up into his
# feathers, balances with small wobbles that grow, tips to the side with wide eyes and catches himself with a quick
# flap of both wings. Then he stands as if he meant it.

BALANCE_FRAMES = 96


def balance_pose(frame):
    """The balance at [frame]."""
    pose = rest_pose()
    # Onto one foot (0 to 12) and back onto both (from the catch at 52).
    onto = Curve([(0, 0.0), (12, 1.0, ease_in_out), (52, 1.0), (58, 0.0, ease_out),
                  (BALANCE_FRAMES, 0.0)]).at(frame)
    pose.set('body.x', -16.0 * onto)
    pose.set('leg_R.y', -34.0 * onto)
    pose.set('leg_R.sy', 1.0 - 0.45 * onto)
    pose.set('leg_R.x', -6.0 * onto)
    # The wobble: small sways that grow (12 to 46), then the tip to the viewer's right (46 to 54), then upright with
    # one small overshoot.
    grow = Curve([(12, 0.0), (20, 1.0), (46, 2.6, ease_in)]).at(frame)
    wobble = 0.0
    if 12 <= frame <= 46:
        wobble = grow * math.sin(2.0 * math.pi * (frame - 12) / 17.0)
    tip = Curve([(0, 0.0), (44, 0.0), (53, -11.0, ease_in), (60, 3.0, ease_out), (68, -1.0), (76, 0.0),
                 (BALANCE_FRAMES, 0.0)]).at(frame)
    pose.set('body.rz', 3.0 * onto + wobble + tip)
    pose.set('tail.rz', -1.5 * wobble - 0.6 * tip)
    pose.set('comb.rz', -1.2 * wobble - 0.8 * tip)
    # The eyes: focused while he balances, wide at the tip, then a calm look at the viewer and a blink.
    focus = Curve([(0, 0.0), (14, 1.0), (44, 1.0), (48, 0.0), (BALANCE_FRAMES, 0.0)]).at(frame)
    surprise = Curve([(0, 0.0), (46, 0.0), (50, 1.0, ease_out), (BALANCE_FRAMES, 1.0)]).at(frame)
    if 64 <= frame:
        # From wide eyes to an open, level look (he meant it), then rest.
        calm = Curve([(64, 0.0), (74, 1.0), (88, 1.0), (94, 2.0), (BALANCE_FRAMES, 2.0)]).at(frame)
        if calm <= 1.0:
            face_between(pose, WIDE, OPEN_LEVEL, calm)
        else:
            face_between(pose, OPEN_LEVEL, {}, calm - 1.0)
    elif surprise > 0.0:
        face_toward(pose, WIDE, surprise)
    else:
        face_toward(pose, {'lid': 0.25, 'lidTurn': -16, 'low': 0.12, 'lookY': 7, 'lookX': 3}, focus)
    # A blink (only while it closes the eyes, so it never resets the open look).
    if blink_at(frame, 80) > 0.0:
        lids(pose, blink_at(frame, 80))
    # The wings: hidden while he balances; the flap brings them out for the catch, and they stay.
    hidden = Curve([(0, 0.0), (10, 1.0), (48, 1.0), (52, 0.0, ease_out), (BALANCE_FRAMES, 0.0)]).at(frame)
    beat = Curve([(0, 0.0), (48, 0.0), (53, 75.0, ease_out), (58, 30.0), (62, 55.0), (72, 0.0, ease_in_out),
                  (BALANCE_FRAMES, 0.0)]).at(frame)
    pose.set('wing_L.rz', beat)
    pose.set('wing_R.rz', -beat)
    pose.set('wing_L.ry', -0.2 * beat)
    pose.set('wing_R.ry', 0.2 * beat)
    wings_away(pose, hidden)
    # The flap lifts him a little (frames 52 to 62).
    lift = 0.0
    if 52 <= frame <= 62:
        lift = math.sin(math.pi * (frame - 52) / 10.0)
    pose.set('root.y', -10.0 * lift)
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# 4. Nodding off and jolting awake (110 frames): his lids grow heavy and his head droops slowly, his eyes close; then
# his head snaps up with wide eyes, he looks left, looks right, and stands as if nothing happened.

NOD_FRAMES = 110


def nod_pose(frame):
    """Nodding off at [frame]."""
    pose = rest_pose()
    droop = Curve([(0, 0.0), (48, 1.0, ease_in), (51, 1.0), (55, -0.35, ease_out), (64, 0.0),
                   (NOD_FRAMES, 0.0)]).at(frame)
    pose.set('body.rx', 16.0 * droop)
    pose.set('body.y', 10.0 * max(0.0, droop) - 4.0 * min(0.0, droop))
    pose.set('face.y', 12.0 * droop)
    pose.set('body.rz', 3.0 * max(0.0, droop))
    pose.set('comb.rz', 6.0 * droop)
    pose.set('tail.rx', 6.0 * max(0.0, droop))
    # The snap: the comb whips and settles.
    whip = 0.0
    if 51 <= frame <= 75:
        whip = math.sin(2.0 * math.pi * (frame - 51) / 12.0) * (1.0 - (frame - 51) / 24.0)
    pose.set('comb.rz', pose.get('comb.rz') - 8.0 * whip)
    # The eyes: heavy, then shut (from 30); wide at the snap (52 to 70); then normal for the look around.
    if frame < 52:
        # Heavy lids, at most a third shut while held (nearly shut read as a slit), then shut in a frame or two.
        heavy = Curve([(0, 0.0), (20, 0.28), (36, 0.32), (39, 1.0)]).at(frame)
        lids(pose, heavy)
        look(pose, 0.0, 6.0 * min(1.0, frame / 30.0))
    else:
        # Wide eyes, then an open, level look while he looks around (innocent), then rest.
        calm = Curve([(52, 0.0), (68, 0.0), (78, 1.0), (98, 1.0), (106, 2.0), (NOD_FRAMES, 2.0)]).at(frame)
        sideways = Curve([(52, 0.0), (66, 0.0), (72, -12.0, ease_out), (80, -12.0), (86, 12.0, ease_in_out),
                          (94, 12.0), (100, 0.0, ease_in_out), (NOD_FRAMES, 0.0)]).at(frame)
        if calm <= 1.0:
            face_between(pose, WIDE, OPEN_LEVEL, calm)
        else:
            face_between(pose, OPEN_LEVEL, {}, calm - 1.0)
        look(pose, sideways, 0.0)
        # His head turns with his look.
        pose.set('body.ry', -1.2 * sideways)
        if blink_at(frame, 98) > 0.0:
            lids(pose, blink_at(frame, 98))
    wings_away(pose, wings_hidden(frame, NOD_FRAMES))
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# 5. The sneeze (66 frames): two little breaths in, his head going back and his eyes squinting, then the sneeze snaps
# his head forward (one feather pops loose: the app drops it at SNEEZE_FRAME), and a quick shake of the head.

SNEEZE_FRAMES = 66
SNEEZE_FRAME = 25


def sneeze_pose(frame):
    """The sneeze at [frame]."""
    pose = rest_pose()
    # The build-up: "ah" (to 9), "ah" (to 21), then the sneeze at 23 to 26 and the rebound.
    head = Curve([(0, 0.0), (9, -3.0, ease_out), (12, -2.0), (21, -9.0, ease_out), (26, 20.0, ease_in),
                  (34, -2.0, ease_out), (42, 0.0), (SNEEZE_FRAMES, 0.0)]).at(frame)
    tall = Curve([(0, 0.0), (9, 0.4), (12, 0.3), (21, 1.0), (26, -1.0, ease_in), (34, 0.1), (42, 0.0),
                  (SNEEZE_FRAMES, 0.0)]).at(frame)
    pose.set('body.rx', head)
    pose.set('body.sy', 1.0 + 0.05 * tall)
    pose.set('body.sx', 1.0 - 0.02 * tall)
    # The sneeze squashes him down a little.
    pose.set('body.y', -4.0 * min(0.0, tall))
    pose.set('face.y', -4.0 * max(0.0, tall))
    beak = Curve([(0, 0.0), (9, 0.2), (12, 0.1), (21, 0.4), (24, 1.0, ease_out), (27, 0.8), (31, 0.0),
                  (SNEEZE_FRAMES, 0.0)])
    pose.set('jaw.y', 26.0 * beak.at(frame))
    pose.set('comb.rz', -0.5 * head)
    pose.set('tail.rx', Curve([(0, 0.0), (23, 0.0), (27, -16.0, ease_out), (40, 0.0), (SNEEZE_FRAMES, 0.0)]).at(frame))
    # The head shake after it: a quick "brr" that fades.
    if 38 <= frame <= 56:
        fade = 1.0 - (frame - 38) / 18.0
        pose.set('face.ry', 12.0 * fade * math.sin(2.0 * math.pi * (frame - 38) / 8.0))
        pose.set('comb.rz', pose.get('comb.rz') - 6.0 * fade * math.sin(2.0 * math.pi * (frame - 40) / 8.0))
    # The eyes: squinting more with each breath, shut for the sneeze, open after; a blink at the end.
    squint = Curve([(0, 0.0), (9, 0.3), (12, 0.25), (21, 0.7), (SNEEZE_FRAMES, 0.0)]).at(frame)
    if frame < 22:
        # A squint of the upper lids alone, at most a third shut (a raised lower lid, or a lid held nearly shut, read as
        # a slit with white corners).
        lids(pose, 0.43 * squint)
    else:
        lids(pose, Curve([(22, 1.0), (32, 1.0), (37, 0.0, ease_out), (SNEEZE_FRAMES, 0.0)]).at(frame))
        if frame >= 52:
            lids(pose, blink_at(frame, 52))
    wings_away(pose, wings_hidden(frame, SNEEZE_FRAMES))
    return pose


# ---------------------------------------------------------------------------------------------------------------------
# 6. Humming (156 frames): he closes his eyes happily and sways to a tune, three sways, his head bobbing on each beat
# and his right foot tapping it. The app draws a music note rising from his beak at each beat (NOTE_FRAMES).

HUM_FRAMES = 156
HUM_START = 12
HUM_SWAY = 44.0
HUM_END = 144

# The beats: where a sway reaches its side (the app starts a note there).
NOTE_FRAMES = [23, 45, 67, 89, 111, 133]


def hum_pose(frame):
    """Humming at [frame]."""
    pose = rest_pose()
    strength = Curve([(0, 0.0), (HUM_START, 0.0), (HUM_START + 12, 1.0), (HUM_END - 10, 1.0), (HUM_END, 0.0),
                      (HUM_FRAMES, 0.0)]).at(frame)
    phase = (frame - HUM_START) / HUM_SWAY
    sway = math.sin(2.0 * math.pi * phase)
    # Each beat (each side) dips him a little: twice a sway.
    beat = abs(math.sin(2.0 * math.pi * phase))
    pose.set('body.rz', 5.0 * strength * sway)
    pose.set('face.rz', -2.0 * strength * sway)
    pose.set('body.y', 3.0 * strength * beat)
    pose.set('body.sy', 1.0 - 0.015 * strength * beat)
    pose.set('comb.rz', 4.0 * strength * math.sin(2.0 * math.pi * (phase - 0.08)))
    pose.set('tail.rz', -4.0 * strength * math.sin(2.0 * math.pi * (phase - 0.1)))
    # The right foot taps on each beat.
    tap = math.sin(math.pi * ((frame - HUM_START) % (HUM_SWAY / 2.0)) / (HUM_SWAY / 2.0))
    pose.set('leg_R.y', -7.0 * strength * max(0.0, tap - 0.4) / 0.6)
    # The eyes: they close like a blink, show happy arches through the tune, and open like a blink.
    closing = Curve([(0, 0.0), (6, 1.0), (HUM_END - 2, 1.0), (HUM_END + 6, 0.0, ease_out),
                     (HUM_FRAMES, 0.0)]).at(frame)
    eyes_closing(pose, closing, 6 <= frame <= HUM_END - 2)
    wings_away(pose, wings_hidden(frame, HUM_FRAMES))
    return pose


CLIPS = [
    Clip('idle_yawn', YAWN_FRAMES, yawn_pose),
    Clip('idle_shake', SHAKE_FRAMES, shake_pose),
    Clip('idle_balance', BALANCE_FRAMES, balance_pose),
    Clip('idle_nod', NOD_FRAMES, nod_pose),
    Clip('idle_sneeze', SNEEZE_FRAMES, sneeze_pose),
    Clip('idle_hum', HUM_FRAMES, hum_pose),
]
