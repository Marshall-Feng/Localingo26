"""Gallito's own motions on the Living stage: walking, looking, pecking, preening, dozing and waking.

What this file does: it makes new clips that no designers' file has, as poses of the 3D rig over time. Each motion
is a table of keyed channels (a channel such as "root.ry", the whole bird's turn, and its keys: frame and value),
eased between keys, plus a few repeating waves for the walk. Every clip that is not a loop starts and ends on the
rest pose, so the app can play them one after another and after his idle without a jump. The walk loop starts and
ends on the same walking pose; the app moves him along the stage at the speed the walk gives (WALK_SPEED), so a foot
on the ground stays where it is. The choices: he walks like a chicken (the waddle), dozes by
tucking into a round ball with his eyes fully shut, and keeps the look, peck and preen as shown; his wings are hidden
in every move ("Not just walking, but when moving"), and show only when he stands, waves, preens or flies. The tempo
is quick: a brisk trot of 5 steps a second, and a
shorter look, peck, preen, doze and wake; the hop keeps its length, timed to the cards' change.

Channel directions (the rig's): root.ry and body.ry above 0 turn him to the viewer's left; body.rz above 0 leans him
to the viewer's left; body.rx above 0 bows his top toward the viewer; wing_L.rz above 0 and wing_R.rz below 0 lift
the wings out (below 0 and above 0 fold them in); a pupil's lx below 0 looks to the viewer's left, its ly below 0
looks up.

How it fits: build.py lists these clips (stage_*) with the others and writes them to res/raw; the app's Gallito
on the stage (view/core/StageGallito.kt) plays them, with the walk's speed and the hop's frames copied there.
"""
import math

from engine.animation import Clip, Curve, ease_in, ease_in_out, ease_out, smooth
from model.gallito import rest_pose

# The designers' closed eye in their full-body clips (cheer, clap, joy tears): the upper lid drops all the way down,
# untilted, and their closed line shows. The lid meets the eye's lower lid (which covers its bottom) half way down, so
# the closed line shows from there. (The avatar clips meet it with a second lower lid that these clips lack.)
LID_DROP = 102.0
EYE_SQUASH = 0.03
SHUT_FROM = 0.5

# How far he turns toward the side he walks to, in degrees (0 faces the viewer).
WALK_TURN = 32.0

# Where his tail's bone and his body's middle are across the canvas (the model's tail pivot and body middle).
TAIL_X = 644.0
BODY_MIDDLE_X = 500.0


def keyed(pose, frame, table):
    """Sets the channels of [table] (channel name -> keys for Curve) at [frame] on [pose]."""
    for channel, keys in table.items():
        pose.set(channel, Curve(keys).at(frame))


def lids(pose, amount):
    """Closes both eyes by [amount] (0 open, 1 shut, as the designers close them). From SHUT_FROM on the eyes are
    shut: the lids go all the way down, so no white shows at the corners, and the closed line shows."""
    shut = 0.0
    if amount >= SHUT_FROM:
        shut = 1.0
        amount = 1.0
    pose.set('lid_L.ly', LID_DROP * amount)
    pose.set('lid_R.ly', LID_DROP * amount)
    pose.set('eye_L.sy', 1.0 - EYE_SQUASH * amount)
    pose.set('eye_R.sy', 1.0 - EYE_SQUASH * amount)
    pose.set('closed_L.o', shut)
    pose.set('closed_R.o', shut)


def look(pose, x, y):
    """Both pupils look [x] pixels sideways (below 0: the viewer's left) and [y] up or down (below 0: up)."""
    pose.set('pupil_L.lx', x)
    pose.set('pupil_R.lx', x)
    pose.set('pupil_L.ly', y)
    pose.set('pupil_R.ly', y)


def blink_at(frame, start):
    """How shut the eyes are for a quick blink that starts at [start]: shut 3 frames in, open 8 frames later."""
    if frame < start or frame > start + 11:
        return 0.0
    if frame < start + 3:
        return (frame - start) / 3.0
    if frame < start + 5:
        return 1.0
    return 1.0 - (frame - start - 5) / 6.0


def blend_into(pose, target, amount):
    """Moves every channel of [pose] toward the same channel of [target] by [amount] (0 stays, 1 becomes target)."""
    for channel, value in target.values.items():
        start = pose.get(channel, resting_value(channel))
        pose.set(channel, start + (value - start) * amount)


def resting_value(channel):
    """A channel's value when nothing sets it: 1 for a scale or an opacity, else 0."""
    if channel.endswith(('.sx', '.sy', '.sz', '.o')):
        return 1.0
    return 0.0


# His wings are hidden while he moves, like a chicken's that vanish into its feathers: they fold in, shrink toward
# the shoulder and fade out.
WINGS_AWAY_TURN = -10.0   # how far they fold in, in degrees
WINGS_AWAY_SIZE = 0.6     # how small they shrink


def wings_away(pose, amount, sides=('L', 'R')):
    """Hides the wings of [sides] ('L', 'R' or both) by [amount] (0 shown as the pose has them, 1 hidden). Other
    clips import it (gallito-bug brings out only the near wing for a pat on the belly)."""
    for side, sign in (('L', 1.0), ('R', -1.0)):
        if side not in sides:
            continue
        turn = pose.get('wing_%s.rz' % side)
        pose.set('wing_%s.rz' % side, turn + (sign * WINGS_AWAY_TURN - turn) * amount)
        pose.set('wing_%s.sx' % side, 1.0 - (1.0 - WINGS_AWAY_SIZE) * amount)
        pose.set('wing_%s.sy' % side, 1.0 - (1.0 - WINGS_AWAY_SIZE) * amount)
        pose.set('wing_%s.o' % side, 1.0 - amount)


def wings_away_during(frame, frames, fade=12):
    """How hidden the wings are at [frame] of a one-shot [frames] long: they go away in its first [fade] frames and
    come back in its last [fade], so it starts and ends at rest."""
    return Curve([(0, 0.0), (fade, 1.0), (frames - fade, 1.0), (frames, 0.0)]).at(frame)


# The walk: like a chicken, short rocking steps with his wings hidden and a little nod on each step. A loop is two
# steps. A foot on the ground
# slides back under him at a steady speed while the app moves him forward at that speed, so the foot stays put; the
# other foot swings forward, lifted.

WALK_PERIOD = 24        # frames for two steps
WALK_STRIDE = 56.0      # how far a foot travels back and forth, in depth (canvas pixels)
WALK_LIFT = 10.0        # how high a swinging foot rises
WALK_ROCK = 4.0         # how far he leans over the foot on the ground, in degrees
WALK_BOB = 2.5          # how far he rises over it
WALK_LEAN = 5.0         # his forward tilt, in degrees
WALK_NOD = 3.0          # the chicken's nod on each footfall, in degrees

# How fast the walk moves him across the screen, in canvas pixels per second at 60 frames a second: one stride per
# step (half a loop), seen from the side he turned to.
WALK_SPEED = WALK_STRIDE / (WALK_PERIOD / 2.0) * math.sin(math.radians(WALK_TURN)) * 60.0


def tail_behind(pose, amount):
    """Moves his tail to his other side by [amount] (0 to 1). The designers drew it on his right for the front
    view; when he turns to the viewer's right it must be behind him, on his left, mirrored. Half way it is hidden
    behind his body."""
    pose.set('tail.x', -2.0 * (TAIL_X - BODY_MIDDLE_X) * amount)
    pose.set('tail.sx', 1.0 - 2.0 * amount)


def leg_place(phase):
    """Where a foot is in its step at [phase] (0 to 1, one step on the ground then one in the air): its place from
    front (-1) to back (1), and how high it is lifted (0 to 1)."""
    if phase < 0.5:
        # On the ground: it slides back at a steady speed.
        return -1.0 + 4.0 * phase, 0.0
    # In the air: it swings forward, lifted most in the middle.
    swing = (phase - 0.5) / 0.5
    return 1.0 - 2.0 * smooth(swing), math.sin(math.pi * swing)


def walk_pose(frame, facing):
    """The walking pose at [frame] of the loop, turned to [facing] (1: the viewer's left, -1: right)."""
    pose = rest_pose()
    phase = (frame % WALK_PERIOD) / float(WALK_PERIOD)
    pose.set('root.ry', WALK_TURN * facing)
    look(pose, -5.0 * facing, 0.0)
    if facing < 0:
        tail_behind(pose, 1.0)
    # Each leg: forward is toward the viewer in the bird's own space (below 0 in z).
    for side, offset in (('L', 0.0), ('R', 0.5)):
        place, lifted = leg_place((phase + offset) % 1.0)
        pose.set('leg_%s.z' % side, 0.5 * WALK_STRIDE * place)
        pose.set('leg_%s.y' % side, -WALK_LIFT * lifted)
        pose.set('leg_%s.rx' % side, 6.0 * place)
    # He leans over the foot on the ground and rises over it, nods as each foot lands, keeps his head level; his
    # wings are hidden (the turns fold them away and back) and the tail sways against him.
    wave = math.sin(2.0 * math.pi * phase)
    nod = 0.5 + 0.5 * math.cos(4.0 * math.pi * phase)
    pose.set('body.rz', WALK_ROCK * wave)
    pose.set('body.y', -WALK_BOB * abs(wave))
    pose.set('body.rx', WALK_LEAN + WALK_NOD * nod)
    pose.set('face.rz', -0.5 * WALK_ROCK * wave)
    wings_away(pose, 1.0)
    pose.set('tail.rz', -0.8 * WALK_ROCK * wave)
    pose.set('comb.rz', 3.0 * math.sin(2.0 * math.pi * phase - 0.6))
    return pose


def walk_clip(facing):
    """The walk loop, facing the viewer's left (1) or right (-1)."""
    side = 'left'
    if facing < 0:
        side = 'right'

    def pose_at(frame):
        return walk_pose(frame, facing)

    return Clip('stage_walk_%s' % side, WALK_PERIOD, pose_at, loop=True)


# The turn into and out of the walk, in frames.
TURN_FRAMES = 8


def turn_clip(facing, into_walk):
    """A short turn (TURN_FRAMES) between the rest pose and the walking pose toward [facing]: into the walk when
    [into_walk], else back from it to rest. His wings fold away (shrinking and fading) as he turns in, and come back
    as he turns out."""
    side = 'left'
    if facing < 0:
        side = 'right'
    name = 'stage_walk_%s_out' % side
    if into_walk:
        name = 'stage_walk_%s_in' % side
    frames = TURN_FRAMES
    walking = walk_pose(0, facing)

    def pose_at(frame):
        progress = smooth(frame / float(frames))
        if not into_walk:
            progress = 1.0 - progress
        pose = rest_pose()
        blend_into(pose, walking, progress)
        # A little hop as he turns, so the feet do not slide round.
        pose.set('root.y', -6.0 * math.sin(math.pi * progress))
        if facing < 0:
            tail_behind(pose, progress)
        return pose

    return Clip(name, frames, pose_at)


# Looking toward a tap: he turns his body and eyes, tilts his head with interest, and comes back.

# The look's length in frames.
LOOK_FRAMES = 56


def look_clip(facing):
    """A look toward the viewer's left (facing 1) or right (-1): LOOK_FRAMES long, rest at both ends."""
    table = {
        'body.ry': [(0, 0.0), (8, 18.0 * facing, ease_out), (36, 16.0 * facing), (50, 0.0), (56, 0.0)],
        'body.rz': [(0, 0.0), (9, 3.0 * facing), (18, 7.0 * facing), (36, 6.0 * facing), (50, 0.0), (56, 0.0)],
        'body.rx': [(0, 0.0), (9, -2.0), (36, -2.0), (50, 0.0), (56, 0.0)],
        'comb.rz': [(0, 0.0), (10, -4.0 * facing), (18, 2.0 * facing), (36, 1.0 * facing), (52, 0.0), (56, 0.0)],
    }
    side = 'left'
    if facing < 0:
        side = 'right'

    def pose_at(frame):
        pose = rest_pose()
        keyed(pose, frame, table)
        sideways = Curve([(0, 0.0), (6, -8.0 * facing, ease_out), (38, -8.0 * facing), (48, 0.0),
                          (56, 0.0)]).at(frame)
        upward = Curve([(0, 0.0), (7, -2.0), (38, -2.0), (48, 0.0), (56, 0.0)]).at(frame)
        look(pose, sideways, upward)
        lids(pose, blink_at(frame, 22))
        wings_away(pose, wings_away_during(frame, LOOK_FRAMES, 8))
        return pose

    return Clip('stage_look_%s' % side, LOOK_FRAMES, pose_at)


# The peck: he turns a little, looks down at the edge he stands on, pecks at it three times with quick nods and
# stands up. (A deep bow does not read on his round body: it hides his comb and face.)

# The peck's length in frames, and where each of its three pecks starts.
PECK_FRAMES = 72
PECK_STARTS = (18, 28, 38)


def peck_pose(frame):
    """The peck at [frame] (PECK_FRAMES, rest at both ends)."""
    pose = rest_pose()
    nods = [(0, 0.0), (5, -3.0), (14, 10.0, ease_in_out)]
    for start in PECK_STARTS:
        nods.append((start, 10.0))
        nods.append((start + 3, 22.0, ease_in))
        nods.append((start + 9, 10.0, ease_out))
    nods += [(56, 0.0, ease_in_out), (PECK_FRAMES, 0.0)]
    table = {
        'root.ry': [(0, 0.0), (10, 24.0), (56, 24.0), (66, 0.0), (PECK_FRAMES, 0.0)],
        'body.rx': nods,
        'body.y': [(0, 0.0), (14, 5.0), (46, 5.0), (56, 0.0), (PECK_FRAMES, 0.0)],
        'tail.rx': [(0, 0.0), (14, -10.0), (46, -10.0), (58, 0.0), (PECK_FRAMES, 0.0)],
        'comb.rz': [(0, 0.0), (16, 4.0), (28, -3.0), (40, 4.0), (58, 0.0), (PECK_FRAMES, 0.0)],
    }
    keyed(pose, frame, table)
    # The beak opens a little as it meets the edge.
    opening = 0.0
    for start in PECK_STARTS:
        if start + 1 <= frame <= start + 6:
            opening = math.sin(math.pi * (frame - start - 1) / 5.0)
    pose.set('jaw.y', 6.0 * opening)
    look(pose, Curve([(0, 0.0), (10, -5.0), (56, -5.0), (66, 0.0)]).at(frame),
         Curve([(0, 0.0), (12, 8.0), (48, 8.0), (58, 0.0)]).at(frame))
    lids(pose, blink_at(frame, 58))
    wings_away(pose, wings_away_during(frame, PECK_FRAMES, 10))
    return pose


# The preen: he turns to his right wing, lifts it a little, nuzzles under it with his eyes half shut, then fluffs
# himself up with a shake.

# How shut his eyes are while he preens: a third, as the team saw and approved it.
PREEN_EYES = 0.33


# The preen's length in frames.
PREEN_FRAMES = 104


def preen_pose(frame):
    """The preen at [frame] (PREEN_FRAMES, rest at both ends)."""
    pose = rest_pose()
    nuzzle = [(0, 0.0), (12, -26.0, ease_in_out)]
    for start in (18, 28, 38):
        nuzzle.append((start, -26.0))
        nuzzle.append((start + 5, -21.0))
    nuzzle += [(48, -26.0), (62, 0.0, ease_in_out), (PREEN_FRAMES, 0.0)]
    table = {
        'body.ry': nuzzle,
        'body.rz': [(0, 0.0), (12, -9.0), (50, -9.0), (62, 0.0), (PREEN_FRAMES, 0.0)],
        'body.rx': [(0, 0.0), (12, 10.0), (50, 10.0), (62, 0.0), (PREEN_FRAMES, 0.0)],
        'wing_R.rz': [(0, 0.0), (11, -26.0), (50, -26.0), (62, 0.0), (PREEN_FRAMES, 0.0)],
        'wing_R.ry': [(0, 0.0), (11, 18.0), (50, 18.0), (62, 0.0), (PREEN_FRAMES, 0.0)],
        'comb.rz': [(0, 0.0), (13, -5.0), (50, -4.0), (62, 0.0), (PREEN_FRAMES, 0.0)],
    }
    keyed(pose, frame, table)
    closed = Curve([(0, 0.0), (12, PREEN_EYES), (50, PREEN_EYES), (60, 0.0), (PREEN_FRAMES, 0.0)]).at(frame)
    lids(pose, closed)
    look(pose, Curve([(0, 0.0), (10, 6.0), (52, 6.0), (60, 0.0)]).at(frame),
         Curve([(0, 0.0), (10, 4.0), (52, 4.0), (60, 0.0)]).at(frame))
    # The fluff: a quick shake that puffs him up and settles (frames 66 to 96).
    if 66 <= frame <= 96:
        shake = (frame - 66) / 30.0
        fade = math.sin(math.pi * shake)
        wobble = math.sin(2.0 * math.pi * 3.0 * shake)
        pose.set('body.sx', 1.0 + 0.05 * fade)
        pose.set('body.sy', 1.0 + 0.03 * fade)
        pose.set('body.rz', 4.0 * fade * wobble)
        pose.set('comb.rz', 8.0 * fade * wobble)
        pose.set('tail.rz', -6.0 * fade * wobble)
        pose.set('wing_L.rz', 12.0 * fade)
        pose.set('wing_R.rz', -12.0 * fade)
        lids(pose, 0.4 * fade)
    return pose


# Dozing: he tucks into a round ball over his feet with his wings hidden and his eyes fully shut, sleeps breathing
# slowly, and wakes with a wave (his wings come back for the stretch and the wave).

SLEEP_BOW = 5.0         # how far he bows, in degrees
SLEEP_SINK = 26.0       # how far he sinks over his legs, in pixels
SLEEP_SQUASH = 0.08     # how much rounder he gets


def asleep(pose, breath):
    """The sleeping pose, [breath] from -1 to 1 (breathing in and out)."""
    pose.set('body.rx', SLEEP_BOW + 0.6 * breath)
    pose.set('body.y', SLEEP_SINK + 1.0 * breath)
    pose.set('body.sy', 1.0 - SLEEP_SQUASH + 0.012 * breath)
    pose.set('body.sx', 1.0 + 0.5 * SLEEP_SQUASH - 0.006 * breath)
    wings_away(pose, 1.0)
    pose.set('comb.rz', -3.0 + 1.0 * breath)
    pose.set('tail.rx', 4.0)
    lids(pose, 1.0)


# The doze off's and the wake's lengths in frames.
DOZE_FRAMES = 96
WAKE_FRAMES = 100


def doze_off_pose(frame):
    """Falling asleep at [frame] (DOZE_FRAMES, rest to asleep): heavy eyes, a nod and a jerk awake, then asleep."""
    pose = rest_pose()
    # How far into sleep he is (0 awake, 1 asleep), with a jerk awake after the first nod.
    sleepy = Curve([(0, 0.0), (32, 0.55, ease_in), (40, 0.2, ease_out), (78, 1.0, ease_in_out),
                    (DOZE_FRAMES, 1.0)]).at(frame)
    sleeping = rest_pose()
    asleep(sleeping, 0.0)
    blend_into(pose, sleeping, sleepy)
    # The eyes: heavy, open again at the jerk, then shut for good.
    heavy = Curve([(0, 0.0), (28, 0.42, ease_in), (36, 0.0, ease_out), (66, 0.44), (74, 1.0), (DOZE_FRAMES, 1.0)])
    lids(pose, heavy.at(frame))
    # The wings go away early and stay hidden through the jerk.
    wings_away(pose, Curve([(0, 0.0), (18, 1.0), (DOZE_FRAMES, 1.0)]).at(frame))
    return pose


def sleep_pose(frame):
    """Asleep at [frame] of a 240-frame loop, breathing slowly."""
    pose = rest_pose()
    asleep(pose, math.sin(2.0 * math.pi * frame / 240.0))
    return pose


def wake_pose(frame):
    """Waking with a wave at [frame] (WAKE_FRAMES, asleep to rest): the eyes open, he stretches up, waves with his
    left wing as the designers' wave does, and stands at rest."""
    pose = rest_pose()
    # From the sleeping pose to standing, with a stretch on the way up.
    awake = Curve([(0, 0.0), (4, 0.0), (22, 1.0, ease_out), (WAKE_FRAMES, 1.0)]).at(frame)
    sleeping = rest_pose()
    asleep(sleeping, 0.0)
    blend_into(pose, sleeping, 1.0 - awake)
    stretch = Curve([(0, 0.0), (12, 0.0), (20, 1.0, ease_out), (28, 0.0, ease_in_out), (WAKE_FRAMES, 0.0)]).at(frame)
    pose.set('body.sy', pose.get('body.sy', 1.0) + 0.06 * stretch)
    pose.set('body.sx', pose.get('body.sx', 1.0) - 0.03 * stretch)
    pose.set('wing_R.rz', pose.get('wing_R.rz') - 34.0 * stretch)
    # The wave (the designers' wave: the wing swings toward the viewer as it rises, and lifts a little).
    wave = [(0, 0.0), (24, 0.0), (36, 140.0, ease_out)]
    for start in (36, 52):
        wave.append((start + 8, 120.0))
        wave.append((start + 16, 148.0))
    wave += [(84, 0.0, ease_in_out), (WAKE_FRAMES, 0.0)]
    lift = Curve(wave).at(frame)
    pose.set('wing_L.rz', pose.get('wing_L.rz') + lift)
    pose.set('wing_L.ry', -0.2 * lift)
    pose.set('wing_L.y', -13.6 * min(1.0, lift / 120.0))
    lean = Curve([(0, 0.0), (26, 0.0), (36, 1.0), (72, 1.0), (88, 0.0), (WAKE_FRAMES, 0.0)]).at(frame)
    pose.set('body.rz', pose.get('body.rz') - 4.0 * lean)
    pose.set('body.ry', pose.get('body.ry') + 2.4 * lean)
    # The eyes: shut, a slow open, a blink, then a happy look at the viewer.
    opening = Curve([(0, 1.0), (5, 1.0), (16, 0.0, ease_out), (WAKE_FRAMES, 0.0)]).at(frame)
    lids(pose, max(opening, blink_at(frame, 20)))
    return pose


# The hop: how he goes from one card's perch to the next when the screen changes (a short change; a long flight
# comes from gallito-flight). The clip only gives his body's crouch, stretch and landing, with his wings hidden; the
# app carries him along the arc between the two perches during the frames in the air (HOP_TAKEOFF to HOP_LANDING).
HOP_FRAMES = 26
HOP_TAKEOFF = 6
HOP_LANDING = 20


def hop_pose(frame):
    """The hop at [frame] (26 frames, rest at both ends): crouch, stretch in the air with the feet tucked, land."""
    pose = rest_pose()
    crouch = 0.0
    if frame < HOP_TAKEOFF:
        crouch = math.sin(math.pi * frame / float(HOP_TAKEOFF))
    elif frame > HOP_LANDING:
        crouch = math.sin(math.pi * (frame - HOP_LANDING) / float(HOP_FRAMES - HOP_LANDING))
    air = 0.0
    if HOP_TAKEOFF <= frame <= HOP_LANDING:
        air = math.sin(math.pi * (frame - HOP_TAKEOFF) / float(HOP_LANDING - HOP_TAKEOFF))
    pose.set('body.sy', 1.0 - 0.08 * crouch + 0.04 * air)
    pose.set('body.sx', 1.0 + 0.05 * crouch - 0.02 * air)
    pose.set('body.y', 7.0 * crouch)
    for side in ('L', 'R'):
        pose.set('leg_%s.y' % side, -8.0 * air)
    pose.set('tail.rx', -10.0 * air)
    pose.set('comb.rz', 5.0 * air)
    wings_away(pose, Curve([(0, 0.0), (5, 1.0), (HOP_FRAMES - 4, 1.0), (HOP_FRAMES, 0.0)]).at(frame))
    return pose


CLIPS = [
    walk_clip(1.0),
    walk_clip(-1.0),
    turn_clip(1.0, True),
    turn_clip(1.0, False),
    turn_clip(-1.0, True),
    turn_clip(-1.0, False),
    look_clip(1.0),
    look_clip(-1.0),
    Clip('stage_peck', PECK_FRAMES, peck_pose),
    Clip('stage_preen', PREEN_FRAMES, preen_pose),
    Clip('stage_doze_off', DOZE_FRAMES, doze_off_pose),
    Clip('stage_sleep', 240, sleep_pose, loop=True),
    Clip('stage_wake', WAKE_FRAMES, wake_pose),
    Clip('stage_hop', HOP_FRAMES, hop_pose),
]
