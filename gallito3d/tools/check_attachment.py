"""Check that the parts that belong to another part stay with it: the mouth on the beak, the tears in the eyes, ...

What this file does: for every clip it follows pairs of parts (a part and the anchor it belongs to: the mouth and the
upper beak, a pupil and its eye, a tear and its eye, a brow and its eye ...). In each frame it measures where the part
is relative to its anchor, in the rebuilt clip and in the designers' clip, and prints the largest difference between
the two, in pixels of the full-body canvas. Parts drawn with the designers' own shapes are compared as they are; the 3D
beak's parts (their shapes differ from the designers' flat ones on purpose) are compared by how they moved from the
rest pose. A part that follows its anchor the way the
designers drew it scores near 0; a part that drifts (it slides off the beak, a tear leaves the eye) scores high. With
--limit it ends with an error when any pair is above the limit. Some clips show him closer (the sad ones, the mind
blown gag); their distances are divided by how much closer, so every number is in pixels of Gallito at rest.

The 3D layer moves parts apart on purpose (when he turns, the parts at the front of his face shift more than the ones
further back), so the check is run twice: on a build without it (build.py --depth 0), with a tight limit, to catch
mistakes of the rig; and on the real build with --3d and a looser limit, to catch parts that come loose when he turns.
With --3d the pairs that slide on purpose (the belly over his round body) are left out.

    python3 gallito3d/build.py --depth 0 --out /tmp/flat
    python3 gallito3d/tools/check_attachment.py /tmp/flat gallito3d/designers --limit 5
    python3 gallito3d/tools/check_attachment.py app/src/main/res/raw gallito3d/designers --3d --limit 8

How it fits: run it after build.py, with check_seams.py. It uses lottie_reader.py (a copy of the app's engine) and
engine/designers.py (for how close the designers' camera is).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
from lottie_reader import Comp  # noqa: E402
from engine.designers import DesignersClip, matrix_scale  # noqa: E402
from model.retarget import drops_close_up  # noqa: E402

# The avatar canvas holds the full-body drawing at this scale; distances there are divided by it.
AVATAR_SCALE = 1.5441

# The pairs: (name, the part in the rebuilt clips, its anchor there, the part in the designers' clips, its anchor
# there). A name is the start of a drawn shape's name ("mouth" matches "mouth>mouth_0"); the first shape found counts.
# The pairs of FROM_REST are compared by how they moved from the rest pose (the 3D beak).
# The comb is not checked: it is drawn in 3D with an outline of its own, so the middle of its box moves differently
# from the designers' when it tilts (by 20 degrees in the sad clips), even though it hangs at the same place.
FROM_REST = ['mouth on the beak', 'tongue on the beak', 'lower beak on the beak', 'beak on the face',
             'wattles under the beak', 'hand at the chin']
# The pairs that slide apart on purpose when he turns in 3D (left out with --3d).
SLIDES_IN_3D = ['belly on the body']
PAIRS = [
    ('mouth on the beak', 'mouth>', 'beak_upper>', 'mouth>', 'beak_front_upper>'),
    ('tongue on the beak', 'tongue>', 'beak_upper>', 'tongue>', 'beak_front_upper>'),
    ('lower beak on the beak', 'beak_lower>', 'beak_upper>', 'beak_front_lower>', 'beak_front_upper>'),
    ('wattles under the beak', 'wattles>', 'beak_upper>', 'wattles>', 'beak_front_upper>'),
    ('beak on the face', 'beak_upper>', 'sclera_L>', 'beak_front_upper>', 'sclera_L>'),
    ('left pupil in its eye', 'pupil_L>', 'sclera_L>', 'eyeball_L>pupil_L_move', 'sclera_L>'),
    ('right pupil in its eye', 'pupil_R>', 'sclera_R>', 'eyeball_R>pupil_R_move', 'sclera_R>'),
    ('left arch on its eye', 'arch_L>', 'sclera_L>', 'arch_L>', 'sclera_L>'),
    ('right arch on its eye', 'arch_R>', 'sclera_R>', 'arch_R>', 'sclera_R>'),
    ('left closed line', 'closed_L>', 'sclera_L>', 'closed_L>', 'sclera_L>'),
    ('right closed line', 'closed_R>', 'sclera_R>', 'closed_R>', 'sclera_R>'),
    ('left tear pool in its eye', 'pool_L_0>', 'sclera_L>', 'lids_L>lowlid_L_move>pool_L_move>pool_L_scale>pool_L',
     'sclera_L>'),
    ('right tear pool in its eye', 'pool_R_0>', 'sclera_R>', 'lids_R>lowlid_R_move>pool_R_move>pool_R_scale>pool_R',
     'sclera_R>'),
    ('left brow over its eye', 'brow_L>', 'sclera_L>', 'brow_L>', 'sclera_L>'),
    ('right brow over its eye', 'brow_R>', 'sclera_R>', 'brow_R>', 'sclera_R>'),
    ('left joy drop from its eye', 'sweat_1_drop>', 'sclera_L>', 'sweat_1_drop>', 'sclera_L>'),
    ('right joy drop from its eye', 'sweat_2_drop>', 'sclera_R>', 'sweat_2_drop>', 'sclera_R>'),
    ('left spiral eye', 'spiral_L_shape>', 'sclera_L>', 'spiral_L_shape>', 'sclera_L>'),
    ('right spiral eye', 'spiral_R_shape>', 'sclera_R>', 'spiral_R_shape>', 'sclera_R>'),
    ('left squeezed eye', 'squeeze_L>', 'sclera_L>', 'squeeze_L>', 'sclera_L>'),
    ('right squeezed eye', 'squeeze_R>', 'sclera_R>', 'squeeze_R>', 'sclera_R>'),
    ('hand at the chin', 'think_hand_shape>', 'beak_upper>', 'think_hand_shape>', 'beak_front_upper>'),
    ('belly on the body', 'belly>', 'body_base>', 'belly_clip>', 'body_base>'),
    ('curled wing at the ear', 'wing_R_curl2>', 'sclera_R>', 'wing_R_curl2>', 'sclera_R>'),
    ('question mark by the head', 'q_mark>', 'sclera_L>', 'q_mark>', 'sclera_L>'),
    ('cap on the head', 'cap_shell>', 'body_base>', 'cap_shell>', 'body_base>'),
]

# Every how many frames the clips are measured (the long idle is 2016 frames).
STEP = 2.0

# The rest files, rebuilt and designers': the clip in the disc or not.
REST_FULL_BODY = 'emotion_happy_start'
REST_AVATAR = 'avatar_idle_loop'


def centers(comp, frame):
    """The middle (of the box around its points) of every drawn shape at [frame], by shape name, in full-body pixels;
    shapes with no opacity are left out."""
    result = {}
    scale = AVATAR_SCALE if comp.w == 2000 else 1.0
    for shape in comp.frame(frame):
        if shape['alpha'] < 0.05 or shape['layer'] in result:
            continue
        xs = []
        ys = []
        for points, closed in shape['paths']:
            for x, y in points:
                xs.append(x)
                ys.append(y)
        result[shape['layer']] = ((min(xs) + max(xs)) / 2.0 / scale, (min(ys) + max(ys)) / 2.0 / scale)
    return result


def find(found, start):
    """The middle of the first shape whose name starts with [start], or None."""
    for name, center in found.items():
        if name.startswith(start):
            return center
    return None


def offset(found, part, anchor):
    """Where [part] is relative to [anchor] (x, y), or None when either is not drawn."""
    part_center = find(found, part)
    anchor_center = find(found, anchor)
    if part_center is None or anchor_center is None:
        return None
    return (part_center[0] - anchor_center[0], part_center[1] - anchor_center[1])


def drift(rebuilt_frames, designers_frames, rebuilt_rest, designers_rest, pair, closer, mine_closer):
    """The largest difference over the clip (its frames' shape middles, [rebuilt_frames] and [designers_frames]: lists
    of (frame, middles)) between where the pair's part is relative to its anchor in the rebuilt clip and in the
    designers' one, in pixels of Gallito at rest (the designers' clip shows him [closer] times bigger, ours
    [mine_closer] times), and the frame where it is largest."""
    name, part, anchor, their_part, their_anchor = pair
    worst = (0.0, None)
    rest_mine = (0.0, 0.0)
    rest_theirs = (0.0, 0.0)
    if name in FROM_REST:
        # At rest, in the clip's framing: the rest files' offsets made [closer] times bigger.
        rest_mine = offset(rebuilt_rest, part, anchor)
        rest_theirs = offset(designers_rest, their_part, their_anchor)
        if rest_mine is not None and rest_theirs is not None:
            rest_mine = (rest_mine[0] * mine_closer, rest_mine[1] * mine_closer)
            rest_theirs = (rest_theirs[0] * closer, rest_theirs[1] * closer)
    if rest_mine is None or rest_theirs is None:
        return worst
    for (frame, mine_found), (unused, theirs_found) in zip(rebuilt_frames, designers_frames):
        mine = offset(mine_found, part, anchor)
        theirs = offset(theirs_found, their_part, their_anchor)
        if mine is None or theirs is None:
            continue
        # Both made pixels of Gallito at rest.
        moved_mine = ((mine[0] - rest_mine[0]) / mine_closer, (mine[1] - rest_mine[1]) / mine_closer)
        moved_theirs = ((theirs[0] - rest_theirs[0]) / closer, (theirs[1] - rest_theirs[1]) / closer)
        gap = max(abs(moved_mine[0] - moved_theirs[0]), abs(moved_mine[1] - moved_theirs[1]))
        if gap > worst[0]:
            worst = (gap, frame)
    return worst


def all_centers(comp, step):
    """(frame, shape middles) for every [step]-th frame of a clip."""
    result = []
    frame = 0.0
    while frame < comp.op - comp.ip:
        result.append((frame, centers(comp, frame)))
        frame += step
    return result


def rest_centers(folder, rest_name):
    """The shapes' middles at rest: the first frame of the rest file."""
    return centers(Comp(os.path.join(folder, 'gallito_%s.json' % rest_name)), 0.0)


def camera_scale(clip):
    """How big the designers' camera shows him in a clip (by its name): the scale of their "char" layer at the first
    frame."""
    return matrix_scale(DesignersClip(clip).world('char', 0.0)[0])


def main():
    arguments = sys.argv[1:]
    limit = None
    with_3d = '--3d' in arguments
    if with_3d:
        arguments.remove('--3d')
    if '--limit' in arguments:
        where = arguments.index('--limit')
        limit = float(arguments[where + 1])
        del arguments[where:where + 2]
    rebuilt_folder, designers_folder = arguments[0], arguments[1]
    names = sorted(name[len('gallito_'):-len('.json')] for name in os.listdir(designers_folder)
                   if name.startswith('gallito_') and name.endswith('.json'))
    failed = 0
    for clip in names:
        rebuilt = Comp(os.path.join(rebuilt_folder, 'gallito_%s.json' % clip))
        designers = Comp(os.path.join(designers_folder, 'gallito_%s.json' % clip))
        rest_name = REST_AVATAR if rebuilt.w == 2000 else REST_FULL_BODY
        rebuilt_rest = rest_centers(rebuilt_folder, rest_name)
        designers_rest = rest_centers(designers_folder, rest_name)
        # How much closer this clip shows him than the rest file (the designers' framing).
        closer = camera_scale(clip) / camera_scale(rest_name)
        # The rebuilt clips leave the designers' close-up out (model/retarget.py CLOSE_UP), so theirs is closer than
        # ours by that much.
        mine_closer = closer
        if drops_close_up(DesignersClip(clip), DesignersClip(rest_name)):
            mine_closer = 1.0
        rebuilt_frames = all_centers(rebuilt, STEP)
        designers_frames = all_centers(designers, STEP)
        for pair in PAIRS:
            if with_3d and pair[0] in SLIDES_IN_3D:
                continue
            gap, frame = drift(rebuilt_frames, designers_frames, rebuilt_rest, designers_rest, pair, closer,
                               mine_closer)
            if frame is None:
                continue
            mark = ''
            if limit is not None and gap > limit:
                mark = '  ABOVE THE LIMIT'
                failed += 1
            if gap > 0.5 or mark:
                print('%-28s %-30s %6.2f px at frame %g%s' % (clip, pair[0], gap, frame, mark))
    if limit is not None:
        print('%d pairs above %.1f px' % (failed, limit))
        if failed:
            sys.exit(1)


if __name__ == '__main__':
    main()
