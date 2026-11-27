"""Gallito's plays with the screen's cards: he lands on one, leans over one, digs his head into one.

What this file does: it makes the pieces of the three chosen plays as poses
of the 3D rig over time; the app's layer plays them one after another (PlayMove.kt). Landing: a jump into the air, a
short flight, a fall and a "plop" (a big squash and one bounce), then standing. Leaning: he rises behind a card's top
edge and lets his wings hang over its front. Digging: a rooster's scratch, then a headstand with his head under the
edge and his feet kicking in the air; his wings are hidden while he digs. Where
he is on the screen is not in the clips: the layer places him (his soles on the edge, or the leaning line on it).

Every piece writes no ground shadow (he stands on an edge, not on the ground) and no blinks: the face player gives
those. Pieces join without a jump: the standing pose is the rest pose; the jump ends and the fall starts on the
flight work's flap pose (clips/flight.py, flap_pose(0)), and the flight between them is its flap loop
(gallito_flight_flap). The wide eyes of the fall are the face work's (clips/face.py).

How it fits: build.py lists CLIPS with the others and writes them to res/raw as gallito_play_*.json. The layer's
PlayMove.kt copies a few frame numbers from here (where the element is pushed, where the wings are in front).
"""
import math

from clips.face import wide_eyes
from clips.flight import flap_pose
from clips.stage import resting_value, wings_away, wings_away_during
from engine.animation import Clip, Curve, ease_in, ease_out, smooth
from model.gallito import rest_pose

# The canvas line the layer puts on the element's top edge while he leans (his soles are at canvas y 940 when he
# stands): PlayMove.kt places him so this line sits on the edge.
LEAN_LINE = 650.0

# The headstand: turned this far (degrees, toward the screen's left) and lowered this far (canvas pixels), his face is
# under the edge and his body and feet are above it.
HEADSTAND_TURN = -165.0
HEADSTAND_DROP = 395.0

# ---------------------------------------------------------------------------------------------------------------------
# Small pose tools.

def wave(frame, period, phase=0.0):
    """A sine from -1 to 1 with [period] frames, shifted by [phase] (a part of a period)."""
    return math.sin(2.0 * math.pi * (frame / float(period) + phase))


def curve(keys, frame):
    """The value at [frame] of the keyed curve [keys] (frame, value) or (frame, value, easing); see Curve."""
    return Curve(keys).at(frame)


def breathe(pose, frame):
    """A slow breath: the body grows 1 percent taller and back every two seconds."""
    pose.multiply('body.sy', 1.0 + 0.01 * (0.5 - 0.5 * math.cos(2.0 * math.pi * frame / 120.0)))


def look(pose, x, y):
    """Both pupils look [x] pixels sideways (below 0: the screen's left) and [y] down (below 0: up)."""
    pose.add('pupil_L.lx', x)
    pose.add('pupil_R.lx', x)
    pose.add('pupil_L.ly', y)
    pose.add('pupil_R.ly', y)


def tuck(pose, amount):
    """The legs fold up under him: 0 standing, 1 tucked."""
    pose.multiply('leg_L.sy', 1.0 - 0.55 * amount)
    pose.multiply('leg_R.sy', 1.0 - 0.55 * amount)


def wings(pose, left, right=None):
    """The wings' turn in the screen's plane: [left] for the left wing (above 0 lifts it out and up, below 0 folds it
    across his chest), and its mirror for the right one unless [right] is given."""
    if right is None:
        right = -left
    pose.set('wing_L.rz', left)
    pose.set('wing_R.rz', right)


def squash(pose, height, width):
    """Squashes or stretches him about his feet: [height] and [width] are scales (1 is his size)."""
    pose.multiply('root.sy', height)
    pose.multiply('root.sx', width)


def blend_toward(pose, target, amount):
    """Moves every channel of [pose] and of [target] toward [target]'s value by [amount] (0 stays, 1 becomes
    [target] exactly): a channel [target] leaves unset goes toward its rest value. For the body's channels only (a
    face part's own scale rests at 1, which resting_value does not know): the face is set after it."""
    channels = set(pose.values) | set(target.values)
    for channel in sorted(channels):
        start = pose.get(channel, resting_value(channel))
        end = target.get(channel, resting_value(channel))
        pose.set(channel, start + (end - start) * amount)


def depth_layer(pose):
    """The 3D layer every clip has (model/retarget.add_depth), without the body's lean turn (the plays turn the body
    themselves): the head follows the eyes, a wing turned in the screen's plane swings a little toward the viewer, the
    tail and comb swing in depth."""
    look_x = (pose.get('pupil_L.lx') + pose.get('pupil_R.lx')) / 2.0
    look_y = (pose.get('pupil_L.ly') + pose.get('pupil_R.ly')) / 2.0
    pose.add('face.ry', -0.9 * look_x)
    pose.add('face.rx', 0.5 * look_y)
    for side in ('L', 'R'):
        pose.add('wing_%s.ry' % side, -0.2 * pose.get('wing_%s.rz' % side))
    pose.add('tail.ry', pose.get('tail.rz'))
    pose.add('comb.ry', 0.6 * pose.get('comb.rz'))


def piece(name, frames, pose_of, loop=False, depth=True):
    """A clip named [name] (written as gallito_<name>.json), [frames] long; [pose_of] sets its pose at a frame on the
    rest pose. Every piece has no ground shadow and the 3D layer ([depth]; a piece that blends into the flight's pose
    adds the layer itself, before the blend, since the flight's clips have it in their own poses)."""
    def pose_at(frame):
        pose = rest_pose()
        pose.set('shadow.o', 0.0)
        pose_of(pose, frame)
        if depth:
            depth_layer(pose)
        return pose
    return Clip(name, frames, pose_at, avatar=False, loop=loop)


# ---------------------------------------------------------------------------------------------------------------------
# 1. Landing on an element.

def jump(pose, frame):
    """A deep crouch and a high jump (46 frames): the element is pushed at frame 14, he leaves it at 16, and he ends
    on the flight's pose."""
    squash(pose, curve([(0, 1), (14, 0.8), (20, 1.12, ease_out), (32, 1)], frame),
           curve([(0, 1), (14, 1.1), (20, 0.93, ease_out), (32, 1)], frame))
    wings(pose, curve([(0, 0), (14, 30), (20, 150, ease_out)], frame))
    tuck(pose, curve([(0, 0), (20, 0), (30, 1, ease_out)], frame))
    # From frame 24 he eases into the flight's pose (the flight work's flap_pose(0)), where its flap loop takes over.
    depth_layer(pose)
    blend_toward(pose, flap_pose(0), smooth(min(1.0, max(0.0, (frame - 24) / 22.0))))


def fall(pose, frame):
    """The fall onto the element (36 frames): from the flight's pose he lifts his wings straight up, lets his legs
    hang and opens his eyes wide; the layer drops him."""
    wings(pose, 150.0 + 8.0 * wave(frame, 8))
    pose.set('leg_L.rz', 8.0)
    pose.set('leg_R.rz', -8.0)
    pose.multiply('body.sy', 1.05)
    # The first 8 frames come out of the flight's pose (the body only: the face is set after, from its own rest), and
    # the eyes open wide over the first 6 (the face work's surprise).
    depth_layer(pose)
    blend_toward(pose, flap_pose(0), 1.0 - smooth(min(1.0, frame / 8.0)))
    wide_eyes(pose, smooth(min(1.0, frame / 6.0)))


def plop(pose, frame):
    """The landing (70 frames): a big squash at frame 0, one bounce (the layer lifts him) and a smaller squash at 30,
    then he settles on the rest pose."""
    squash(pose, curve([(0, 1), (4, 0.74, ease_out), (12, 1.1), (22, 1), (30, 1), (33, 0.9, ease_out), (39, 1.03),
                        (46, 1)], frame),
           curve([(0, 1), (4, 1.18, ease_out), (12, 0.93), (22, 1), (30, 1), (33, 1.06, ease_out), (39, 0.99),
                  (46, 1)], frame))
    pose.multiply('body.sy', curve([(0, 1.05), (4, 1)], frame))
    wings(pose, curve([(0, 150), (5, 70, ease_out), (12, 120), (20, 80), (30, 95), (36, 60), (54, 0)], frame))
    pose.set('leg_L.rz', curve([(0, 8), (6, 0)], frame))
    pose.set('leg_R.rz', curve([(0, -8), (6, 0)], frame))
    wide_eyes(pose, curve([(0, 1), (16, 0)], frame))


def stand(pose, frame):
    """Standing on an edge (a 4 second loop): he breathes and shifts his weight a little."""
    breathe(pose, frame)
    pose.set('body.rz', curve([(0, 0), (130, 0), (146, 2.5), (164, 2.5), (180, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# 2. Leaning over an element from behind it. His legs stay tucked (they are
# behind the element). The wings are drawn in front of the element only once they have swung up above its edge
# (PlayMove.kt: from frame 37 of the rise, until frame 12 of the leave).

def lean_rise(pose, frame):
    """He rises behind the edge (the layer lifts him), throws both wings up and over and lets them hang in front (60
    frames)."""
    tuck(pose, 1.0)
    wings(pose, curve([(0, 0), (26, 0), (37, 150, ease_out), (48, 0, ease_in), (54, 12), (60, 6)], frame))
    for side in ('L', 'R'):
        pose.set('wing_%s.rx' % side, curve([(0, 0), (37, 0), (48, 25)], frame))


def lean_loop(pose, frame):
    """Wings hanging over the edge (a 6 second loop): they swing a little, he breathes and bobs twice."""
    tuck(pose, 1.0)
    breathe(pose, frame)
    wings(pose, 6.0 + 5.0 * wave(frame, 120), -(6.0 + 5.0 * wave(frame, 120, 0.5)))
    for side in ('L', 'R'):
        pose.set('wing_%s.rx' % side, 25.0)
    pose.set('root.y', curve([(0, 0), (180, 0), (190, -3), (200, 0), (210, -3), (220, 0)], frame))


def lean_leave(pose, frame):
    """He throws his wings back up over the edge and sinks behind it (the layer lowers him) (54 frames)."""
    tuck(pose, 1.0)
    wings(pose, curve([(0, 6), (12, 150, ease_out), (30, 0)], frame))
    for side in ('L', 'R'):
        pose.set('wing_%s.rx' % side, curve([(0, 25), (12, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# 8. Digging his head into an element as if it were the ground. He is
# round with short legs, so he digs as a headstand: he flips forward about his chest (the camera bone turns the whole
# of him) and his head goes under the edge, hidden by the element, while his feet kick in the air.

def scratch(pose, frame, at, side, facing):
    """A chicken's scratch at frame [at] with the [side] foot ("L" or "R"): it kicks back, away from where he faces
    ([facing]: 1 the screen's left, -1 its right), and comes back, with a small hop (18 frames)."""
    t = frame - at
    if t < 0 or t > 18:
        return
    pose.add('leg_%s.rz' % side, facing * curve([(0, 0), (6, -38, ease_out), (18, 0)], t))
    pose.add('root.y', curve([(0, 0), (5, -6, ease_out), (12, 0)], t))


def dive(pose, frame, start, facing):
    """The crouch and the flip into the headstand toward [facing] (1 the screen's left, -1 its right), [start] the
    frame the crouch starts: his head is under the edge 34 frames later."""
    t = frame - start
    squash(pose, curve([(0, 1), (16, 0.9), (22, 1.04, ease_out), (30, 1)], t),
           curve([(0, 1), (16, 1.05), (22, 0.98, ease_out), (30, 1)], t))
    pose.set('camera.rz', facing * curve([(0, 0), (16, 0), (34, HEADSTAND_TURN, ease_in)], t))
    pose.set('camera.y', curve([(0, 0), (16, 0), (22, -30, ease_out), (34, HEADSTAND_DROP, ease_in)], t))
    pose.set('body.ry', facing * curve([(0, 0), (16, 0), (34, 30)], t))
    wings(pose, curve([(0, 0), (16, 25), (30, 60)], t))
    look(pose, facing * curve([(0, 0), (10, -6)], t), curve([(0, 0), (10, 8)], t))


def headstand(pose, frame, start, end, facing):
    """Head under the edge from [start] to [end] (turned toward [facing]): he wobbles, pushes a little deeper, kicks
    his feet in the air and wags his tail; it all fades in and out over 14 frames."""
    t = frame - start
    amount = smooth(max(0.0, min(1.0, t / 14.0, (end - frame) / 14.0)))
    pose.set('camera.rz', facing * (HEADSTAND_TURN + 4.0 * amount * wave(t, 26)))
    pose.set('camera.y', HEADSTAND_DROP + 6.0 * amount * abs(wave(t, 40)))
    pose.set('body.ry', facing * 30.0)
    pose.set('leg_L.rz', 22.0 * amount * wave(t, 14))
    pose.set('leg_R.rz', -22.0 * amount * wave(t, 14, 0.5))
    pose.set('tail.rz', 15.0 * amount * wave(t, 12))
    wings(pose, 60.0 + 14.0 * amount * wave(t, 10), -60.0 - 14.0 * amount * wave(t, 10, 0.3))


def pop_out(pose, frame, start, facing):
    """A push, then he springs out backward at [start] + 12, rights himself in the air and lands on his feet at
    + 32 (50 frames)."""
    t = frame - start
    pose.set('camera.rz', facing * curve([(0, HEADSTAND_TURN), (12, HEADSTAND_TURN), (28, 12, ease_out), (38, -3),
                                          (46, 0)], t))
    pose.set('camera.y', curve([(0, HEADSTAND_DROP), (8, HEADSTAND_DROP + 14), (12, HEADSTAND_DROP + 14),
                                (24, -40, ease_out), (32, 0, ease_in)], t))
    pose.set('body.ry', facing * curve([(0, 30), (12, 30), (28, 0)], t))
    squash(pose, curve([(0, 1), (32, 1), (36, 0.9, ease_out), (44, 1.02), (50, 1)], t),
           curve([(0, 1), (32, 1), (36, 1.06, ease_out), (44, 0.99), (50, 1)], t))
    wings(pose, curve([(0, 60), (12, 60), (24, 130), (36, 50), (50, 0)], t))


def shake(pose, frame, start):
    """He shakes the dust off: the head turns left and right, fading out over 50 frames, and the comb flops."""
    t = frame - start
    if t < 0:
        return
    amount = max(0.0, 1.0 - t / 50.0)
    pose.add('face.ry', 22.0 * amount * wave(t, 14))
    pose.set('comb.rz', 6.0 * amount * wave(t, 14, 0.2))
    pose.add('body.rz', 2.0 * amount * wave(t, 14))


def dig(pose, frame, facing):
    """The dig toward [facing] (1 the screen's left, -1 its right; 350 frames): he turns and scratches the edge three
    times (at 30, 52 and 74; dust flies back), looks at the spot, flips in (head under from about 124), kicks, springs
    out at 232, shakes and stands. His wings fold away in the first 12 frames and come back in the last 12."""
    if frame < 110:
        pose.set('body.ry', facing * curve([(0, 0), (24, 40), (94, 40), (108, 0)], frame))
        scratch(pose, frame, 30, 'R', facing)
        scratch(pose, frame, 52, 'L', facing)
        scratch(pose, frame, 74, 'R', facing)
        look(pose, facing * curve([(0, 0), (24, -6)], frame), curve([(0, 0), (90, 2), (104, 9)], frame))
    elif frame < 128:
        dive(pose, frame, 94, facing)
    elif frame < 220:
        headstand(pose, frame, 128, 220, facing)
    else:
        pop_out(pose, frame, 220, facing)
        shake(pose, frame, 276)
    wings_away(pose, wings_away_during(frame, 350))


def dig_left(pose, frame):
    """The dig turning to the screen's left (his head goes in left of his feet)."""
    dig(pose, frame, 1.0)


def dig_right(pose, frame):
    """The dig turning to the screen's right, for a perch near a card's left end."""
    dig(pose, frame, -1.0)


CLIPS = [
    piece('play_jump', 46, jump, depth=False),
    piece('play_fall', 36, fall, depth=False),
    piece('play_plop', 70, plop),
    piece('play_stand', 240, stand, loop=True),
    piece('play_lean_rise', 60, lean_rise),
    piece('play_lean_loop', 360, lean_loop, loop=True),
    piece('play_lean_leave', 54, lean_leave),
    piece('play_dig', 350, dig_left),
    piece('play_dig_right', 350, dig_right),
]
