"""Animation: the clip that bakes poses frame by frame, and keyframed curves and easings for a clip's own motion.

What this file does: a Clip holds the length of a clip and the function that gives its pose at a frame; bake() turns it
into frames. For a clip's own 3D additions there are keyframed curves: a Curve is a list of keys (frame, value,
easing), and its value between two keys follows the easing of the later key ("ease into this key"), as in an animation
program's graph editor; cycle() is a smooth wave with a whole number of periods in a loop, so it never makes a seam.
Frames are counted at 60 a second.

How it fits: the clips (clips/*.py) are made with these tools; build.py bakes each clip with bake() and gives the
frames to the writer.
"""
import math

FRAMES_PER_SECOND = 60


# ---------------------------------------------------------------------------------------------------------------------
# Easings: from progress 0..1 to eased progress 0..1.

def linear(progress):
    """No easing."""
    return progress


def smooth(progress):
    """Slow at both ends (a sine in and out)."""
    return 0.5 - 0.5 * math.cos(math.pi * progress)


def ease_in(progress):
    """Slow start (cubic)."""
    return progress * progress * progress


def ease_out(progress):
    """Slow end (cubic)."""
    inverse = 1.0 - progress
    return 1.0 - inverse * inverse * inverse


def ease_in_out(progress):
    """Slow at both ends (cubic): snappier than smooth."""
    if progress < 0.5:
        return 4.0 * progress * progress * progress
    inverse = -2.0 * progress + 2.0
    return 1.0 - inverse * inverse * inverse / 2.0


class Curve:
    """A keyframed value. [keys] is a list of (frame, value) or (frame, value, easing); the easing shapes the way into
    that key (smooth when it is not given). Before the first key the value is the first key's, after the last the
    last's."""

    def __init__(self, keys):
        self.keys = []
        for key in keys:
            if len(key) == 2:
                self.keys.append((float(key[0]), float(key[1]), smooth))
            else:
                self.keys.append((float(key[0]), float(key[1]), key[2]))

    def at(self, frame):
        """The value at [frame]."""
        keys = self.keys
        if frame <= keys[0][0]:
            return keys[0][1]
        for index in range(len(keys) - 1):
            start = keys[index]
            end = keys[index + 1]
            if start[0] <= frame < end[0]:
                progress = (frame - start[0]) / (end[0] - start[0])
                eased = end[2](progress)
                return start[1] + (end[1] - start[1]) * eased
        return keys[-1][1]


def cycle(frame, period, phase=0.0):
    """A smooth wave from -1 to 1 with [period] frames, shifted by [phase] (a part of a period, 0 to 1)."""
    return math.sin(2.0 * math.pi * (frame / float(period) + phase))


class Clip:
    """A clip named [name] (its file is gallito_<name>.json), [frames] long at 60 frames a second, in the disc
    ([avatar]) or not. [pose_at] gives the pose at a frame. [loop]: the last frame must join the first. A clip that
    rebuilds a designers' clip names it ([source], a DesignersClip, and [rest_source], their rest file) and the
    designers' layers it brings in as flat shapes ([imports])."""

    def __init__(self, name, frames, pose_at, avatar=False, loop=False, source=None, rest_source=None, imports=()):
        self.name = name
        self.frames = frames
        self.pose_at = pose_at
        self.avatar = avatar
        self.loop = loop
        self.source = source
        self.rest_source = rest_source
        self.imports = imports


def bake(clip, model, evaluate):
    """Every frame of [clip] as drawn parts of [model]: frames 0 to N for a clip N frames long (N + 1 frames). The
    player plays from frame 0 up to frame N, so frame N is the last thing shown; a loop's frame N is its frame 0."""
    frames = []
    for frame in range(clip.frames + 1):
        frames.append(evaluate(model, clip.pose_at(frame)))
    return frames
