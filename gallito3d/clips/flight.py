"""Gallito's playful flights: taking off, flapping, gliding and landing, made on the 3D rig; and his loose feather.

What this file does: four clips that rebuild no designers' clip; each pose starts at rest and this file moves the
bones. They join each other exactly, so the app can play them one after another with no jump:
- flight_takeoff (once): on his card he crouches, springs up and opens his wings; it ends on flap_pose(0).
- flight_flap (a loop): two wing beats (his wings sweep out and up, his body bobs, his legs tuck, his tail and comb
  trail). flap_pose(0), wings up, comes back every beat (16 frames): the flight changes clips only there or at
  GLIDE_FROM.
- flight_glide (a loop): wings held out at the down stroke's middle with a slow sway; it starts and ends on
  flap_pose(GLIDE_FROM), so the flight goes from flapping to gliding and back at that frame of a beat.
- flight_land (once): from flap_pose(0) he lowers his legs, touches down at LAND_TOUCH, squashes, bounces once and
  stands on the rest pose (his ground shadow back), as the stage's clips do.
The clips never carry him across the screen: the app moves him (core FlightMotion.kt). He flies toward the left of
the screen (his tail is on the right); the app mirrors him to fly right. The feather file (gallito_feather.json) holds
the designers' two loose feathers from their mind-blown clip, each stood upright: the app drops them as he flies.

How it fits: build.py lists CLIPS and calls write_feather. gallito-ui-depth's jump and fall join flap_pose(0) too
: when they are built, the app may play them in place of flight_takeoff and flight_land.
PROTOTYPE_CLIPS (the shake) are built only by name; the app does not use them yet.

Directions on this rig (the screen's left and right): wing_L.rz above 0 swings the left wing out and up, wing_R.rz
below 0 swings the right wing out and up; body.rz above 0 leans him toward the left; face.ry above 0 turns his face
toward the left; leg rz below 0 swings a foot toward the right.
"""
import json
import math
import os

from engine.animation import Clip, cycle, smooth
from model.gallito import rest_pose

# One wing beat lasts 16 frames (about four beats a second at 60 frames a second).
BEAT_FRAMES = 16

# The frame of a beat where the flight changes from flapping to gliding and back: the down stroke's middle.
GLIDE_FROM = 2

# The takeoff: his feet leave the card at TAKEOFF_LEAVES (the app moves him from then on); the clip ends in the air.
TAKEOFF_FRAMES = 20
TAKEOFF_LEAVES = 8

# The landing: his feet touch the card at LAND_TOUCH (the app moves him until then); then he settles on the rest pose.
LAND_FRAMES = 28
LAND_TOUCH = 10

# The glide's loop, in frames.
GLIDE_FRAMES = 48

# The designers' clip with the loose feathers, and their two feathers in it (wing blue, light tail blue).
FEATHER_SOURCE = 'gallito_emotion_mindblown.json'
FEATHER_LAYERS = (('feather_wing', 'feather_1_shape'), ('feather_tail', 'feather_2_shape'))
FEATHER_CANVAS = 100.0


def resting_value(channel):
    """A channel's value when the pose does not set it: 1 for a scale or an opacity, else 0."""
    if channel.endswith(('.sx', '.sy', '.sz', '.o')):
        return 1.0
    return 0.0


def blend(first, second, amount):
    """A pose between [first] (amount 0) and [second] (amount 1), channel by channel (a channel one of them does not
    set has its resting value there)."""
    pose = rest_pose()
    channels = set(first.values.keys()) | set(second.values.keys())
    for channel in channels:
        start = first.get(channel, resting_value(channel))
        end = second.get(channel, resting_value(channel))
        pose.set(channel, start + (end - start) * amount)
    return pose


def wing_lift(frame):
    """How high the wings are at [frame], from 0 (down, the end of a down stroke) to 1 (up). The down stroke is a
    little quicker than the up stroke, as a bird's is: the beat's time is skewed before the wave is taken."""
    progress = frame / float(BEAT_FRAMES)
    skewed = progress + 0.12 * math.sin(2.0 * math.pi * progress)
    return 0.5 + 0.5 * math.cos(2.0 * math.pi * skewed)


def tuck_and_lean(pose, lean, face_turn):
    """The flying posture: [lean] degrees forward (toward the left), the face turned [face_turn] degrees toward where
    he flies, the legs pulled up and trailing behind him, and no shadow under him (he is in the air)."""
    pose.set('shadow.o', 0.0)
    pose.set('body.rz', lean)
    pose.set('face.ry', face_turn)
    pose.set('face.rx', -4.0)
    for side in ('L', 'R'):
        pose.set('leg_%s.sy' % side, 0.55)
        pose.set('leg_%s.rz' % side, -16.0)


def flap_pose(frame):
    """The pose of flight_flap at [frame]: two wing beats in a loop of 32 frames. flap_pose(0) is where the takeoff
    ends and the landing starts (gallito-ui-depth's jump and fall join it too)."""
    pose = rest_pose()
    tuck_and_lean(pose, 9.0, 14.0)

    # The wings sweep from just out of his sides (24 degrees) to high above his shoulders (128 degrees). They come a
    # little toward the viewer on the down stroke, so the beat reads in depth.
    lift = wing_lift(frame)
    angle = 24.0 + 104.0 * lift
    toward_viewer = 18.0 * (1.0 - lift)
    pose.set('wing_L.rz', angle)
    pose.set('wing_R.rz', -angle)
    pose.set('wing_L.rx', toward_viewer)
    pose.set('wing_R.rx', toward_viewer)

    # Each down stroke lifts him: the body rises as the wings come down (a quarter beat later), and squashes a little
    # at the top of the stroke.
    rise = cycle(frame, BEAT_FRAMES, 0.25)
    pose.set('root.y', -16.0 * rise)
    pose.set('body.sy', 1.0 + 0.02 * rise)

    # The tail, the comb and the feet trail behind each beat (half a beat late).
    pose.set('tail.rz', 5.0 * cycle(frame, BEAT_FRAMES, 0.5))
    pose.set('comb.rz', -5.0 * cycle(frame, BEAT_FRAMES, 0.55))
    pose.add('leg_L.rz', 5.0 * cycle(frame, BEAT_FRAMES, 0.6))
    pose.add('leg_R.rz', 5.0 * cycle(frame, BEAT_FRAMES, 0.7))
    return pose


def glide_pose(frame):
    """The pose of flight_glide at [frame]: flap_pose(GLIDE_FROM) held, with a slow sway of the wings, the body and the
    tail that is nothing at the loop's start and end (so it joins the flap there)."""
    pose = flap_pose(GLIDE_FROM)
    sway = math.sin(2.0 * math.pi * frame / float(GLIDE_FRAMES))
    pose.add('wing_L.rz', 6.0 * sway)
    pose.add('wing_R.rz', -6.0 * sway)
    pose.add('root.y', -6.0 * sway)
    pose.add('body.rz', -2.0 * sway)
    # The tail sways twice as fast as the wings, so it too is still at the loop's start and end.
    pose.add('tail.rz', 3.0 * math.sin(4.0 * math.pi * frame / float(GLIDE_FRAMES)))
    return pose


def takeoff_pose(frame):
    """The pose of flight_takeoff at [frame]: a crouch on the card, a spring at TAKEOFF_LEAVES, the wings opening, the
    shadow going, until flap_pose(0) at the last frame."""
    # The crouch gathers him before the spring, then lets go as he leaves.
    crouch = 0.0
    if frame <= TAKEOFF_LEAVES:
        crouch = math.sin(math.pi * frame / float(TAKEOFF_LEAVES))
    # In the air he stretches a little, then takes the flying posture.
    stretch = 0.0
    if frame > TAKEOFF_LEAVES:
        stretch = math.sin(math.pi * (frame - TAKEOFF_LEAVES) / float(TAKEOFF_FRAMES - TAKEOFF_LEAVES))
    standing = rest_pose()
    standing.set('body.sy', 1.0 - 0.08 * crouch + 0.05 * stretch)
    standing.set('body.sx', 1.0 + 0.05 * crouch - 0.03 * stretch)
    standing.set('body.y', 8.0 * crouch)
    # From standing to flying: the wings start to open while he crouches and are up when the clip ends.
    opening = smooth(min(1.0, max(0.0, (frame - 3.0) / float(TAKEOFF_FRAMES - 3))))
    return blend(standing, flap_pose(0), opening)


def land_pose(frame):
    """The pose of flight_land at [frame]: from flap_pose(0) his legs come down and his wings fold as he lowers onto
    the card (touching it at LAND_TOUCH), a squash, one small bounce, and the rest pose at the last frame."""
    # Lowering: from flying to standing by the touch.
    lowering = smooth(min(1.0, frame / float(LAND_TOUCH)))
    pose = blend(flap_pose(0), rest_pose(), lowering)
    # The squash after the touch, and one smaller bounce, both gone by the last frame.
    if frame > LAND_TOUCH:
        after = (frame - LAND_TOUCH) / float(LAND_FRAMES - LAND_TOUCH)
        # The first half squashes him (amount above 0), the second half stretches him a little (below 0).
        if after <= 0.5:
            amount = math.sin(math.pi * after * 2.0)
        else:
            amount = -0.35 * math.sin(math.pi * (after - 0.5) * 2.0)
        pose.set('body.sy', pose.get('body.sy', 1.0) - 0.09 * amount)
        pose.set('body.sx', pose.get('body.sx', 1.0) + 0.06 * amount)
        pose.set('body.y', pose.get('body.y') + 9.0 * amount)
        pose.set('comb.rz', pose.get('comb.rz') + 4.0 * amount)
        pose.set('tail.rz', pose.get('tail.rz') - 4.0 * amount)
    return pose


def shake_pose(frame):
    """The pose of flight_shake at [frame] (demonstration only): a fluffing shake of 42 frames that starts and ends at
    rest. The body twists left and right four times, each twist smaller; the face, the comb and the tail follow a
    little late; the wings flick out on every twist. To be rebuilt on gallito-ui-depth's stand loop before the app
    uses it."""
    pose = rest_pose()
    length = 42.0
    progress = frame / length
    # The shake fades out over the clip (and starts from nothing, so the first frame is the rest pose).
    if progress < 0.125:
        strength = math.sin(math.pi * min(1.0, progress * 4.0))
    else:
        strength = (1.0 - progress) / 0.875
    twist = math.sin(2.0 * math.pi * frame / 10.0)
    late = math.sin(2.0 * math.pi * (frame - 2.0) / 10.0)
    pose.set('body.rz', 9.0 * strength * twist)
    pose.set('body.ry', 10.0 * strength * twist)
    pose.set('face.ry', -12.0 * strength * late)
    pose.set('comb.rz', -10.0 * strength * late)
    pose.set('tail.rz', 8.0 * strength * late)
    flick = 22.0 * strength * abs(twist)
    pose.set('wing_L.rz', flick)
    pose.set('wing_R.rz', -flick)
    # The gathering squash: in the first eight frames, then back.
    if frame < 8:
        squash = math.sin(math.pi * frame / 8.0)
        pose.set('body.sy', 1.0 - 0.05 * squash)
        pose.set('body.sx', 1.0 + 0.04 * squash)
    return pose


CLIPS = [
    Clip('flight_takeoff', TAKEOFF_FRAMES, takeoff_pose),
    Clip('flight_flap', 2 * BEAT_FRAMES, flap_pose, loop=True),
    Clip('flight_glide', GLIDE_FRAMES, glide_pose, loop=True),
    Clip('flight_land', LAND_FRAMES, land_pose),
]

# Demonstration clips only (built by name).
PROTOTYPE_CLIPS = [
    Clip('flight_shake', 42, shake_pose, avatar=True),
]


# ---------------------------------------------------------------------------------------------------------------------
# The feather file.

def turned(point, center, angle):
    """[point] (x, y) turned by [angle] radians about [center]."""
    dx = point[0] - center[0]
    dy = point[1] - center[1]
    cosine = math.cos(angle)
    sine = math.sin(angle)
    return [center[0] + dx * cosine - dy * sine, center[1] + dx * sine + dy * cosine]


def upright_feather(path):
    """The designers' feather [path] (Lottie i, o, v of two points) stood upright in the feather canvas: its two
    points (its tip and its quill) one above the other, its middle at the canvas's middle. Gives back i, o and v."""
    first = path['v'][0]
    second = path['v'][1]
    center = [(first[0] + second[0]) / 2.0, (first[1] + second[1]) / 2.0]
    # The turn that makes the line from the first point to the second point straight down.
    angle = math.pi / 2.0 - math.atan2(second[1] - first[1], second[0] - first[0])
    shift = [FEATHER_CANVAS / 2.0 - center[0], FEATHER_CANVAS / 2.0 - center[1]]
    points = []
    for point in path['v']:
        moved = turned(point, center, angle)
        points.append([round(moved[0] + shift[0], 2), round(moved[1] + shift[1], 2)])
    # The handles are offsets from their point: they turn about nothing.
    ins = []
    outs = []
    for handle in path['i']:
        moved = turned(handle, [0.0, 0.0], angle)
        ins.append([round(moved[0], 2), round(moved[1], 2)])
    for handle in path['o']:
        moved = turned(handle, [0.0, 0.0], angle)
        outs.append([round(moved[0], 2), round(moved[1], 2)])
    return ins, outs, points


def find_layer(layers, name):
    """The layer named [name] in [layers], or None."""
    for layer in layers:
        if layer.get('nm') == name:
            return layer
    return None


def write_feather(path, designers_folder):
    """Writes the feather file [path]: one shape layer per loose feather of the designers' mind-blown clip (read from
    [designers_folder]), named feather_wing and feather_tail, upright in a 100 x 100 canvas, in their colors."""
    source = json.load(open(os.path.join(designers_folder, FEATHER_SOURCE)))
    layers = []
    index = 1
    for name, source_name in FEATHER_LAYERS:
        layer = find_layer(source['layers'], source_name)
        group = layer['shapes'][0]['it']
        shape = None
        color = None
        for item in group:
            if item['ty'] == 'sh':
                shape = item['ks']['k']
            if item['ty'] == 'fl':
                color = item['c']['k']
        ins, outs, points = upright_feather(shape)
        identity = {'a': {'a': 0, 'k': [0, 0]}, 'p': {'a': 0, 'k': [0, 0]}, 's': {'a': 0, 'k': [100, 100]},
                    'r': {'a': 0, 'k': 0}, 'o': {'a': 0, 'k': 100}}
        layers.append({
            'ddd': 0, 'ind': index, 'ty': 4, 'nm': name, 'sr': 1, 'ks': identity, 'ao': 0, 'ip': 0, 'op': 1,
            'st': 0, 'bm': 0,
            'shapes': [{'ty': 'gr', 'nm': name + '_0', 'it': [
                {'ty': 'sh', 'ks': {'a': 0, 'k': {'i': ins, 'o': outs, 'v': points, 'c': True}}},
                {'ty': 'fl', 'c': {'a': 0, 'k': color}, 'o': {'a': 0, 'k': 100}, 'r': 1},
                {'ty': 'tr', 'p': {'a': 0, 'k': [0, 0]}, 'a': {'a': 0, 'k': [0, 0]}, 's': {'a': 0, 'k': [100, 100]},
                 'r': {'a': 0, 'k': 0}, 'o': {'a': 0, 'k': 100}},
            ]}],
        })
        index = index + 1
    comp = {'v': '5.7.0', 'fr': 60, 'ip': 0, 'op': 1, 'w': int(FEATHER_CANVAS), 'h': int(FEATHER_CANVAS),
            'nm': 'feather', 'ddd': 0, 'assets': [], 'layers': layers}
    with open(path, 'w') as out:
        json.dump(comp, out, separators=(',', ':'))
