"""Check what Gallito's clips draw between two frames.

What this file does: the app draws a clip at any moment, also between two of its frames (a phone draws 60 or 120
times a second, never in step with the clip). The writer keys every value only at whole frames, so a value that is
right at every frame can still be wrong between two of them: the spin's body thrown across the screen, a fast wing
drifting off his shoulder. For every clip this tool bakes the 3D model, writes the clip with the writer (into a
scratch folder, not in the disc), and at a quarter, a half and three quarters of every frame compares, part by part,
what the file draws with the model's true pose at that moment. It prints the worst place where a part strays, in
canvas pixels of Gallito at rest (1000 wide), or where a part goes missing or shows that should not.

A drawing between two frames may lie on the true path or on the straight line between the two whole frames (a fast
move keyed as a straight line), or show the first of the two frames (a part held across a turn-over): each of these
counts as right.

    python3 -I gallito3d/tools/check_between.py /tmp/between 8                   # every clip, 8 pixels allowed
    python3 -I gallito3d/tools/check_between.py /tmp/between 8 react_spin dizzy  # some clips

How it fits: it uses build.py's clips and model, engine/lottie_writer.py to write and lottie_reader.py (a copy of the
app's engine) to draw. It runs eight clips at a time; every clip takes a few seconds (the long sleep a few minutes).
"""
import math
import os
import sys
from concurrent.futures import ProcessPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
sys.path.insert(0, HERE)

# Where a frame is looked at between two whole frames.
STEPS = (0.25, 0.5, 0.75)

# How many findings each clip prints at most.
SHOWN = 12


def flat_points(path):
    """The points of a path (a dict of v, i, o, c) in drawing order: the first point, then two handles and a point for
    each curve, as lottie_reader.to_points gives them."""
    vertices = path['v']
    ins = path['i']
    outs = path['o']
    count = len(vertices)
    segments = count
    if not path['c']:
        segments = count - 1
    points = [(vertices[0][0], vertices[0][1])]
    for segment in range(segments):
        following = (segment + 1) % count
        points.append((vertices[segment][0] + outs[segment][0], vertices[segment][1] + outs[segment][1]))
        points.append((vertices[following][0] + ins[following][0], vertices[following][1] + ins[following][1]))
        points.append((vertices[following][0], vertices[following][1]))
    return points


def true_parts(model, clip, frame):
    """The parts the model shows at [frame] (a number, also between frames): name -> (points, opacity)."""
    from engine.frame import evaluate, screen_paths
    parts = {}
    for item in evaluate(model, clip.pose_at(frame)):
        if item.switched or item.opacity <= 0.001:
            continue
        points = []
        for carried in screen_paths(item):
            points.extend(flat_points(carried))
        parts[item.name] = (points, item.opacity)
    return parts


def drawn_parts(comp, frame):
    """The parts the file draws at [frame]: name -> (points, opacity)."""
    parts = {}
    for shape in comp.frame(frame):
        name = shape['layer'].split('>')[0]
        points = []
        for path_points, closed in shape['paths']:
            points.extend(path_points)
        if name in parts:
            parts[name] = (parts[name][0] + points, max(parts[name][1], shape['alpha']))
        else:
            parts[name] = (points, shape['alpha'])
    return parts


def check_clip(work):
    """Checks one clip; [work] is (clip name, scratch folder, pixels allowed). Gives back the report's lines."""
    clip_name, folder, allowed = work
    import build
    from engine.animation import bake
    from engine.frame import evaluate
    from engine.lottie_writer import write_clip
    from lottie_reader import Comp
    clip = None
    for candidate in build.ALL_CLIPS:
        if candidate.name == clip_name:
            clip = candidate
    # The clip as build.py makes it (its nightcap swing too), written whole-body (an avatar clip's disc is left out).
    model = build.build(in_disc=False, source=clip.source, rest_source=clip.rest_source, imports=clip.imports,
                        depths=getattr(clip, 'depths', None), carry=getattr(clip, 'carry', None))
    swung = build.with_cap_swing(clip, model)
    path = os.path.join(folder, 'gallito_%s.json' % clip_name)
    write_clip(path, bake(swung, model, evaluate), clip_name, avatar=False)
    comp = Comp(path)
    findings = []
    whole = {}
    for frame in range(clip.frames + 1):
        whole[frame] = true_parts(model, swung, float(frame))
    for frame in range(clip.frames):
        before = whole[frame]
        after = whole[frame + 1]
        for step in STEPS:
            moment = frame + step
            truth = true_parts(model, swung, moment)
            drawn = drawn_parts(comp, moment)
            for name in truth:
                points, opacity = truth[name]
                # The opacities the two whole frames have: between them any value in that range is right.
                low = min(before.get(name, (None, 0.0))[1], after.get(name, (None, 0.0))[1], opacity)
                high = max(before.get(name, (None, 0.0))[1], after.get(name, (None, 0.0))[1], opacity)
                if name not in drawn:
                    if low > 0.3:
                        findings.append((100.0 * low, moment, name, 'missing (it shows %.2f)' % opacity))
                    continue
                drawn_points, drawn_opacity = drawn[name]
                if drawn_opacity < low - 0.15 or drawn_opacity > high + 0.15:
                    findings.append((100.0 * abs(drawn_opacity - opacity), moment, name,
                                     'opacity %.2f, should be %.2f to %.2f' % (drawn_opacity, low, high)))
                if len(drawn_points) != len(points) or min(opacity, drawn_opacity) <= 0.05:
                    continue
                # How far each drawn point is from the nearest right place: the true one, the straight line between
                # the two whole frames, or the first whole frame.
                line = None
                if name in before and name in after and len(before[name][0]) == len(points) \
                        and len(after[name][0]) == len(points):
                    line = []
                    for (x1, y1), (x2, y2) in zip(before[name][0], after[name][0]):
                        line.append((x1 + (x2 - x1) * step, y1 + (y2 - y1) * step))
                worst = 0.0
                for index in range(len(points)):
                    x, y = drawn_points[index]
                    gap = math.hypot(points[index][0] - x, points[index][1] - y)
                    if line is not None:
                        gap = min(gap, math.hypot(line[index][0] - x, line[index][1] - y))
                        gap = min(gap, math.hypot(before[name][0][index][0] - x, before[name][0][index][1] - y))
                    worst = max(worst, gap)
                if worst > allowed:
                    findings.append((worst, moment, name, 'strays %.1f px' % worst))
            for name in drawn:
                if name in truth or drawn[name][1] <= 0.3:
                    continue
                high = max(before.get(name, (None, 0.0))[1], after.get(name, (None, 0.0))[1])
                if drawn[name][1] > high + 0.15:
                    findings.append((100.0 * drawn[name][1], moment, name,
                                     'shows %.2f but should not' % drawn[name][1]))
    os.remove(path)
    findings.sort(key=lambda row: -row[0])
    lines = ['%-28s %4d findings' % (clip_name, len(findings))]
    for row in findings[:SHOWN]:
        lines.append('    at %7.2f  %-24s %s' % (row[1], row[2][:24], row[3]))
    return lines


def main():
    import build
    folder = sys.argv[1]
    allowed = float(sys.argv[2])
    wanted = set(sys.argv[3:])
    os.makedirs(folder, exist_ok=True)
    work = []
    for clip in build.ALL_CLIPS:
        if not wanted or clip.name in wanted:
            work.append((clip.name, folder, allowed))
    with ProcessPoolExecutor(8) as pool:
        for lines in pool.map(check_clip, work):
            print('\n'.join(lines))
            sys.stdout.flush()


if __name__ == '__main__':
    main()
