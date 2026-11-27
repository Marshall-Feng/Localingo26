"""A demonstration clip (never in the app): Gallito turns on the spot to show the 3D rig.

What this file does: the body turns left and right, the head turns further and nods, the wings swing toward the
viewer, the tail sways in depth, all on the rest pose at the start and the end (6 seconds, a loop).

How it fits: build.py builds it only when asked by name (python3 gallito3d/build.py --out <folder> demo_turn).
"""
from engine.animation import Clip, cycle
from model.gallito import rest_pose


def turn_pose(frame):
    pose = rest_pose()
    sweep = cycle(frame, 360, 0.0)
    pose.set('body.ry', 32.0 * sweep)
    pose.set('face.ry', 14.0 * cycle(frame, 360, 0.08))
    pose.set('face.rx', 6.0 * cycle(frame, 180, 0.25) * 0.5 + 3.0)
    pose.set('body.rz', -2.0 * sweep)
    pose.set('root.x', -6.0 * sweep)
    swing = cycle(frame, 180, 0.0)
    pose.set('wing_L.rx', 35.0 * max(0.0, swing))
    pose.set('wing_R.rx', 35.0 * max(0.0, -swing))
    pose.set('wing_L.rz', 20.0 * max(0.0, swing))
    pose.set('wing_R.rz', -20.0 * max(0.0, -swing))
    pose.set('tail.ry', -12.0 * sweep)
    pose.set('comb.rz', 3.0 * cycle(frame, 120, 0.3))
    pose.set('body.sy', 1.0 + 0.01 * cycle(frame, 120, 0.25))
    return pose


CLIPS = [Clip('demo_turn', 360, turn_pose, avatar=False, loop=True)]
