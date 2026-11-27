"""The parts of the 3D model, and how each one becomes a flat shape on the screen in a pose.

What this file does: a part is one flat-colored piece of Gallito (the body, a wing, an eye, the beak ...). Its outline
comes from the designers' rest drawing (canvas pixels). Each kind of part has its own rule for going from 3D to 2D,
chosen so that the rest pose looks exactly like the designers' drawing and every other pose is a true 3D view:

- Card: a flat piece in a plane of 3D space (a wing, a tail feather, the comb, a foot). Seen by the camera (which
  looks straight along z, with no perspective) a flat piece is the designers' outline under an affine map: exact.
- SurfaceDecal: a piece painted on the round body (an eye, the belly). It lies in the plane that best fits the body's
  surface under its outline, so it slides and narrows on the body as Gallito turns. It is a Card with a sloped plane.
- Billboard: a round piece that looks the same from every side about one axis (the egg-shaped body, a leg). It always
  faces the camera; it only leans in the screen's plane, and gets shorter along its axis when it tips toward the viewer.
- Solid: a small closed 3D shape (the beak). Its outline is computed every frame from its 3D points (the outline of
  their projection), so it is the one kind whose path changes shape from frame to frame.
- Shadow: the soft ellipse on the ground; it shrinks and fades as Gallito rises.

A part may also move inside its own plane ("local" channels: <part>.lx, .ly in pixels, .lr in degrees, .lsx, .lsy as
scales), the way the designers move the pupils and the lids, and fade (<part>.o, from 0 to 1).

How it fits: the model (model/gallito.py) makes the parts; frame.py evaluates them all for a pose and sorts them by
depth; the writer (lottie_writer.py) turns the frames into a Lottie file.
"""
import math

from engine.geometry import (IDENTITY_2, affine_inverse, affine_multiply, affine_from_parts, affine_point,
                             affine_translate, path_points,
                             bounds_of, carry_path, convex_hull, even_samples, ray_hit, smooth_closed_path,
                             length_3)


class DrawItem:
    """One part as it is drawn in one frame.

    - name, color: the part's name and its fill color ("#rrggbb");
    - kind: "affine" (the rest [paths] under the affine map [frame], then [local] inside it) or "path" (the [paths]
      are already on the screen; they change from frame to frame);
    - opacity: from 0 to 1; depth: how far it is (bigger is farther, drawn first);
    - group: None, or the name of the clipped group it belongs to (the body's front: the eyes and the belly);
    - mask: None, or rest paths that clip the part, in the same space as its rest paths (under [frame]).
    """

    def __init__(self, name, color, kind, paths, frame, local, opacity, depth, group, mask, even_odd):
        self.name = name
        self.color = color
        self.kind = kind
        self.paths = paths
        self.frame = frame
        self.local = local
        self.opacity = opacity
        self.depth = depth
        self.group = group
        self.mask = mask
        self.even_odd = even_odd
        # For the writer: the holder the part rides ((name, pivot) or None) and its numbers in this frame (move x,
        # move y, turn, scale x, scale y), so the holder is written as a bone of its own; [kept]: written into the clip
        # even when it never shows there (a face part the app's face layer may show); [switched]: hidden at rest and
        # switched on by the app (the nightcap), so the writer keeps that switch apart from its place in the order.
        self.holder = None
        self.holder_numbers = None
        self.kept = False
        self.switched = False


class Part:
    """What every part has: a [name], a [color], its rest [paths], the [bone] it hangs on (its pivot is the bone's),
    a [depth_bias] added to its measured depth (to settle ties), the [group] it belongs to, the rest paths that [mask]
    it, and the point it measures its depth at ([depth_point], canvas pixels at rest, [x, y, z]; the middle of its
    outline by default)."""

    def __init__(self, name, color, paths, bone, depth_bias=0.0, group=None, mask=None, even_odd=False,
                 local_pivot=None, holder=None, depth_anchor=None, local_chain=None, hidden=False, alpha=1.0,
                 kept=False, switched=False):
        self.name = name
        # A face part (model/face.py) is written into every clip, even one that never shows it.
        self.kept = kept
        # A part the app switches on (the nightcap, model/nightcap.py): hidden at rest, written as if shown, with its
        # own switch (its shape group's opacity) for the app to set.
        self.switched = switched
        # The part's own see-through-ness (1: solid; a tear pool is 0.82), times what the pose gives.
        self.alpha = alpha
        # A hidden part is never seen: it only carries a group (the face's skin carries the eyes).
        self.hidden = hidden
        # Where the depth is measured: (bone name, rest point [x, y, z]); None measures at the part's own middle.
        # Parts that must keep their order (the beak, the mouth, the tongue) share one anchor and differ by bias.
        self.depth_anchor = depth_anchor
        self.color = color
        self.paths = paths
        self.bone = bone
        self.depth_bias = depth_bias
        self.group = group
        self.mask = mask
        self.even_odd = even_odd
        left, top, right, bottom = bounds_of(paths)
        self.center = ((left + right) / 2.0, (top + bottom) / 2.0)
        # The radius of the part (from its middle to its farthest point): used to set how exact its keyframes are.
        self.radius = max(right - left, bottom - top) / 2.0
        # Where its own move turns and scales (the designers' pivot when it differs from the middle).
        if local_pivot is None:
            local_pivot = self.center
        self.local_pivot = local_pivot
        # Its own moves inside its plane, outermost first: (channel name, pivot) for each. A glint moves with its
        # pupil, then on its own: [("pupil_L", pupil pivot), ("glint_L", glint pivot)]. By default the part alone.
        if local_chain is None:
            local_chain = [(name, local_pivot)]
        self.local_chain = local_chain
        # A holder moves several parts together inside their plane (an eye: its white, pupil and lids), with the
        # channels <holder>.x, .y (pixels), .r (degrees), .sx, .sy (scales) about the holder's pivot: (name, (x, y)).
        self.holder = holder

    def holder_numbers(self, pose):
        """The holder's (move x, move y, turn, scale x, scale y) in [pose] (the part must have a holder)."""
        name, pivot = self.holder
        return (pose.get(name + '.x'), pose.get(name + '.y'), pose.get(name + '.r'), pose.get(name + '.sx', 1.0),
                pose.get(name + '.sy', 1.0))

    def holder_affine(self, pose):
        """The holder's move inside the part's plane in [pose] (no move when the part has no holder)."""
        if self.holder is None:
            return IDENTITY_2
        name, pivot = self.holder
        move_x, move_y, turn, scale_x, scale_y = self.holder_numbers(pose)
        about = affine_from_parts(pivot[0] + move_x, pivot[1] + move_y, turn, scale_x, scale_y)
        return affine_multiply(about, affine_translate(-pivot[0], -pivot[1]))

    def local_numbers(self, pose):
        """The part's own moves inside its plane in [pose], outermost first: for each step of its chain, (pivot,
        move x, move y, turn, scale x, scale y), read from the channels <name>.lx, .ly, .lr, .lsx, .lsy."""
        steps = []
        for name, pivot in self.local_chain:
            steps.append((pivot, pose.get(name + '.lx'), pose.get(name + '.ly'), pose.get(name + '.lr'),
                          pose.get(name + '.lsx', 1.0), pose.get(name + '.lsy', 1.0)))
        return steps

    def local_affine(self, pose):
        """The part's own moves inside its plane in [pose], as one affine map: each step scales, turns and moves
        about its pivot, the outermost step last."""
        result = IDENTITY_2
        for pivot, move_x, move_y, turn, scale_x, scale_y in self.local_numbers(pose):
            if move_x == 0 and move_y == 0 and turn == 0 and scale_x == 1 and scale_y == 1:
                continue
            about = affine_from_parts(pivot[0] + move_x, pivot[1] + move_y, turn, scale_x, scale_y)
            result = affine_multiply(result, affine_multiply(about, affine_translate(-pivot[0], -pivot[1])))
        return result

    def frame_bone(self):
        """The bone whose frame the part's frame is measured against when it is written (its own bone)."""
        return self.bone

    def opacity(self, pose):
        """The part's opacity in [pose] (1 unless the pose fades it; 0 for a hidden part)."""
        if self.hidden:
            return 0.0
        return self.alpha * pose.get(self.name + '.o', 1.0)

    def anchored_depth(self, transforms, bones, measured):
        """The part's depth: at its depth anchor when it has one, else [measured]; plus its bias."""
        if self.depth_anchor is None:
            return measured + self.depth_bias
        bone_name, point = self.depth_anchor
        bone = bones[bone_name]
        moved = transforms[bone_name].point([point[0] - bone.pivot[0], point[1] - bone.pivot[1],
                                            point[2] - bone.pivot[2]])
        return moved[2] + self.depth_bias


class Card(Part):
    """A flat piece in the plane z = plane_z + slope_x (x - center_x) + slope_y (y - center_y) at rest (canvas pixels).
    The camera looks along z, so at rest it is exactly the designers' drawing."""

    def __init__(self, name, color, paths, bone, plane_z, slope_x=0.0, slope_y=0.0, **options):
        Part.__init__(self, name, color, paths, bone, **options)
        self.plane_z = plane_z
        self.slope_x = slope_x
        self.slope_y = slope_y

    def rest_point(self, x, y):
        """The 3D rest point of the plane under the screen point (x, y)."""
        z = self.plane_z + self.slope_x * (x - self.center[0]) + self.slope_y * (y - self.center[1])
        return [x, y, z]

    def frame_affine(self, transforms, bones):
        """The affine map from rest canvas pixels to the screen for this plane, in the pose of [transforms]."""
        bone = bones[self.bone]
        transform = transforms[self.bone]
        matrix = transform.matrix
        # A rest point (x, y) is the 3D point (x, y, z(x, y)); relative to the pivot it is linear in x and y.
        # Its screen point is the first two rows of matrix times that, plus the offset.
        column_x = [matrix[0][0] + matrix[0][2] * self.slope_x, matrix[1][0] + matrix[1][2] * self.slope_x]
        column_y = [matrix[0][1] + matrix[0][2] * self.slope_y, matrix[1][1] + matrix[1][2] * self.slope_y]
        # The rest point (0, 0) of the canvas, relative to the pivot.
        origin_z = self.plane_z - self.slope_x * self.center[0] - self.slope_y * self.center[1]
        relative = [-bone.pivot[0], -bone.pivot[1], origin_z - bone.pivot[2]]
        origin = transform.point(relative)
        return (column_x[0], column_y[0], column_x[1], column_y[1], origin[0], origin[1])

    def evaluate(self, transforms, bones, pose):
        bone = bones[self.bone]
        frame = affine_multiply(self.frame_affine(transforms, bones), self.holder_affine(pose))
        middle = self.rest_point(self.center[0], self.center[1])
        depth = transforms[self.bone].point([middle[0] - bone.pivot[0], middle[1] - bone.pivot[1],
                                             middle[2] - bone.pivot[2]])[2]
        item = DrawItem(self.name, self.color, 'affine', self.paths, frame, self.local_affine(pose),
                        self.opacity(pose), self.anchored_depth(transforms, bones, depth), self.group, self.mask,
                        self.even_odd)
        if self.holder is not None:
            item.holder = self.holder
            item.holder_numbers = self.holder_numbers(pose)
        item.kept = self.kept
        return item


class SurfaceDecal(Card):
    """A piece painted on a round [surface] (a Surface): a Card whose plane best fits the surface under its outline.
    [plane_of] names another part whose plane it shares (a pupil shares its eye's plane)."""

    def __init__(self, name, color, paths, bone, surface, plane_of=None, **options):
        Part.__init__(self, name, color, paths, bone, **options)
        if plane_of is not None:
            self.center = plane_of.center
            self.plane_z = plane_of.plane_z
            self.slope_x = plane_of.slope_x
            self.slope_y = plane_of.slope_y
        else:
            self.plane_z, self.slope_x, self.slope_y = surface.fit_plane(paths, self.center)


class Billboard(Part):
    """A piece that looks the same from every side about its bone's vertical axis (straight down the screen at rest):
    it faces the camera, leans with the axis in the screen's plane, and gets shorter along the axis when the axis tips
    toward the viewer, as an ellipsoid does whose width over height is [aspect]. [depth_z] is the z of its middle."""

    def __init__(self, name, color, paths, bone, aspect=1.0, depth_z=0.0, **options):
        Part.__init__(self, name, color, paths, bone, **options)
        self.axis = (0.0, 1.0, 0.0)
        self.aspect = aspect
        self.depth_z = depth_z

    def evaluate(self, transforms, bones, pose):
        bone = bones[self.bone]
        transform = transforms[self.bone]
        axis_3d = transform.vector(list(self.axis))
        side_3d = transform.vector([1.0, 0.0, 0.0])
        axis_length = length_3(axis_3d)
        side_length = length_3(side_3d)
        on_screen = math.sqrt(axis_3d[0] * axis_3d[0] + axis_3d[1] * axis_3d[1])
        if on_screen < 1e-9:
            direction = (0.0, 1.0)
            cosine = 0.0
        else:
            direction = (axis_3d[0] / on_screen, axis_3d[1] / on_screen)
            cosine = min(1.0, on_screen / axis_length)
        sine_squared = max(0.0, 1.0 - cosine * cosine)
        # An ellipsoid tipped toward the viewer looks shorter, but never shorter than it is wide.
        along = axis_length * math.sqrt(cosine * cosine + self.aspect * self.aspect * sine_squared)
        # The axis at rest points down the screen ([0, 1]); the side direction is the axis turned a quarter
        # counter-clockwise on the screen, so at rest it is [1, 0].
        side = (direction[1], -direction[0])
        # Rest offsets from the pivot: dx along the side, dy along the axis.
        a = side[0] * side_length
        c = side[1] * side_length
        b = direction[0] * along
        d = direction[1] * along
        pivot_on_screen = transform.point([0.0, 0.0, 0.0])
        tx = pivot_on_screen[0] - (a * bone.pivot[0] + b * bone.pivot[1])
        ty = pivot_on_screen[1] - (c * bone.pivot[0] + d * bone.pivot[1])
        frame = (a, b, c, d, tx, ty)
        middle = transform.point([self.center[0] - bone.pivot[0], self.center[1] - bone.pivot[1],
                                  self.depth_z - bone.pivot[2]])
        return DrawItem(self.name, self.color, 'affine', self.paths, frame, self.local_affine(pose),
                        self.opacity(pose), self.anchored_depth(transforms, bones, middle[2]), self.group, self.mask,
                        self.even_odd)


class Solid(Part):
    """A small closed 3D shape given by points on bones: [groups] is a list of (bone name, points), each point in
    canvas pixels at rest ([x, y, z]). Points on two bones make a shape that stretches between them (the mouth,
    between the face and the jaw). Every frame its outline is the outline of the projected points, drawn as a smooth
    path of [vertex_count] vertices spread evenly along it, so the path keeps the same number of vertices from frame
    to frame. Its [bone] (for depth) is the bone of the first group."""

    def __init__(self, name, color, groups, vertex_count=16, **options):
        all_points = []
        for bone_name, points in groups:
            all_points.extend(points)
        xs = [p[0] for p in all_points]
        ys = [p[1] for p in all_points]
        box = {'v': [[min(xs), min(ys)], [max(xs), min(ys)], [max(xs), max(ys)], [min(xs), max(ys)]],
               'i': [[0, 0]] * 4, 'o': [[0, 0]] * 4, 'c': True}
        Part.__init__(self, name, color, [box], groups[0][0], **options)
        self.groups = groups
        self.vertex_count = vertex_count
        self.middle_3d = [sum(xs) / len(xs), sum(ys) / len(ys), sum(p[2] for p in all_points) / len(all_points)]

    def evaluate(self, transforms, bones, pose):
        bone = bones[self.bone]
        transform = transforms[self.bone]
        # The frame of the bone's plane (the plane through the pivot that faces the viewer at rest): moves, scales
        # and leans of the bone go in the frame, and the path, kept in that frame, only changes when the solid turns
        # and its outline changes shape.
        matrix = transform.matrix
        pivot = transform.point([0.0, 0.0, 0.0])
        frame = (matrix[0][0], matrix[0][1], matrix[1][0], matrix[1][1],
                 pivot[0] - (matrix[0][0] * bone.pivot[0] + matrix[0][1] * bone.pivot[1]),
                 pivot[1] - (matrix[1][0] * bone.pivot[0] + matrix[1][1] * bone.pivot[1]))
        back = affine_inverse(frame)
        # Every point projected on the screen, then brought back into the frame.
        local_points = []
        for bone_name, points in self.groups:
            point_bone = bones[bone_name]
            point_transform = transforms[bone_name]
            for point in points:
                moved = point_transform.point([point[0] - point_bone.pivot[0], point[1] - point_bone.pivot[1],
                                               point[2] - point_bone.pivot[2]])
                local_points.append(affine_point(back, moved[0], moved[1]))
        hull = convex_hull(local_points)
        middle = transform.point([self.middle_3d[0] - bone.pivot[0], self.middle_3d[1] - bone.pivot[1],
                                  self.middle_3d[2] - bone.pivot[2]])
        center_x = sum(p[0] for p in hull) / len(hull)
        center_y = sum(p[1] for p in hull) / len(hull)
        # Vertices spread evenly along the outline, the first straight below its middle, so each vertex keeps its
        # place over time and long straight sides stay straight.
        start = ray_hit(hull, (center_x, center_y), math.pi / 2)
        samples = even_samples(hull, start, self.vertex_count)
        local_path = smooth_closed_path(samples)
        return DrawItem(self.name, self.color, 'path', [local_path], frame, IDENTITY_2, self.opacity(pose),
                        self.anchored_depth(transforms, bones, middle[2]), self.group, self.mask, self.even_odd)


class Shadow(Part):
    """The shadow on the ground under the [bone] (the root): it follows the root sideways, and shrinks and fades as
    the root rises above the ground ([fade_height] pixels up, it is gone)."""

    def __init__(self, name, color, paths, bone, opacity=0.1, fade_height=420.0, **options):
        Part.__init__(self, name, color, paths, bone, **options)
        self.base_opacity = opacity
        self.fade_height = fade_height

    def evaluate(self, transforms, bones, pose):
        bone = bones[self.bone]
        where = transforms[self.bone].point([0.0, 0.0, 0.0])
        height = max(0.0, bone.pivot[1] - where[1])
        shrink = max(0.25, 1.0 - height / self.fade_height)
        # A clip may set the shadow's size itself (the designers' "shadow_scale"), as a scale of the rest size.
        if 'shadow.s' in pose.values:
            shrink = pose.get('shadow.s')
        center_x, center_y = self.center
        frame = affine_multiply(affine_from_parts(where[0], center_y, 0.0, shrink, shrink),
                                affine_translate(-center_x, -center_y))
        opacity = self.base_opacity * shrink * self.opacity(pose)
        return DrawItem(self.name, self.color, 'affine', self.paths, frame, IDENTITY_2, opacity,
                        1e6 + self.depth_bias, self.group, self.mask, self.even_odd)


class Plane:
    """A plane on a bone that carries imported shapes: z = plane_z + slope_x (x - center x) + slope_y (y - center y)
    at rest, like a Card's. With no [bone] it is the canvas itself (the shapes stay where the designers drew them)."""

    def __init__(self, bone=None, plane_z=0.0, slope_x=0.0, slope_y=0.0, center=(500.0, 500.0)):
        self.bone = bone
        self.card = None
        if bone is not None:
            square = {'v': [[center[0] - 1, center[1] - 1], [center[0] + 1, center[1] - 1],
                            [center[0] + 1, center[1] + 1], [center[0] - 1, center[1] + 1]],
                      'i': [[0, 0]] * 4, 'o': [[0, 0]] * 4, 'c': True}
            self.card = Card('plane', '#000000', [square], bone, plane_z, slope_x, slope_y)

    def frame_affine(self, transforms, bones):
        """The affine map from rest canvas pixels to the screen for this plane."""
        if self.card is None:
            return IDENTITY_2
        return self.card.frame_affine(transforms, bones)

    def depth(self, transforms, bones):
        """The z of the plane's middle in the pose."""
        if self.card is None:
            return 0.0
        bone = bones[self.bone]
        middle = self.card.rest_point(self.card.center[0], self.card.center[1])
        return transforms[self.bone].point([middle[0] - bone.pivot[0], middle[1] - bone.pivot[1],
                                            middle[2] - bone.pivot[2]])[2]


class Imported(Part):
    """A shape of a designers' clip that keeps their motion: a tear, a question mark, a brow, a thought cloud. Its
    motion relative to the designers' layer [parent_layer] (one of their bones; None: the canvas) is carried by the
    3D [plane] that stands for that bone, so it moves with the 3D Gallito. [source] is the designers' clip (it must be
    the clip being baked: the pose names it), [rest_source] their rest file (for where the parent is at rest), [layer]
    the name of their layer. [depth_bias] places it in the drawing order relative to the plane's depth."""

    def __init__(self, name, layer, source, rest_source, parent_layer, plane, **options):
        paths, color = source.local_paths(layer)
        Part.__init__(self, name, color, paths, 'root', **options)
        self.layer = layer
        self.parent_layer = parent_layer
        self.plane = plane
        self.parent_rest = None
        if parent_layer is not None:
            self.parent_rest = rest_source.world(parent_layer, 0.0)[0]
        # The radius on the screen (its paths are in the layer's own units): the largest it gets in the clip.
        from engine.designers import matrix_scale
        largest = 0.0
        frame = 0.0
        while frame <= source.frames:
            largest = max(largest, matrix_scale(source.world(layer, frame)[0]))
            frame += 4.0
        self.radius = self.radius * max(largest, 1e-3)

    def frame_bone(self):
        """The bone of the plane that carries the shape (None: the canvas)."""
        return self.plane.bone

    def evaluate(self, transforms, bones, pose):
        source = pose.source
        frame_number = pose.frame
        world, opacity = source.world(self.layer, frame_number)
        opacity = opacity * source.fill_opacity(self.layer, frame_number)
        relative = world
        if self.parent_layer is not None:
            parent_now = source.world(self.parent_layer, frame_number)[0]
            relative = affine_multiply(self.parent_rest, affine_multiply(affine_inverse(parent_now), world))
        frame = affine_multiply(self.plane.frame_affine(transforms, bones), relative)
        depth = self.anchored_depth(transforms, bones, self.plane.depth(transforms, bones))
        return DrawItem(self.name, self.color, 'affine', self.paths, frame, IDENTITY_2,
                        opacity * self.opacity(pose), depth, self.group, self.mask, self.even_odd)


class Surface:
    """The round body seen from the front: at each height y its cross-section is a circle whose width is the width
    of the designers' body outline there ([outline] paths) around the vertical line x = [center_x]."""

    def __init__(self, outline, center_x):
        self.center_x = center_x
        points = []
        for path in outline:
                points.extend(path_points(path, 24))
        self.points = points
        top = min(p[1] for p in points)
        bottom = max(p[1] for p in points)
        self.top = top
        self.bottom = bottom

    def half_width(self, y):
        """The half width of the body at height y (0 above or below it)."""
        crossings = []
        count = len(self.points)
        for index in range(count):
            x1, y1 = self.points[index]
            x2, y2 = self.points[(index + 1) % count]
            if (y1 - y) * (y2 - y) <= 0 and y1 != y2:
                crossings.append(x1 + (x2 - x1) * (y - y1) / (y2 - y1))
        if len(crossings) < 2:
            return 0.0
        return (max(crossings) - min(crossings)) / 2.0

    def front_z(self, x, y):
        """The z of the body's front surface under the screen point (x, y) (0 at the outline, negative inside)."""
        half = self.half_width(y)
        offset = x - self.center_x
        inside = half * half - offset * offset
        if inside <= 0:
            return 0.0
        return -math.sqrt(inside)

    def fit_plane(self, paths, center):
        """The plane z = z0 + slope_x (x - center x) + slope_y (y - center y) that best fits the surface under the
        outline [paths] (least squares over points of the outline). Gives back (z0, slope_x, slope_y)."""
        rows = []
        for path in paths:
            for x, y in path_points(path, 12):
                rows.append((x - center[0], y - center[1], self.front_z(x, y)))
        # Normal equations of z = z0 + gx dx + gy dy.
        n = float(len(rows))
        sx = sum(r[0] for r in rows)
        sy = sum(r[1] for r in rows)
        sz = sum(r[2] for r in rows)
        sxx = sum(r[0] * r[0] for r in rows)
        syy = sum(r[1] * r[1] for r in rows)
        sxy = sum(r[0] * r[1] for r in rows)
        sxz = sum(r[0] * r[2] for r in rows)
        syz = sum(r[1] * r[2] for r in rows)
        matrix = [[n, sx, sy], [sx, sxx, sxy], [sy, sxy, syy]]
        values = [sz, sxz, syz]
        solution = solve_3(matrix, values)
        return solution[0], solution[1], solution[2]


def solve_3(matrix, values):
    """Solves a 3x3 linear system by Gaussian elimination."""
    rows = [list(matrix[index]) + [values[index]] for index in range(3)]
    for column in range(3):
        best = max(range(column, 3), key=lambda row: abs(rows[row][column]))
        rows[column], rows[best] = rows[best], rows[column]
        pivot = rows[column][column]
        if abs(pivot) < 1e-12:
            continue
        for row in range(3):
            if row != column:
                factor = rows[row][column] / pivot
                for k in range(4):
                    rows[row][k] -= factor * rows[column][k]
    result = []
    for index in range(3):
        if abs(rows[index][index]) < 1e-12:
            result.append(0.0)
        else:
            result.append(rows[index][3] / rows[index][index])
    return result
