"""One frame: every part of the model in a pose, in drawing order.

What this file does: evaluate() turns a pose into the list of drawn parts, the farthest first (the painter's order:
what is drawn later covers what is drawn before). The parts of a group are drawn together right after the part that
carries them, in the model's order, and clipped by its outline: the belly right after the body, the eyes right after
the face's skin (an unseen copy of the body's outline at the depth of his face, so the eyes cover his left wing and
his right wing covers them, as the designers layered them).
svg_of() writes a frame as an SVG picture, for a quick look while modeling.

How it fits: the clips call evaluate() for every frame; the writer (lottie_writer.py) turns the frames into a file.
"""
from engine.geometry import affine_multiply, carry_path
from engine.rig import bone_transforms

# The part whose outline clips a group, by group name.
GROUP_CARRIERS = {'front': 'body_base', 'face': 'face_skin'}


def bone_frame(bone, transform):
    """The 2D frame of a bone: where its plane through the pivot, facing the viewer at rest, is on the screen (an
    affine map from rest canvas pixels). A part that rides the bone without turning in 3D moves exactly with it."""
    matrix = transform.matrix
    pivot = transform.point([0.0, 0.0, 0.0])
    return (matrix[0][0], matrix[0][1], matrix[1][0], matrix[1][1],
            pivot[0] - (matrix[0][0] * bone.pivot[0] + matrix[0][1] * bone.pivot[1]),
            pivot[1] - (matrix[1][0] * bone.pivot[0] + matrix[1][1] * bone.pivot[1]))


def evaluate(model, pose):
    """The drawn parts of [model] in [pose], the farthest first. Each part also carries, for the writer, the name of
    the bone it rides ([bone]), the 2D frame of every bone ([bones]), each bone's parent ([bone_parents]) and where
    the attach points are ([attach_points])."""
    transforms = bone_transforms(model.bones, pose)
    bones = {}
    bone_parents = {}
    for bone in model.bones:
        bones[bone.name] = bone_frame(bone, transforms[bone.name])
        bone_parents[bone.name] = bone.parent
    # Where each attach point is on the screen: name -> (its bone, (x, y)).
    attach_points = {}
    for name, (bone_name, point) in model.attach_points.items():
        bone = model.bones_by_name[bone_name]
        moved = transforms[bone_name].point([point[0] - bone.pivot[0], point[1] - bone.pivot[1],
                                             point[2] - bone.pivot[2]])
        attach_points[name] = (bone_name, (moved[0], moved[1]))
    loose = []
    grouped = {}
    for part in model.parts:
        item = part.evaluate(transforms, model.bones_by_name, pose)
        # What the writer needs besides the drawing: the part's size and its own move as numbers.
        item.radius = part.radius
        item.kept = part.kept
        item.switched = part.switched
        item.local_parts = part.local_numbers(pose)
        item.bone = part.frame_bone()
        item.bones = bones
        item.bone_parents = bone_parents
        item.attach_points = attach_points
        if item.group is None:
            loose.append(item)
        else:
            grouped.setdefault(item.group, []).append(item)
    # The farthest first; for equal depths the model's order stays (Python's sort keeps order for ties).
    loose.sort(key=lambda item: -item.depth)
    ordered = []
    for item in loose:
        ordered.append(item)
        for group, carrier in GROUP_CARRIERS.items():
            if item.name == carrier and group in grouped:
                ordered.extend(grouped[group])
    return ordered


def screen_paths(item):
    """The paths of a drawn part on the screen."""
    if item.kind == 'path':
        return [carry_path(path, item.frame) for path in item.paths]
    affine = affine_multiply(item.frame, item.local)
    return [carry_path(path, affine) for path in item.paths]


def path_data(path):
    """A path as SVG path data."""
    vertices = path['v']
    count = len(vertices)
    text = 'M%.2f %.2f' % (vertices[0][0], vertices[0][1])
    segments = count if path['c'] else count - 1
    for segment in range(segments):
        following = (segment + 1) % count
        start = vertices[segment]
        end = vertices[following]
        text += 'C%.2f %.2f %.2f %.2f %.2f %.2f' % (
            start[0] + path['o'][segment][0], start[1] + path['o'][segment][1],
            end[0] + path['i'][following][0], end[1] + path['i'][following][1], end[0], end[1])
    if path['c']:
        text += 'Z'
    return text


def svg_of(items, width=1000, height=1000, background='#ffffff', view=None):
    """A frame as an SVG picture (a string)."""
    if view is None:
        view = (0, 0, width, height)
    lines = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="%g %g %g %g" width="%d" height="%d">'
             % (view[0], view[1], view[2], view[3], width, height)]
    lines.append('<rect x="%g" y="%g" width="%g" height="%g" fill="%s"/>'
                 % (view[0], view[1], view[2], view[3], background))
    clip_count = 0
    carriers = {}
    for item in items:
        if item.name in GROUP_CARRIERS.values():
            carriers[item.name] = item
    for item in items:
        if item.opacity <= 0.001:
            continue
        data = ''.join(path_data(path) for path in screen_paths(item))
        wrappers = []
        if item.group is not None:
            carrier = carriers[GROUP_CARRIERS[item.group]]
            clip_count += 1
            clip = ''.join(path_data(path) for path in screen_paths(carrier))
            lines.append('<clipPath id="k%d"><path d="%s"/></clipPath>' % (clip_count, clip))
            wrappers.append(clip_count)
        if item.mask is not None:
            clip_count += 1
            clip = ''.join(path_data(carry_path(path, item.frame)) for path in item.mask)
            lines.append('<clipPath id="k%d"><path d="%s"/></clipPath>' % (clip_count, clip))
            wrappers.append(clip_count)
        opening = ''.join('<g clip-path="url(#k%d)">' % number for number in wrappers)
        closing = '</g>' * len(wrappers)
        rule = 'evenodd' if item.even_odd else 'nonzero'
        lines.append('%s<path d="%s" fill="%s" fill-opacity="%.3f" fill-rule="%s"/>%s'
                     % (opening, data, item.color, item.opacity, rule, closing))
    lines.append('</svg>')
    return '\n'.join(lines)
