"""The face clip writer: one expression -> a small Lottie file of face channels the app plays over any body clip.

What this file does: write_face_clip() takes the face channels of every frame of an expression (a pose of the model's
channels per frame, clips/face.py) and writes, in the Lottie subset the app reads, only what the expression moves:

- for each face part, a layer of the part's name (lid_L, brow_R, cheek_L ...) with its opacity and, for each step of its
  own moves, a group named as in the body clips (lid_L_0; glint_L_0 is the pupil's step, glint_L_1 the glint's own)
  holding that step's move, turn and scale;
- each eye's holder (eye_L, eye_R) and the top bone head_tilt, as null layers;
- face_hold, a null layer whose opacity (0 to 100) is how much of the face the expression takes at each frame;
- face_still, a still null layer whose position's x is the frame shown with Remove animations;
- face_loop, for an expression that holds or loops part of itself, a still null layer whose position is (first frame,
  last frame) of that part.

The values are the same numbers the body clips' layers and groups hold (the same anchors, from the same model), so the
app's sampleClip() gives a pose whose channels move the body clip's parts. A channel the expression does not move is
left out, and the body clip keeps its own motion there.

How it fits: build.py calls write_face_clip() for every clip of clips/face.py FACE_CLIPS.
"""
import json
import math

from engine.lottie_writer import FRAME_RATE, HEAD_TILT_PIVOT, TOLERANCE_PIXELS, animated, rounded, transform

# The face parts the face layer moves (by part name), the eye holders and the reach their keys are kept to.
FACE_PART_NAMES = ('lid', 'lowlid', 'lowlid2', 'pupil', 'glint', 'closed', 'arch', 'brow', 'cheek', 'crease', 'blush')
HOLDERS = ('eye_L', 'eye_R')
REACH = 300.0


def is_still(values):
    """True when every value of the list (numbers, or lists of numbers) is the first one, within a thousandth."""
    first = values[0]
    for value in values:
        if isinstance(value, list):
            for index in range(len(value)):
                if abs(value[index] - first[index]) > 1e-3:
                    return False
        elif abs(value - first) > 1e-3:
            return False
    return True


def keyed(values, tolerance, digits):
    """The Lottie property of [values] (one per frame), or None when they never change."""
    if is_still(values):
        return None
    return animated(values, tolerance, digits)


def face_parts(model):
    """The model's face parts, by name: the parts whose name is a face part of either side (lid_L, cheek_R ...)."""
    parts = []
    for part in model.parts:
        base = part.name[:-2]
        if part.name[-2:] in ('_L', '_R') and base in FACE_PART_NAMES:
            parts.append(part)
    return parts


def write_face_clip(path, name, model, poses, heads, holds, still_frame, loop_frames=None):
    """Writes the face clip [name] to [path]. [poses]: the model's face channels per frame (a Pose each); [heads]:
    (tilt in degrees, bob in canvas pixels) per frame; [holds]: how much of the face it takes per frame (0 to 1);
    [still_frame]: the frame shown with Remove animations; [loop_frames]: (first, last) of the part that holds or loops,
    or None."""
    turn_tolerance = math.degrees(TOLERANCE_PIXELS / REACH)
    scale_tolerance = 100.0 * TOLERANCE_PIXELS / REACH
    frame_count = len(poses)
    out_point = frame_count - 1
    layers = []

    def add(layer):
        layer['ind'] = len(layers) + 1
        layer['ip'] = 0
        layer['op'] = out_point
        layer['st'] = 0
        layers.append(layer)

    # How much of the face the clip takes, its still frame and the part that repeats.
    add({'ty': 3, 'nm': 'face_hold', 'ks': transform(opacity=animated([hold * 100.0 for hold in holds], 0.4, 1))})
    add({'ty': 3, 'nm': 'face_still', 'ks': transform(position={'a': 0, 'k': [still_frame, 0]})})
    if loop_frames is not None:
        add({'ty': 3, 'nm': 'face_loop', 'ks': transform(position={'a': 0, 'k': [loop_frames[0], loop_frames[1]]})})

    # The top bone: the whole bird's tilt (about his feet) and bob.
    tilt = keyed([head[0] for head in heads], turn_tolerance, 2)
    bob = keyed([[HEAD_TILT_PIVOT[0], HEAD_TILT_PIVOT[1] + head[1]] for head in heads], TOLERANCE_PIXELS, 2)
    if tilt is not None or bob is not None:
        add({'ty': 3, 'nm': 'head_tilt', 'ks': transform(
            anchor={'a': 0, 'k': [HEAD_TILT_PIVOT[0], HEAD_TILT_PIVOT[1]]},
            position=bob if bob is not None else {'a': 0, 'k': [HEAD_TILT_PIVOT[0], HEAD_TILT_PIVOT[1]]},
            rotation=tilt)})

    # The eyes' holders (as the body clips write them: their anchor is the eye's middle).
    holder_pivots = {}
    for part in model.parts:
        if part.holder is not None:
            holder_pivots[part.holder[0]] = part.holder[1]
    for holder in HOLDERS:
        pivot = holder_pivots[holder]
        position = keyed([[pivot[0] + pose.get(holder + '.x'), pivot[1] + pose.get(holder + '.y')] for pose in poses],
                         TOLERANCE_PIXELS, 2)
        turn = keyed([pose.get(holder + '.r') for pose in poses], turn_tolerance, 2)
        scale = keyed([[pose.get(holder + '.sx', 1.0) * 100.0, pose.get(holder + '.sy', 1.0) * 100.0]
                       for pose in poses], scale_tolerance, 2)
        if position is None and turn is None and scale is None:
            continue
        add({'ty': 3, 'nm': holder, 'ks': transform(anchor={'a': 0, 'k': [rounded(pivot[0], 2), rounded(pivot[1], 2)]},
                                                     position=position, rotation=turn, scale=scale)})

    # The face parts: opacity, and each step of their own moves as a group named as in the body clips.
    for part in face_parts(model):
        opacity = keyed([part.alpha * pose.get(part.name + '.o', 1.0) * 100.0 for pose in poses], 0.4, 1)
        groups = []
        for step, (channel, pivot) in enumerate(part.local_chain):
            position = keyed([[pivot[0] + pose.get(channel + '.lx'), pivot[1] + pose.get(channel + '.ly')]
                              for pose in poses], TOLERANCE_PIXELS, 2)
            turn = keyed([pose.get(channel + '.lr') for pose in poses], turn_tolerance, 2)
            scale = keyed([[pose.get(channel + '.lsx', 1.0) * 100.0, pose.get(channel + '.lsy', 1.0) * 100.0]
                           for pose in poses], scale_tolerance, 2)
            if position is None and turn is None and scale is None:
                continue
            item = {'ty': 'tr', 'a': {'a': 0, 'k': [rounded(pivot[0], 2), rounded(pivot[1], 2)]}}
            if position is not None:
                item['p'] = position
            if turn is not None:
                item['r'] = turn
            if scale is not None:
                item['s'] = scale
            groups.append({'ty': 'gr', 'nm': '%s_%d' % (part.name, step), 'it': [item]})
        if opacity is None and not groups:
            continue
        layer = {'ty': 4, 'nm': part.name, 'ks': transform(opacity=opacity), 'shapes': groups}
        add(layer)

    document = {'v': '5.7.0', 'fr': FRAME_RATE, 'ip': 0, 'op': out_point, 'w': 1000, 'h': 1000, 'nm': 'face_' + name,
                'ddd': 0, 'layers': layers}
    with open(path, 'w') as handle:
        json.dump(document, handle, separators=(',', ':'))
