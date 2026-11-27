"""What every rebuilt clip shares: the designers' clip it rebuilds, re-targeted onto the 3D rig, plus its own 3D motion.

What this file does: rebuild() makes a Clip from one of the designers' clips. At each frame the pose starts at rest,
takes the designers' motion (model/retarget.py: their timing and easing on the 3D bones; their brows move the face
rig's brows, model/face.py), the 3D layer that follows it (retarget.add_depth: the head turns where the eyes look,
wings swing toward the viewer ...), then the clip's own 3D additions ([extra]: a function that changes the pose).

How it fits: clips/avatar.py, clips/emotion.py and clips/loading.py call rebuild() for each of their clips.
"""
from engine.animation import Clip
from engine.designers import DesignersClip
from model.face import designers_brows
from model.gallito import designers_shapes, rest_pose
from model.retarget import Retargeter, add_depth

def rebuild(name, extra=None, imports=(), loop=False, depths=None, carry=None):
    """A clip that rebuilds the designers' clip [name] ("avatar_wave"): their motion on the 3D rig, then [extra]
    (a function of (pose, frame) that adds 3D motion, or None). [imports]: their layers brought in as flat shapes.
    [loop]: the clip loops (its last frame joins its first). [depths]: for imported shapes that must sit elsewhere
    in the drawing order than their plane says, layer name -> (bone, rest point, bias) where they measure depth.
    [carry]: for imported shapes, layer name -> our bone that carries them (see model/gallito.py build())."""
    source = DesignersClip(name)
    retargeter = Retargeter(source, source.avatar)
    # Only the layers this clip has are brought in (a mood's start, loop and end may differ).
    present = []
    for layer in imports:
        if source.has(layer):
            present.append(layer)
    # The designers' brows (confused, thinking) move the face rig's brows (model/face.py).
    brows = designers_brows(source, retargeter.rest_source, designers_shapes())

    def pose_at(frame):
        pose = rest_pose()
        retargeter.apply(pose, frame)
        if brows is not None:
            brows.apply(pose, frame)
        add_depth(pose)
        if extra is not None:
            extra(pose, frame)
        return pose

    clip = Clip(name, int(round(source.frames)), pose_at, avatar=source.avatar, loop=loop, source=source,
                rest_source=retargeter.rest_source, imports=present)
    clip.depths = depths or {}
    clip.carry = carry or {}
    return clip
