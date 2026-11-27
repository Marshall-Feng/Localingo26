"""Draw frames of Gallito files side by side on one SVG sheet (rows of files, columns of frames).

What this file does: for each file given it draws the frames asked for in one row, so an old file and its new version
can be compared frame by frame. Avatar files (2000 x 1500) are cropped to their disc, the way the app shows them.

    python3 gallito3d/tools/sheet.py out.svg 0,12,24,36 old.json new.json

On a Mac, `qlmanage -t -s 1600 -o . out.svg` turns the sheet into a PNG.

How it fits: it uses lottie_reader.py (a copy of the app's engine) to draw the frames.
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from lottie_reader import Comp, svg  # noqa: E402

CELL = int(os.environ.get('SHEET_CELL', '240'))
COLUMNS = int(os.environ.get('SHEET_COLUMNS', '6'))


def cell(comp, frame, number):
    """One frame as an SVG group, cropped and scaled to a CELL x CELL square."""
    text = svg(comp.frame(frame), comp.w, comp.h)
    inner = text.split('\n', 1)[1].rsplit('</svg>', 1)[0]
    inner = re.sub(r'id="c(\d+)"', lambda m: 'id="n%dc%s"' % (number, m.group(1)), inner)
    inner = re.sub(r'url\(#c(\d+)\)', lambda m: 'url(#n%dc%s)' % (number, m.group(1)), inner)
    if 'SHEET_CROP' in os.environ:
        # A crop asked for: "left,top,size" in the file's canvas pixels.
        left, top, size = [float(value) for value in os.environ['SHEET_CROP'].split(',')]
    elif comp.w == 2000:
        # The disc: 1000 wide from x 500, y 400; show a little around it.
        left, top, size = 450, 300, 1100
    else:
        left, top, size = 100, 100, 850
    # A nested SVG clips the frame to its cell.
    return '<svg width="%d" height="%d" viewBox="%g %g %g %g">%s</svg>' % (CELL, CELL, left, top, size, size, inner)


def main():
    out = sys.argv[1]
    frames = [float(x) for x in sys.argv[2].split(',')]
    files = sys.argv[3:]
    # Frames in chunks of COLUMNS; each chunk has one row per file, so old and new sit one above the other.
    columns = min(len(frames), COLUMNS)
    chunks = [frames[index:index + columns] for index in range(0, len(frames), columns)]
    width = CELL * columns
    height = (CELL + 18) * len(files) * len(chunks) + 12 * (len(chunks) - 1)
    # A square picture (some viewers only draw square SVGs well); the sheet is at its top left.
    side = max(width, height)
    parts = ['<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">'
             % (side, side, side, side),
             '<rect width="%d" height="%d" fill="#ffffff"/>' % (side, side)]
    comps = [Comp(path) for path in files]
    number = 0
    y = 0
    for chunk in chunks:
        for row, path in enumerate(files):
            for column, frame in enumerate(chunk):
                number += 1
                x = column * CELL
                parts.append('<g transform="translate(%d %d)">%s</g>' % (x, y, cell(comps[row], frame, number)))
                parts.append('<text x="%d" y="%d" font-size="11" font-family="Helvetica" fill="#666">%s %g</text>'
                             % (x + 4, y + CELL + 13, os.path.basename(path).replace('gallito_', '')[:22], frame))
            y += CELL + 18
        y += 12
    parts.append('</svg>')
    with open(out, 'w') as handle:
        handle.write('\n'.join(parts))


if __name__ == '__main__':
    main()
