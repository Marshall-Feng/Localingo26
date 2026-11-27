"""The skeleton: bones in 3D, poses, and the transform of every bone in a pose.

What this file does: a bone is a joint of Gallito (the body, a wing, a leg, ...). Each bone has a pivot (where it turns,
given in canvas pixels of the rest pose) and a parent. A pose gives numbers to named channels, for example
"wing_L.rz" (the left wing's turn in the screen's plane, in degrees) or "root.y" (the whole character moved down, in
pixels). A channel that a pose does not set keeps its rest value. From a pose, bone_transforms gives each bone's 3D
transform, which carries points of the rest pose (canvas pixels) to where they are in that pose.

The channels of a bone:
- x, y, z: a move in pixels (z away from the viewer);
- rx: a nod (positive brings the top toward the viewer), ry: a turn about the vertical axis (positive brings the
  right side toward the viewer), rz: a turn in the screen's plane (positive is clockwise), all in degrees;
- sx, sy, sz: a scale along each axis (1 is the rest size).

How it fits: the model (model/gallito.py) lists the bones; the parts (parts.py) are attached to bones; the clips give
poses frame by frame.
"""
from engine.geometry import Transform3, IDENTITY_3, multiply_3, rotation_x, rotation_y, rotation_z, scale_3


class Bone:
    """A joint named [name], turning about [pivot] (canvas pixels at rest, [x, y, z]) inside its [parent] (a name or
    None). [order] says in which order the three turns apply, from the last letter to the first: "zxy" turns about y
    first (a spin about the bone's own vertical axis), then x (a nod), then z (a lean in the screen's plane)."""

    def __init__(self, name, parent, pivot, order='zxy'):
        self.name = name
        self.parent = parent
        self.pivot = pivot
        self.order = order


class Pose:
    """Values for named channels ("body.ry": 12.0). A channel it does not set has its rest value."""

    def __init__(self, values=None):
        if values is None:
            values = {}
        self.values = values
        # The designers' clip this pose re-targets, and the frame: imported shapes (parts.Imported) read them.
        self.source = None
        self.frame = 0.0

    def get(self, channel, default=0.0):
        """The value of [channel], or [default] when the pose does not set it."""
        if channel in self.values:
            return self.values[channel]
        return default

    def set(self, channel, value):
        """Sets [channel] to [value]."""
        self.values[channel] = value

    def add(self, channel, value, default=0.0):
        """Adds [value] to [channel] (starting from [default] when it is not set yet)."""
        self.values[channel] = self.get(channel, default) + value

    def multiply(self, channel, value):
        """Multiplies the scale channel [channel] by [value] (starting from 1)."""
        self.values[channel] = self.get(channel, 1.0) * value


def rotation_of(bone, pose):
    """The 3x3 turn of [bone] in [pose], its three turns applied in the bone's order."""
    turns = {
        'x': rotation_x(pose.get(bone.name + '.rx')),
        'y': rotation_y(pose.get(bone.name + '.ry')),
        'z': rotation_z(pose.get(bone.name + '.rz')),
    }
    matrix = IDENTITY_3
    for axis in bone.order:
        matrix = multiply_3(matrix, turns[axis])
    return matrix


def bone_transforms(bones, pose):
    """The 3D transform of every bone (by name) in [pose]. A transform carries a point given relative to the bone's
    pivot (rest point minus pivot) to where it is in the pose. Bones must be listed parents first."""
    transforms = {}
    by_name = {}
    for bone in bones:
        by_name[bone.name] = bone
    for bone in bones:
        # The bone's own move, turn and scale, about its pivot.
        move = [pose.get(bone.name + '.x'), pose.get(bone.name + '.y'), pose.get(bone.name + '.z')]
        scale = scale_3(pose.get(bone.name + '.sx', 1.0), pose.get(bone.name + '.sy', 1.0),
                        pose.get(bone.name + '.sz', 1.0))
        local_matrix = multiply_3(rotation_of(bone, pose), scale)
        if bone.parent is None:
            offset = [bone.pivot[0] + move[0], bone.pivot[1] + move[1], bone.pivot[2] + move[2]]
            transforms[bone.name] = Transform3(local_matrix, offset)
        else:
            parent = by_name[bone.parent]
            # Where the pivot sits in the parent's space: its rest place relative to the parent's pivot, plus the move.
            local_offset = [bone.pivot[0] - parent.pivot[0] + move[0],
                            bone.pivot[1] - parent.pivot[1] + move[1],
                            bone.pivot[2] - parent.pivot[2] + move[2]]
            transforms[bone.name] = transforms[bone.parent].then_local(local_matrix, local_offset)
    return transforms
