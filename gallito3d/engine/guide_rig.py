"""The guide's rig: the designers' full-body rest file, with Gallito's attach points added.

What this file does: the guide (Gallito flying to a button, view/core/GallitoLayer.kt) moves the designers' named
bones with its poses, so it plays the designers' own full-body file rather than a rebuilt clip. write_guide_rig() copies
that file and adds the same attach points as the clips (null layers named attach_<name>), each hung on the designers'
bone that carries that place, so they follow the guide's poses too (a wing's tip follows the wing's reach).

How it fits: build.py writes it to res/raw/gallito_guide_rig.json with every full build.
"""
import json
import os

from engine.designers import RAW, DesignersClip
from engine.geometry import affine_inverse

# The designers' file the guide plays, and the designers' bone that carries each attach point.
GUIDE_SOURCE = 'emotion_happy_start'
GUIDE_BONES = {
    'beak': 'beak_up_move',
    'wing_L_tip': 'wingL_front_rot',
    'wing_R_tip': 'wingR_scale',
    'foot_L': 'leg_L_rot',
    'foot_R': 'leg_R_rot',
}


def write_guide_rig(path, model):
    """Writes the guide's rig to [path]: the designers' rest file plus the attach points of [model]."""
    with open(os.path.join(RAW, 'gallito_%s.json' % GUIDE_SOURCE)) as handle:
        data = json.load(handle)
    rest = DesignersClip(GUIDE_SOURCE)
    layers = data['layers']
    next_index = max(layer['ind'] for layer in layers) + 1
    for name in sorted(GUIDE_BONES):
        bone_layer = rest.layers[GUIDE_BONES[name]]
        # The attach point in the bone's own space: its rest place on the canvas carried back by the bone's matrix.
        point = model.attach_points[name][1]
        back = affine_inverse(rest.world(GUIDE_BONES[name], 0.0)[0])
        local_x = back[0] * point[0] + back[1] * point[1] + back[4]
        local_y = back[2] * point[0] + back[3] * point[1] + back[5]
        layers.append({
            'ty': 3, 'nm': 'attach_' + name, 'ind': next_index, 'parent': bone_layer['ind'],
            'ip': bone_layer['ip'], 'op': bone_layer['op'], 'st': 0,
            'ks': {'a': {'a': 0, 'k': [0, 0]}, 'p': {'a': 0, 'k': [round(local_x, 2), round(local_y, 2)]},
                   's': {'a': 0, 'k': [100, 100]}, 'r': {'a': 0, 'k': 0}, 'o': {'a': 0, 'k': 100}},
        })
        next_index += 1
    with open(path, 'w') as handle:
        json.dump(data, handle, separators=(',', ':'))
