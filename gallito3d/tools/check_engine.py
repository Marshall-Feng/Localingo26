"""Compare the app's rig engine with the pipeline's copy of it, on Gallito files.

What this file does: for each file it prints, every half frame, the number of filled shapes and the sum of all their
path numbers, as the Python copy of the engine (lottie_reader.py) draws them. With --app it also runs EngineCheck.java
(the app's own engine, compiled in core/build and AI_architecture/build: run
./gradlew --offline :core:compileKotlin first) and reports the frames where the two disagree.

    python3 gallito3d/tools/check_engine.py --app app/src/main/res/raw/gallito_avatar_wave.json

How it fits: run it after build.py, to be sure the app draws what the pipeline's previews show.
"""
import glob
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from lottie_reader import Comp  # noqa: E402

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
JAVA = '/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java'


def python_lines(path):
    """The lines "t count sum" of the Python copy for one file."""
    comp = Comp(path)
    lines = []
    t = 0.0
    while t < comp.op - comp.ip:
        ops = comp.frame(t)
        total = 0.0
        for op in ops:
            for points, closed in op['paths']:
                for x, y in points:
                    total += x + y
        lines.append((t, len(ops), total))
        t += 0.5
    return lines


def app_lines(path):
    """The lines "t count sum" of the app's engine for one file."""
    stdlib = sorted(glob.glob(os.path.expanduser(
        '~/.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/*/*/kotlin-stdlib-[0-9]*[0-9].jar')))
    # The rig engine is in the core module; it reads JSON with the AI module's Json (com.localingo.ai.framework).
    core_classes = os.path.join(ROOT, 'core', 'build', 'classes', 'kotlin', 'main')
    ai_classes = os.path.join(ROOT, 'AI_architecture', 'build', 'classes', 'kotlin', 'main')
    class_path = core_classes + ':' + ai_classes + ':' + stdlib[-1]
    command = [JAVA, '-cp', class_path, os.path.join(ROOT, 'gallito3d', 'tools', 'EngineCheck.java'), path]
    output = subprocess.run(command, capture_output=True, text=True, check=True).stdout
    lines = []
    for line in output.split('\n'):
        if line.strip():
            t, count, total = line.split()
            lines.append((float(t), int(count), float(total)))
    return lines


def main():
    arguments = sys.argv[1:]
    with_app = '--app' in arguments
    files = [argument for argument in arguments if argument != '--app']
    for path in files:
        mine = python_lines(path)
        if not with_app:
            for t, count, total in mine:
                print('%.1f %d %.2f' % (t, count, total))
            continue
        theirs = app_lines(path)
        differences = 0
        for (t, count, total), (_, app_count, app_total) in zip(mine, theirs):
            if count != app_count or abs(total - app_total) > 0.05 + abs(total) * 1e-7:
                differences += 1
                if differences <= 5:
                    print('  frame %.1f: python %d shapes, sum %.2f; app %d shapes, sum %.2f'
                          % (t, count, total, app_count, app_total))
        print('%s: %d half-frames, %d differ' % (os.path.basename(path), len(mine), differences))


if __name__ == '__main__':
    main()
