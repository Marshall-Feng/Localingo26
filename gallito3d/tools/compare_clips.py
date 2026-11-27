"""Compare two folders of Gallito's clips frame by frame: what is drawn must be the same.

What this file does: for every clip file found in both folders (gallito_*.json), it draws frames of the old and the
new file with the copy of the app's engine (lottie_reader.py) and compares what is drawn: the same shapes in the same
order, the same colors and opacity, and every point within a tolerance. Parts that draw nothing (a hidden face part,
the nightcap while the app has not switched it on) are not drawn, so a rebuild that only adds hidden parts compares
equal. It prints each clip that differs, with the first frame and shape that differ, and how far the farthest point
moved.

    python3 gallito3d/tools/compare_clips.py OLD_FOLDER NEW_FOLDER [--step 3] [--tolerance 0.5]
    python3 gallito3d/tools/compare_clips.py OLD NEW --show-cap gallito_stage_peck.json   # draws it with the cap on

How it fits: a check after build.py rebuilds every clip (for example when the nightcap was added to every clip):
nothing but the new hidden parts may change. It uses lottie_reader.py, the pipeline's copy of the app's engine.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from lottie_reader import Comp  # noqa: E402


def drawn(comp, frame):
    """What frame [frame] of [comp] draws: for each shape (bottom first), its color and opacity and its points."""
    result = []
    for shape in comp.frame(frame):
        points = []
        for path, closed in shape['paths']:
            for point in path:
                points.append(point)
        result.append((shape['layer'].split('>')[0], tuple(round(value, 3) for value in shape['color']),
                       round(shape['alpha'], 3), points))
    return result


def compare(old_path, new_path, step, tolerance):
    """None when the two files draw the same at every [step]-th frame (points within [tolerance] canvas pixels), else
    a line that says where they first differ and the largest move of a point."""
    old = Comp(old_path)
    new = Comp(new_path)
    if abs(old.op - new.op) > 0.001:
        return 'length %s -> %s' % (old.op, new.op)
    first = None
    largest = 0.0
    frame = 0.0
    while frame < old.op - old.ip:
        before = drawn(old, frame)
        after = drawn(new, frame)
        if len(before) != len(after):
            if first is None:
                first = 'frame %g: %d shapes -> %d' % (frame, len(before), len(after))
            frame += step
            continue
        for index in range(len(before)):
            name, color, alpha, points = before[index]
            new_name, new_color, new_alpha, new_points = after[index]
            if color != new_color or abs(alpha - new_alpha) > 0.002 or len(points) != len(new_points):
                if first is None:
                    first = 'frame %g, shape %d (%s -> %s): color, opacity or path differs' % (frame, index, name,
                                                                                            new_name)
                continue
            for point, new_point in zip(points, new_points):
                distance = max(abs(point[0] - new_point[0]), abs(point[1] - new_point[1]))
                largest = max(largest, distance)
                if distance > tolerance and first is None:
                    first = 'frame %g, shape %d (%s): a point moved %.2f px' % (frame, index, name, distance)
        frame += step
    if first is None:
        return None
    return '%s (largest move %.2f px)' % (first, largest)


def with_cap_shown(path, out_path):
    """Writes a copy of the clip [path] to [out_path] with the nightcap switched on, as the app does."""
    with open(path) as handle:
        data = json.load(handle)

    def walk(node):
        if isinstance(node, list):
            for item in node:
                walk(item)
            return
        if not isinstance(node, dict):
            return
        if node.get('ty') == 'gr' and str(node.get('nm', '')).startswith('nightcap_'):
            for item in node.get('it', []):
                if item.get('ty') == 'tr':
                    item['o'] = {'a': 0, 'k': 100}
        for value in node.values():
            walk(value)

    walk(data)
    with open(out_path, 'w') as handle:
        json.dump(data, handle)


def main():
    arguments = sys.argv[1:]
    step = 3.0
    tolerance = 0.5
    if '--step' in arguments:
        where = arguments.index('--step')
        step = float(arguments[where + 1])
        del arguments[where:where + 2]
    if '--tolerance' in arguments:
        where = arguments.index('--tolerance')
        tolerance = float(arguments[where + 1])
        del arguments[where:where + 2]
    if '--show-cap' in arguments:
        where = arguments.index('--show-cap')
        name = arguments[where + 1]
        out_path = os.path.join(arguments[1], 'capped_' + name)
        with_cap_shown(os.path.join(arguments[1], name), out_path)
        print('written: %s' % out_path)
        return
    old_folder, new_folder = arguments[0], arguments[1]
    names = sorted(name for name in os.listdir(new_folder)
                   if name.startswith('gallito_') and name.endswith('.json')
                   and os.path.exists(os.path.join(old_folder, name)))
    differing = 0
    for name in names:
        result = compare(os.path.join(old_folder, name), os.path.join(new_folder, name), step, tolerance)
        if result is not None:
            differing += 1
            print('%-40s %s' % (name, result))
    print('%d clips compared, %d differ' % (len(names), differing))


if __name__ == '__main__':
    main()
