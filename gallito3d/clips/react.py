"""Gallito responds to the learner: the wing-five, the confetti toss, taking notes, welcome back and his tap reactions.

What this file does: it makes the reactions' pieces as poses of the 3D rig over time (no designers' file has them),
short and quick. Each piece starts
and ends on a pose the next one starts from: the rest pose, or a held pose named here (the wing up, the notepad held).
Where he is on the screen is not in the clips: the layer places him (his soles on his card's top edge). The things he
holds or throws (the notepad and pencil, the confetti, the screen's main button) are not his parts: the app draws them
at his attach points (wing_L_tip, wing_R_tip, foot_L, foot_R), frame by frame.

His wings follow the team's rule for his own moves: hidden while he moves (the giggle's wiggle, the spin, the dizzy
wobble, the hop out from behind the card), shown when a wing does something (the wing-five, the toss, holding the
notepad, the wave). Full-body blinks close an eye with the upper lid (clips/face.py blink); in the app the random
blinks come from the face player, not the clips.

How it fits: build.py lists CLIPS and writes them to res/raw as gallito_react_*.json; the app's moves copy a few frame
numbers from here (the frame of the slap, of the toss's release, of the hop's takeoff and landing).
"""
import math

from clips.face import HAPPY, OPEN, apply_controls, blink, full_state, mixed_state
from clips.stage import wings_away
from engine.animation import Clip, Curve, ease_in, ease_in_out, ease_out, smooth
from model.gallito import rest_pose


# ---------------------------------------------------------------------------------------------------------------------
# Small pose tools.

def curve(keys, frame):
    """The value at [frame] of the keyed curve [keys] (frame, value) or (frame, value, easing); see Curve."""
    return Curve(keys).at(frame)


def wave(frame, period, phase=0.0):
    """A sine from -1 to 1 with [period] frames, shifted by [phase] (a part of a period)."""
    return math.sin(2.0 * math.pi * (frame / float(period) + phase))


def face(pose, state, amount):
    """Sets his face to [state] (a brief face state of clips/face.py: HAPPY, OPEN ...) by [amount] (0 rest, 1 the
    state). It sets every face channel, so a look is added after it."""
    apply_controls(pose, mixed_state(full_state({}), full_state(state), amount))


def look(pose, x, y):
    """Both pupils look [x] canvas pixels sideways (below 0: the screen's left) and [y] down (below 0: up), on top of
    the face's own look."""
    pose.add('pupil_L.lx', x)
    pose.add('pupil_R.lx', x)
    pose.add('pupil_L.ly', y)
    pose.add('pupil_R.ly', y)


def squash(pose, height, width):
    """Squashes or stretches him about his feet: [height] and [width] are scales (1 is his size)."""
    pose.multiply('root.sy', height)
    pose.multiply('root.sx', width)


def depth_layer(pose):
    """The 3D layer every clip has: the head follows the eyes, a wing turned in the screen's plane swings a little
    toward the viewer, the tail and comb swing in depth (as clips/play.py)."""
    look_x = (pose.get('pupil_L.lx') + pose.get('pupil_R.lx')) / 2.0
    look_y = (pose.get('pupil_L.ly') + pose.get('pupil_R.ly')) / 2.0
    pose.add('face.ry', -0.9 * look_x)
    pose.add('face.rx', 0.5 * look_y)
    for side in ('L', 'R'):
        pose.add('wing_%s.ry' % side, -0.2 * pose.get('wing_%s.rz' % side))
    pose.add('tail.ry', pose.get('tail.rz'))
    pose.add('comb.ry', 0.6 * pose.get('comb.rz'))


def piece(name, frames, pose_of, loop=False):
    """A clip named [name] (written as gallito_<name>.json), [frames] long; [pose_of] sets its pose at a frame on the
    rest pose. His ground shadow stays, as in his idle loop and the stage's clips, which the reactions start from and
    go back to (a piece that leaves the ground sets it itself)."""
    def pose_at(frame):
        pose = rest_pose()
        pose_of(pose, frame)
        depth_layer(pose)
        return pose
    return Clip(name, frames, pose_at, avatar=False, loop=loop)


# ---------------------------------------------------------------------------------------------------------------------
# 14. The wing-five. After the learner finishes something he raises his left wing (the screen's left, away from Today's
# bubble), palm to the learner, and waits; a tap on it is a high-five. With no tap he gives himself one: a clap in front
# of his chest.

# Frames the app copies (view/core/ReactionMoves.kt): the slap of the five, the clap of the five he gives himself.
SLAP_FRAME = 5
CLAP_FRAME = 10

# The raised wing: lifted out and up, swung toward the viewer so its flat faces the learner.
FIVE_LIFT = 140.0
FIVE_SWING = 0.0
FIVE_RAISE = -22.0
FIVE_GROW = 0.1


def five_up_amount(pose, amount):
    """The wing-five's held pose by [amount] (0 rest, 1 the wing up): the wing up, the body leaning away from it."""
    pose.set('wing_L.rz', FIVE_LIFT * amount)
    pose.set('wing_L.ry', FIVE_SWING * amount)
    pose.set('wing_L.y', FIVE_RAISE * amount)
    pose.set('wing_L.sx', 1.0 + FIVE_GROW * amount)
    pose.set('wing_L.sy', 1.0 + FIVE_GROW * amount)
    pose.set('body.rz', -4.0 * amount)
    pose.set('body.ry', -6.0 * amount)
    pose.set('wing_R.rz', -6.0 * amount)


def five_up(pose, frame):
    """The wing goes up (16 frames, 0.27 s): a little dip first, then up with an overshoot; eyes open wide and bright."""
    lift = curve([(0, 0), (4, -0.06), (12, 1.08, ease_out), (16, 1.0)], frame)
    five_up_amount(pose, lift)
    squash(pose, curve([(0, 1), (4, 0.96), (11, 1.03, ease_out), (16, 1)], frame),
           curve([(0, 1), (4, 1.03), (11, 0.99, ease_out), (16, 1)], frame))
    face(pose, OPEN, curve([(0, 0), (10, 0.7, ease_out), (16, 0.6)], frame))
    look(pose, 0.0, -2.0 * smooth(min(1.0, frame / 12.0)))


def five_wait(pose, frame):
    """Waiting for the tap (a 60-frame loop, 1 s): the wing's tip wiggles once, he bobs a little."""
    five_up_amount(pose, 1.0)
    pose.add('wing_L.rz', 5.0 * max(0.0, wave(frame, 60)) * max(0.0, wave(frame, 30)))
    pose.add('root.y', -2.0 * (0.5 - 0.5 * math.cos(2.0 * math.pi * frame / 30.0)))
    face(pose, OPEN, 0.6)
    look(pose, 0.0, -2.0)


def five_slap(pose, frame):
    """The high-five (32 frames, 0.53 s): the wing pushes toward the learner (the slap is at frame 5), he recoils with
    a squash and happy arch eyes, and the wing comes down to rest."""
    push = curve([(0, 0), (5, 1, ease_in), (12, 0.3, ease_out), (20, 0)], frame)
    lift = curve([(0, 1), (8, 1.04), (28, 0, ease_in_out), (32, 0)], frame)
    five_up_amount(pose, lift)
    pose.add('wing_L.rz', 10.0 * push)
    pose.multiply('wing_L.sx', 1.0 + 0.22 * push)
    pose.multiply('wing_L.sy', 1.0 + 0.22 * push)
    squash(pose, curve([(0, 1), (5, 1), (8, 0.9, ease_out), (16, 1.04), (24, 1)], frame),
           curve([(0, 1), (5, 1), (8, 1.06, ease_out), (16, 0.98), (24, 1)], frame))
    pose.add('root.y', curve([(0, 0), (8, 0), (14, -10, ease_out), (22, 0, ease_in)], frame))
    face(pose, HAPPY, curve([(0, 0), (5, 0), (8, 1, ease_out), (26, 1), (32, 0)], frame))
    face_open = curve([(0, 0.6), (5, 0.6), (7, 0)], frame)
    if face_open > 0.0 and frame < 7:
        face(pose, OPEN, face_open)
        look(pose, 0.0, curve([(0, -2), (5, -2), (7, 0)], frame))


def five_self(pose, frame):
    """No tap (40 frames, 0.67 s): he gives himself the five: the raised wing swings down and across and meets his
    other wing in front of his chest (the clap at frame 10), a bounce with happy eyes, both wings down. It starts on
    the waiting pose (five_wait's frame 0)."""
    left = curve([(0, FIVE_LIFT), (10, -58, ease_in), (14, -50), (22, -54), (36, 0, ease_in_out), (40, 0)], frame)
    right = curve([(0, -6), (10, 58, ease_in), (14, 50), (22, 54), (36, 0, ease_in_out), (40, 0)], frame)
    pose.set('wing_L.rz', left)
    pose.set('wing_R.rz', right)
    pose.set('wing_L.y', FIVE_RAISE * curve([(0, 1), (10, 0)], frame))
    grow = 1.0 + FIVE_GROW * curve([(0, 1), (10, 0)], frame)
    pose.set('wing_L.sx', grow)
    pose.set('wing_L.sy', grow)
    pose.set('wing_L.rx', curve([(0, 0), (10, 20), (30, 0)], frame))
    pose.set('wing_R.rx', curve([(0, 0), (10, 20), (30, 0)], frame))
    pose.set('body.rz', curve([(0, -4), (8, 0), (40, 0)], frame))
    pose.set('body.ry', curve([(0, -6), (8, 0), (40, 0)], frame))
    squash(pose, curve([(0, 1), (8, 1), (11, 0.93, ease_out), (18, 1.03), (26, 1)], frame),
           curve([(0, 1), (8, 1), (11, 1.04, ease_out), (18, 0.99), (26, 1)], frame))
    pose.add('root.y', curve([(0, 0), (11, 0), (17, -8, ease_out), (24, 0, ease_in)], frame))
    if frame < 9:
        # From the waiting look (open eyes, a glance up) ...
        face(pose, OPEN, curve([(0, 0.6), (8, 0)], frame))
        look(pose, 0.0, curve([(0, -2), (8, 0)], frame))
    else:
        # ... to happy arches for the clap.
        face(pose, HAPPY, curve([(9, 0), (11, 1, ease_out), (32, 1), (40, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# 16. The confetti toss. He scoops both wings low behind him and flings them up over his head ("ta-da"); the app throws
# the confetti from his wing tips at the release (frame 16) and lets it fall on his card's edge.

TOSS_RELEASE = 16


def toss(pose, frame):
    """The toss (60 frames, 1 s): a crouch with the wings low and back, the fling up with a small hop (the release at
    frame 16), a "ta-da" with happy eyes while he looks up at the confetti, the wings back down."""
    lift = curve([(0, 0), (9, -16, ease_out), (TOSS_RELEASE, 150, ease_in), (21, 142), (40, 140), (56, 0, ease_in_out),
                  (60, 0)], frame)
    back = curve([(0, 0), (9, 30, ease_out), (TOSS_RELEASE, -10), (22, 0)], frame)
    pose.set('wing_L.rz', lift)
    pose.set('wing_R.rz', -lift)
    pose.set('wing_L.rx', back)
    pose.set('wing_R.rx', back)
    squash(pose, curve([(0, 1), (9, 0.9, ease_out), (TOSS_RELEASE, 1.08, ease_in), (24, 1.0), (60, 1)], frame),
           curve([(0, 1), (9, 1.06, ease_out), (TOSS_RELEASE, 0.95, ease_in), (24, 1.0), (60, 1)], frame))
    pose.add('root.y', curve([(0, 0), (12, 0), (19, -16, ease_out), (27, 0, ease_in), (60, 0)], frame))
    pose.set('body.rx', curve([(0, 0), (9, 6), (TOSS_RELEASE, -5), (30, 0)], frame))
    pose.set('comb.rz', curve([(0, 0), (16, 0), (22, 6), (30, -3), (38, 0)], frame))
    pose.set('tail.rz', curve([(0, 0), (16, 0), (22, -6), (30, 3), (38, 0)], frame))
    face(pose, OPEN, curve([(0, 0), (9, 0.6), (TOSS_RELEASE, 0.2)], frame) * (1.0 if frame < TOSS_RELEASE + 1 else 0.0))
    if frame > TOSS_RELEASE:
        face(pose, HAPPY, curve([(TOSS_RELEASE, 0), (20, 1, ease_out), (46, 1), (56, 0)], frame))
    look(pose, 0.0, curve([(0, 0), (TOSS_RELEASE, -6), (40, -6), (52, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# 18. Taking notes. He holds a tiny notepad at his left wing's tip, in front of his belly, and a pencil at his right
# wing's tip; he looks down at the pad. The app draws the pad and the pencil at the tips.

def notes_amount(pose, amount):
    """Holding the notepad by [amount] (0 rest, 1 held): both wings come across in front of his belly (the left one
    holds the pad, the right one the pencil), his head bows a little."""
    pose.set('wing_L.rz', -52.0 * amount)
    pose.set('wing_R.rz', 44.0 * amount)
    pose.set('wing_L.rx', 14.0 * amount)
    pose.set('wing_R.rx', 18.0 * amount)
    pose.set('face.rx', 6.0 * amount)
    pose.set('body.rx', 3.0 * amount)


# His eyes on the pad: level lids half down, looking down (as the sleepy lids, but awake).
ON_THE_PAD = {'lid': 0.34, 'lidTurn': -12, 'low': 0.04, 'lookX': 2, 'lookY': 10}


def notes_down(pose, amount):
    """His eyes on the pad by [amount]."""
    face(pose, ON_THE_PAD, amount)


def notes_start(pose, frame):
    """The notepad comes out (18 frames, 0.3 s)."""
    amount = curve([(0, 0), (14, 1.04, ease_out), (18, 1)], frame)
    notes_amount(pose, amount)
    notes_down(pose, smooth(min(1.0, frame / 14.0)))


def notes_hold(pose, frame):
    """Holding the pad, still (a 120-frame loop): he only breathes."""
    notes_amount(pose, 1.0)
    notes_down(pose, 1.0)
    pose.multiply('body.sy', 1.0 + 0.008 * (0.5 - 0.5 * math.cos(2.0 * math.pi * frame / 120.0)))


def notes_write(pose, frame):
    """Writing (a 40-frame loop, 0.67 s): the pencil wing makes small strokes, his head follows the line a little."""
    notes_amount(pose, 1.0)
    notes_down(pose, 1.0)
    pose.add('wing_R.rz', 5.0 * wave(frame, 20))
    pose.add('wing_R.y', 4.0 * wave(frame, 10))
    pose.add('face.ry', 3.0 * wave(frame, 40))
    look(pose, 2.0 * wave(frame, 40), 0.0)


def notes_end(pose, frame):
    """The notepad goes away (18 frames, 0.3 s), and he looks up at the learner."""
    amount = curve([(0, 1), (18, 0, ease_in_out)], frame)
    notes_amount(pose, amount)
    notes_down(pose, amount)


# ---------------------------------------------------------------------------------------------------------------------
# 19. Welcome back. He waits behind his card, rises until his eyes are just over its edge (the layer lifts him: his
# parts below the edge are hidden), looks one way and the other, hops up onto his perch and waves.

PEEK_FRAMES = 44
PEEK_RISE_FRAMES = 14
HOP_UP_FRAMES = 24
HOP_UP_TAKEOFF = 5
HOP_UP_LANDING = 16


def peek(pose, frame):
    """The peek (44 frames, 0.73 s; the layer raises him over the first 14): wide eyes over the edge, a look to the
    screen's left, then to its right. His wings are hidden (he moves on his own) and his legs tucked."""
    wings_away(pose, 1.0)
    pose.set('shadow.o', 0.0)
    pose.multiply('leg_L.sy', 0.6)
    pose.multiply('leg_R.sy', 0.6)
    face(pose, OPEN, curve([(0, 0.3), (10, 0.8, ease_out), (44, 0.8)], frame))
    side = curve([(0, 0), (14, 0), (20, -12, ease_out), (28, -12), (34, 12, ease_out), (40, 12), (44, 0)], frame)
    look(pose, side, 2.0)
    pose.set('face.rz', curve([(0, 0), (14, 0), (20, 5), (28, 5), (34, -5), (40, -5), (44, 0)], frame))


def hop_up(pose, frame):
    """The hop up onto his perch (24 frames, 0.4 s; the layer carries him up between frames 5 and 16): a push, a stretch
    in the air, a small squash on landing. His wings come back as he lands."""
    crouch = 0.0
    if frame < HOP_UP_TAKEOFF:
        crouch = math.sin(math.pi * frame / float(HOP_UP_TAKEOFF))
    elif frame > HOP_UP_LANDING:
        crouch = math.sin(math.pi * (frame - HOP_UP_LANDING) / float(HOP_UP_FRAMES - HOP_UP_LANDING))
    air = 0.0
    if HOP_UP_TAKEOFF <= frame <= HOP_UP_LANDING:
        air = math.sin(math.pi * (frame - HOP_UP_TAKEOFF) / float(HOP_UP_LANDING - HOP_UP_TAKEOFF))
    squash(pose, 1.0 - 0.1 * crouch + 0.06 * air, 1.0 + 0.06 * crouch - 0.03 * air)
    tuck = curve([(0, 0.4), (HOP_UP_TAKEOFF, 0.4), (10, 0.5), (HOP_UP_LANDING, 0)], frame)
    pose.multiply('leg_L.sy', 1.0 - tuck)
    pose.multiply('leg_R.sy', 1.0 - tuck)
    pose.set('tail.rx', -10.0 * air)
    pose.set('comb.rz', 5.0 * air)
    wings_away(pose, curve([(0, 1), (HOP_UP_LANDING, 1), (24, 0)], frame))
    pose.set('shadow.o', curve([(0, 0), (HOP_UP_LANDING, 0), (20, 1)], frame))
    face(pose, OPEN, curve([(0, 0.8), (16, 0.5), (24, 0.3)], frame))
    look(pose, 0.0, curve([(0, 2), (10, 0)], frame))


def hello(pose, frame):
    """The wave (54 frames, 0.9 s): the left wing up, two waves, down; happy eyes."""
    swing = [(0, 0.0), (10, 140.0, ease_out), (18, 118.0), (26, 146.0), (34, 120.0), (40, 140.0), (54, 0.0, ease_in_out)]
    lift = curve(swing, frame)
    pose.set('wing_L.rz', lift)
    pose.set('wing_L.ry', -0.2 * lift)
    pose.set('wing_L.y', -13.6 * min(1.0, lift / 120.0))
    lean = curve([(0, 0), (10, 1), (40, 1), (54, 0)], frame)
    pose.set('body.rz', -4.0 * lean)
    pose.set('body.ry', 2.4 * lean)
    face(pose, OPEN, curve([(0, 0.3), (8, 0)], frame))
    if frame >= 6:
        face(pose, HAPPY, curve([(6, 0), (12, 1, ease_out), (44, 1), (54, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# 22. Tap reactions. One tap: a giggle. A few quick taps: he spins round twice, then gets dizzy and shakes it off with
# the distractions' shared pieces (clips/critters.py: dizzy and dizzy_shake_off, from its DIZZY_POSE, the rest pose with
# his wings hidden, which the spin ends on).

def giggle(pose, frame):
    """The giggle (30 frames, 0.5 s): a squash, three small wiggles that fade, happy eyes and a blush. His wings stay
    in (a small hug), since he hardly moves from his place."""
    amount = curve([(0, 0), (4, 1, ease_out), (22, 1), (30, 0)], frame)
    squash(pose, curve([(0, 1), (4, 0.94, ease_out), (10, 1.02), (16, 1)], frame),
           curve([(0, 1), (4, 1.04, ease_out), (10, 0.99), (16, 1)], frame))
    pose.set('body.rz', 4.0 * amount * wave(frame, 9) * max(0.0, 1.0 - frame / 30.0) * 1.4)
    pose.set('face.rz', -3.0 * amount * wave(frame, 9, 0.15))
    pose.set('wing_L.rz', -8.0 * amount)
    pose.set('wing_R.rz', 8.0 * amount)
    happy = dict(HAPPY)
    happy['blush'] = 0.9
    face(pose, happy, amount)


SPIN_FRAMES = 34


def spin(pose, frame):
    """The spin (34 frames, 0.57 s): one turn about his middle, wings hidden, eyes squeezed; it ends on the shared
    DIZZY_POSE (rest, wings hidden), where the dizzy starts. One turn with a soft ease: at most 17 degrees a frame, about as fast as the tail chase's spin; two turns in this
    time jumped up to 63 degrees a frame and read as a flicker."""
    turns = curve([(0, 0), (SPIN_FRAMES, 360, smooth)], frame)
    pose.set('root.ry', turns)
    squash(pose, curve([(0, 1), (5, 0.92), (12, 1.04), (SPIN_FRAMES - 6, 1.04), (SPIN_FRAMES, 1)], frame),
           curve([(0, 1), (5, 1.05), (12, 0.98), (SPIN_FRAMES - 6, 0.98), (SPIN_FRAMES, 1)], frame))
    pose.add('root.y', curve([(0, 0), (8, -10, ease_out), (SPIN_FRAMES - 6, -10), (SPIN_FRAMES, 0, ease_in)], frame))
    wings_away(pose, curve([(0, 0), (6, 1), (SPIN_FRAMES, 1)], frame))
    blink(pose, curve([(0, 0), (4, 1), (SPIN_FRAMES - 4, 1), (SPIN_FRAMES, 0)], frame))


# ---------------------------------------------------------------------------------------------------------------------
# The hint "Peek, then lift". When the learner
# stalls he flies off the screen, then peeks out from behind the key he wants pressed: he rises until his eyes are just
# over its top edge (the layer raises him and hides his parts under the edge, as for the welcome's peek), looks down at
# the key and back up at the learner, and waits calmly. On the key's tap he ducks behind it, and hops up onto his perch
# from behind his card (react_hop_up). Every piece keeps his wings hidden (he moves on his own) and his legs tucked;
# the peek's last pose is the wait's first and last, the duck's first, and the hop-up's first.

HINT_PEEK_FRAMES = 44
HINT_WAIT_FRAMES = 120
HINT_DUCK_FRAMES = 15


def behind_an_edge(pose):
    """The pose of every piece behind an edge: wings hidden, legs tucked, no ground shadow (he stands on nothing)."""
    wings_away(pose, 1.0)
    pose.set('shadow.o', 0.0)
    pose.multiply('leg_L.sy', 0.6)
    pose.multiply('leg_R.sy', 0.6)


def hint_peek(pose, frame):
    """The hint's peek (44 frames, 0.73 s; the layer raises him over the first 14, as for the welcome's peek): wide
    eyes over the key's edge, a look down at the key, then up at the learner."""
    behind_an_edge(pose)
    face(pose, OPEN, curve([(0, 0.3), (10, 0.8, ease_out), (44, 0.8)], frame))
    down = curve([(0, 0), (14, 0), (20, 1, ease_out), (28, 1), (35, -0.3, ease_out), (40, -0.3), (44, 0)], frame)
    look(pose, 0.0, 2.0 + 10.0 * down)
    pose.set('face.rx', 6.0 * max(0.0, down))
    pose.add('root.y', curve([(0, 0), (35, 0), (38, -4, ease_out), (44, 0)], frame))


def hint_wait(pose, frame):
    """Waiting calmly over the key (a 120-frame loop, 2 s): two small bobs, and one glance down at the key and back.
    It starts and ends on the peek's last pose."""
    behind_an_edge(pose)
    face(pose, OPEN, 0.8)
    down = curve([(0, 0), (70, 0), (78, 1), (90, 1), (100, 0), (120, 0)], frame)
    look(pose, 0.0, 2.0 + 9.0 * down)
    pose.set('face.rx', 5.0 * down)
    pose.add('root.y', -3.0 * (0.5 - 0.5 * math.cos(2.0 * math.pi * frame / 60.0)))


def hint_duck(pose, frame):
    """The duck (15 frames, 0.25 s; the layer lowers him behind the key over its first 12): the key was tapped, he
    squeezes his eyes happily and ducks; behind the edge his face is the hop-up's first again."""
    behind_an_edge(pose)
    squash(pose, curve([(0, 1), (4, 0.92, ease_out), (12, 1)], frame),
           curve([(0, 1), (4, 1.05, ease_out), (12, 1)], frame))
    # From the waiting look (open eyes) to happy arches and back, mixed so nothing jumps.
    happy = curve([(0, 0), (4, 1, ease_out), (11, 1), (15, 0)], frame)
    waiting = mixed_state(full_state({}), full_state(OPEN), 0.8)
    apply_controls(pose, mixed_state(waiting, full_state(HAPPY), happy))
    look(pose, 0.0, 2.0)


CLIPS = [
    piece('react_five_up', 16, five_up),
    piece('react_five_wait', 60, five_wait, loop=True),
    piece('react_five_slap', 32, five_slap),
    piece('react_five_self', 40, five_self),
    piece('react_toss', 60, toss),
    piece('react_notes_start', 18, notes_start),
    piece('react_notes_hold', 120, notes_hold, loop=True),
    piece('react_notes_write', 40, notes_write, loop=True),
    piece('react_notes_end', 18, notes_end),
    piece('react_peek', PEEK_FRAMES, peek),
    piece('react_hop_up', HOP_UP_FRAMES, hop_up),
    piece('react_hello', 54, hello),
    piece('react_giggle', 30, giggle),
    piece('react_spin', SPIN_FRAMES, spin),
    piece('hint_peek', HINT_PEEK_FRAMES, hint_peek),
    piece('hint_wait', HINT_WAIT_FRAMES, hint_wait, loop=True),
    piece('hint_duck', HINT_DUCK_FRAMES, hint_duck),
]
