"""Build Gallito's animations: bake every clip of the 3D model and write the files the app plays.

What this file does: it builds the 3D model (model/gallito.py), bakes each clip of clips/ frame by frame (60 frames a
second) and writes it as app/src/main/res/raw/gallito_<clip>.json, the format the app's rig engine reads; the face
clips of clips/face.py go to gallito_face_<name>.json (engine/face_writer.py). A full build also writes the guide's
rig (gallito_guide_rig.json: the designers' rest file with the attach points, see engine/guide_rig.py) and the
feather the flights drop (gallito_feather.json, see clips/flight.py) and the critter paths
(critter_paths.json, see clips/critters.py). With clip names it builds only those ("feather" names the feather
file, "critter_paths" the paths); with --out it writes to another folder (to look at the files before they replace
the app's).

    python3 gallito3d/build.py                      # every clip, into the app
    python3 gallito3d/build.py avatar_wave          # one clip
    python3 gallito3d/build.py face_squint          # one face clip
    python3 gallito3d/build.py --out /tmp/new       # every clip, into another folder
    python3 gallito3d/build.py --depth 2 --out /tmp/strong   # twice the 3D layer, to compare

Every clip carries the nightcap (model/nightcap.py), hidden: the app shows it late at night. Its tip's swing is worked
out here for each clip (with_cap_swing).

How it fits: it needs only Python 3 (no library). The preview tools (tools/) show the files it wrote.
"""
import copy
import os
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from clips import avatar, bug, critters, demo, emotion, flight, idle, loading, look, play, playful, react, stage  # noqa: E402
from clips import face as face_clips  # noqa: E402
from engine.animation import bake  # noqa: E402
from engine.face_writer import write_face_clip  # noqa: E402
from engine.guide_rig import write_guide_rig  # noqa: E402
from engine.frame import evaluate  # noqa: E402
from engine.lottie_writer import write_clip  # noqa: E402
from model import nightcap, retarget  # noqa: E402
from model.gallito import build, rest_pose  # noqa: E402

RAW = os.path.normpath(os.path.join(HERE, '..', 'app', 'src', 'main', 'res', 'raw'))
# The disc of an avatar clip that rebuilds no designers' clip: the designers' idle in the disc.
AVATAR_TEMPLATE = os.path.join(HERE, 'designers', 'gallito_avatar_idle_loop.json')

ALL_CLIPS = (avatar.CLIPS + emotion.CLIPS + loading.CLIPS + stage.CLIPS + play.CLIPS + bug.CLIPS + flight.CLIPS
             + idle.CLIPS + critters.CLIPS + react.CLIPS + playful.CLIPS + look.CLIPS)

# Clips built only when asked by name (demonstrations).
EXTRA_CLIPS = demo.CLIPS + flight.PROTOTYPE_CLIPS


def main():
    arguments = sys.argv[1:]
    out = RAW
    if '--out' in arguments:
        where = arguments.index('--out')
        out = arguments[where + 1]
        del arguments[where:where + 2]
    if '--close-up' in arguments:
        retarget.CLOSE_UP = True
        arguments.remove('--close-up')
    if '--depth' in arguments:
        where = arguments.index('--depth')
        retarget.DEPTH_AMOUNT = float(arguments[where + 1])
        del arguments[where:where + 2]
    os.makedirs(out, exist_ok=True)
    wanted = set(arguments)
    for clip in ALL_CLIPS + EXTRA_CLIPS:
        if wanted and clip.name not in wanted:
            continue
        if not wanted and clip in EXTRA_CLIPS:
            continue
        started = time.time()
        # Each clip has its own model: in the disc or not, with the designers' shapes it brings in.
        model = build(in_disc=clip.avatar, source=clip.source, rest_source=clip.rest_source, imports=clip.imports,
                      depths=getattr(clip, 'depths', None), carry=getattr(clip, 'carry', None))
        frames = bake(with_cap_swing(clip, model), model, evaluate)
        path = os.path.join(out, 'gallito_%s.json' % clip.name)
        template = AVATAR_TEMPLATE
        if clip.source is not None:
            template = clip.source.path
        write_clip(path, frames, clip.name, avatar=clip.avatar, avatar_template=template)
        print('%-34s %4d frames  %7d bytes  %.1f s' % (os.path.basename(path), clip.frames, os.path.getsize(path),
                                                       time.time() - started))
    # The face clips (expressions and blinks the app plays over any clip): gallito_face_<name>.json.
    face_model = None
    for face_clip in face_clips.FACE_CLIPS:
        if wanted and 'face_' + face_clip.name not in wanted:
            continue
        if face_model is None:
            face_model = build(in_disc=True)
        path = os.path.join(out, 'gallito_face_%s.json' % face_clip.name)
        write_face(path, face_clip, face_model)
        print('%-34s %4d frames  %7d bytes' % (os.path.basename(path), face_clip.frames, os.path.getsize(path)))
    if not wanted:
        guide_path = os.path.join(out, 'gallito_guide_rig.json')
        write_guide_rig(guide_path, build())
        print('%-34s            %7d bytes' % (os.path.basename(guide_path), os.path.getsize(guide_path)))
    if not wanted or 'feather' in wanted:
        feather_path = os.path.join(out, 'gallito_feather.json')
        flight.write_feather(feather_path, os.path.join(HERE, 'designers'))
        print('%-34s            %7d bytes' % (os.path.basename(feather_path), os.path.getsize(feather_path)))
    # Where the distractions' critters are at each frame (clips/critters.py), for the app to draw them.
    if not wanted or 'critter_paths' in wanted:
        paths_path = os.path.join(out, 'critter_paths.json')
        critters.write_paths(paths_path)
        print('%-34s            %7d bytes' % (os.path.basename(paths_path), os.path.getsize(paths_path)))


def with_cap_swing(clip, model):
    """A copy of [clip] whose poses also swing the nightcap's tip after his moves (model/nightcap.py), so the cap the
    app shows late at night follows every clip."""
    swings = nightcap.follow_through(model.bones, clip.pose_at, clip.frames, clip.loop)
    original = clip.pose_at

    def pose_at(frame):
        pose = original(frame)
        index = min(len(swings) - 1, max(0, int(round(frame))))
        pose.set('nightcap_tip.rz', swings[index])
        return pose

    swung = copy.copy(clip)
    swung.pose_at = pose_at
    return swung


def write_face(path, face_clip, model):
    """Writes one face clip: its face channels, the whole bird's tilt and bob, and its hold, frame by frame."""
    expression = face_clip.expression
    poses = []
    heads = []
    holds = []
    for frame in range(face_clip.frames + 1):
        seconds = frame / 60.0
        state = expression.state_at(seconds)
        pose = rest_pose()
        face_clips.apply_controls(pose, state)
        poses.append(pose)
        heads.append(face_clips.head_values(state))
        holds.append(expression.hold_at(seconds))
    still_frame = int(round(expression.keys[expression.still][0] * 60.0))
    loop_frames = None
    if expression.loop is not None:
        loop_frames = (int(round(expression.loop[0] * 60.0)), int(round(expression.loop[1] * 60.0)))
    write_face_clip(path, face_clip.name, model, poses, heads, holds, still_frame, loop_frames)


if __name__ == '__main__':
    main()
