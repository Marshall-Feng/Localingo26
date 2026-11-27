"""Geometry: 3D rotations and transforms, 2D affine maps, and 2D cubic paths.

What this file does: it holds the small amount of math the pipeline needs. 3D points are lists [x, y, z] in canvas
pixels: x to the right, y down (as on the screen) and z away from the viewer, so a smaller z is nearer. A 3x3 matrix is
a list of three rows. A 2D affine map is a tuple (a, b, c, d, tx, ty) that sends (x, y) to (a x + b y + tx,
c x + d y + ty). A path is a dict {"v": vertices, "i": in tangents, "o": out tangents, "c": closed}, the way the
designers' Lottie files write cubic paths (tangents relative to their vertex).

How it fits: the rig (rig.py) builds 3D transforms with it, the parts (parts.py) project shapes with it, and the
writer (lottie_writer.py) splits affine maps into rotations and scales with it.
"""
import math

IDENTITY_3 = [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]]
IDENTITY_2 = (1.0, 0.0, 0.0, 1.0, 0.0, 0.0)


# ---------------------------------------------------------------------------------------------------------------------
# 3D

def rotation_x(degrees):
    """Rotation about the x axis. A positive angle brings the top (smaller y) toward the viewer: a nod forward."""
    cos = math.cos(math.radians(degrees))
    sin = math.sin(math.radians(degrees))
    return [[1.0, 0.0, 0.0], [0.0, cos, -sin], [0.0, sin, cos]]


def rotation_y(degrees):
    """Rotation about the vertical axis. A positive angle brings the right side (larger x) toward the viewer, so a
    character turns to face the left of the screen."""
    cos = math.cos(math.radians(degrees))
    sin = math.sin(math.radians(degrees))
    return [[cos, 0.0, sin], [0.0, 1.0, 0.0], [-sin, 0.0, cos]]


def rotation_z(degrees):
    """Rotation in the plane of the screen. A positive angle turns clockwise on the screen (as in the Lottie files)."""
    cos = math.cos(math.radians(degrees))
    sin = math.sin(math.radians(degrees))
    return [[cos, -sin, 0.0], [sin, cos, 0.0], [0.0, 0.0, 1.0]]


def multiply_3(first, second):
    """The matrix that applies [second] first, then [first]."""
    result = []
    for row in range(3):
        values = []
        for column in range(3):
            total = 0.0
            for k in range(3):
                total += first[row][k] * second[k][column]
            values.append(total)
        result.append(values)
    return result


def apply_3(matrix, vector):
    """The vector carried by a 3x3 matrix."""
    return [matrix[0][0] * vector[0] + matrix[0][1] * vector[1] + matrix[0][2] * vector[2],
            matrix[1][0] * vector[0] + matrix[1][1] * vector[1] + matrix[1][2] * vector[2],
            matrix[2][0] * vector[0] + matrix[2][1] * vector[1] + matrix[2][2] * vector[2]]


def scale_3(x, y, z):
    """A scale along the three axes."""
    return [[x, 0.0, 0.0], [0.0, y, 0.0], [0.0, 0.0, z]]


def length_3(vector):
    """The length of a 3D vector."""
    return math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2])


class Transform3:
    """A 3D transform: a 3x3 [matrix] (rotation and scale) and an [offset]. It sends a point p to matrix p + offset."""

    def __init__(self, matrix, offset):
        self.matrix = matrix
        self.offset = offset

    def point(self, vector):
        """The point carried by this transform."""
        moved = apply_3(self.matrix, vector)
        return [moved[0] + self.offset[0], moved[1] + self.offset[1], moved[2] + self.offset[2]]

    def vector(self, vector):
        """The direction carried by this transform (no offset)."""
        return apply_3(self.matrix, vector)

    def then_local(self, matrix, offset):
        """This transform followed, inside it, by a local transform (matrix, offset): parent times child."""
        new_matrix = multiply_3(self.matrix, matrix)
        new_offset = self.point(offset)
        return Transform3(new_matrix, new_offset)


# ---------------------------------------------------------------------------------------------------------------------
# 2D affine maps

def affine_multiply(first, second):
    """The affine map that applies [second] first, then [first]."""
    a1, b1, c1, d1, x1, y1 = first
    a2, b2, c2, d2, x2, y2 = second
    return (a1 * a2 + b1 * c2, a1 * b2 + b1 * d2, c1 * a2 + d1 * c2, c1 * b2 + d1 * d2,
            a1 * x2 + b1 * y2 + x1, c1 * x2 + d1 * y2 + y1)


def affine_inverse(affine):
    """The inverse affine map (the map must not be flat)."""
    a, b, c, d, tx, ty = affine
    determinant = a * d - b * c
    if abs(determinant) < 1e-12:
        determinant = 1e-12
    return (d / determinant, -b / determinant, -c / determinant, a / determinant,
            (b * ty - d * tx) / determinant, (c * tx - a * ty) / determinant)


def affine_point(affine, x, y):
    """The point (x, y) carried by an affine map."""
    a, b, c, d, tx, ty = affine
    return (a * x + b * y + tx, c * x + d * y + ty)


def affine_translate(x, y):
    """The affine map that moves by (x, y)."""
    return (1.0, 0.0, 0.0, 1.0, x, y)


def affine_from_parts(x, y, rotation, scale_x, scale_y):
    """The affine map T(x, y) R(rotation) S(scale_x, scale_y), rotation in degrees clockwise on the screen."""
    cos = math.cos(math.radians(rotation))
    sin = math.sin(math.radians(rotation))
    return (cos * scale_x, -sin * scale_y, sin * scale_x, cos * scale_y, x, y)


# ---------------------------------------------------------------------------------------------------------------------
# 2D paths

def carry_path(path, affine):
    """A path carried by an affine map (vertices moved, tangents turned and scaled)."""
    a, b, c, d, tx, ty = affine
    vertices = []
    ins = []
    outs = []
    for point in path['v']:
        vertices.append([a * point[0] + b * point[1] + tx, c * point[0] + d * point[1] + ty])
    for tangent in path['i']:
        ins.append([a * tangent[0] + b * tangent[1], c * tangent[0] + d * tangent[1]])
    for tangent in path['o']:
        outs.append([a * tangent[0] + b * tangent[1], c * tangent[0] + d * tangent[1]])
    return {'v': vertices, 'i': ins, 'o': outs, 'c': path['c']}


def path_points(path, steps_per_segment=8):
    """Points along a path, [steps_per_segment] per cubic segment, as (x, y) tuples."""
    vertices = path['v']
    count = len(vertices)
    segments = count if path['c'] else count - 1
    points = []
    for segment in range(segments):
        following = (segment + 1) % count
        start = vertices[segment]
        control_1 = (start[0] + path['o'][segment][0], start[1] + path['o'][segment][1])
        end = vertices[following]
        control_2 = (end[0] + path['i'][following][0], end[1] + path['i'][following][1])
        for step in range(steps_per_segment):
            t = step / steps_per_segment
            u = 1 - t
            x = u * u * u * start[0] + 3 * u * u * t * control_1[0] + 3 * u * t * t * control_2[0] + t * t * t * end[0]
            y = u * u * u * start[1] + 3 * u * u * t * control_1[1] + 3 * u * t * t * control_2[1] + t * t * t * end[1]
            points.append((x, y))
    if not path['c']:
        points.append((vertices[-1][0], vertices[-1][1]))
    return points


def bounds_of(paths):
    """The box (left, top, right, bottom) around a list of paths, measured along the curves."""
    xs = []
    ys = []
    for path in paths:
        for point in path_points(path):
            xs.append(point[0])
            ys.append(point[1])
    return (min(xs), min(ys), max(xs), max(ys))


def convex_hull(points):
    """The convex hull of 2D points, counter-clockwise in math terms (clockwise on a y-down screen)."""
    unique = sorted(set(points))
    if len(unique) <= 2:
        return unique

    def cross(origin, first, second):
        return (first[0] - origin[0]) * (second[1] - origin[1]) - (first[1] - origin[1]) * (second[0] - origin[0])

    lower = []
    for point in unique:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], point) <= 0:
            lower.pop()
        lower.append(point)
    upper = []
    for point in reversed(unique):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], point) <= 0:
            upper.pop()
        upper.append(point)
    return lower[:-1] + upper[:-1]


def ray_hit(polygon, center, angle):
    """Where a ray from [center] at [angle] (radians) leaves a convex [polygon]: the farthest crossing."""
    direction_x = math.cos(angle)
    direction_y = math.sin(angle)
    best = None
    count = len(polygon)
    for index in range(count):
        start = polygon[index]
        end = polygon[(index + 1) % count]
        edge_x = end[0] - start[0]
        edge_y = end[1] - start[1]
        denominator = direction_x * edge_y - direction_y * edge_x
        if abs(denominator) < 1e-12:
            continue
        offset_x = start[0] - center[0]
        offset_y = start[1] - center[1]
        distance = (offset_x * edge_y - offset_y * edge_x) / denominator
        along = (offset_x * direction_y - offset_y * direction_x) / denominator
        if distance >= 0 and -1e-9 <= along <= 1 + 1e-9:
            if best is None or distance > best:
                best = distance
    if best is None:
        best = 0.0
    return (center[0] + direction_x * best, center[1] + direction_y * best)


def even_samples(polygon, start, count):
    """[count] points spread evenly along the edge of a closed [polygon], the first at [start] (a point on its edge),
    going round in the polygon's own order. Spread by length along the edge, they keep long straight sides straight
    (points spread by angle bunch up at the ends of a long shape)."""
    corners = len(polygon)
    # The edge that holds the start: the one the start is nearest to.
    best_edge = 0
    best_distance = None
    for index in range(corners):
        first = polygon[index]
        second = polygon[(index + 1) % corners]
        distance = distance_to_segment(start, first, second)
        if best_distance is None or distance < best_distance:
            best_distance = distance
            best_edge = index
    # The edge walked from the start: the start, then the corners after it, back to the start.
    walk = [start]
    for step in range(1, corners + 1):
        walk.append(polygon[(best_edge + step) % corners])
    walk.append(start)
    lengths = []
    total = 0.0
    for index in range(len(walk) - 1):
        length = math.hypot(walk[index + 1][0] - walk[index][0], walk[index + 1][1] - walk[index][1])
        lengths.append(length)
        total += length
    samples = []
    segment = 0
    walked = 0.0
    for index in range(count):
        wanted = total * index / count
        while segment < len(lengths) - 1 and walked + lengths[segment] < wanted:
            walked += lengths[segment]
            segment += 1
        part = 0.0
        if lengths[segment] > 1e-12:
            part = (wanted - walked) / lengths[segment]
        first = walk[segment]
        second = walk[segment + 1]
        samples.append((first[0] + (second[0] - first[0]) * part, first[1] + (second[1] - first[1]) * part))
    return samples


def distance_to_segment(point, first, second):
    """The distance from [point] to the segment from [first] to [second]."""
    edge_x = second[0] - first[0]
    edge_y = second[1] - first[1]
    length_squared = edge_x * edge_x + edge_y * edge_y
    if length_squared < 1e-12:
        return math.hypot(point[0] - first[0], point[1] - first[1])
    along = ((point[0] - first[0]) * edge_x + (point[1] - first[1]) * edge_y) / length_squared
    along = max(0.0, min(1.0, along))
    return math.hypot(point[0] - first[0] - along * edge_x, point[1] - first[1] - along * edge_y)


def smooth_closed_path(points, tension=1.0):
    """A smooth closed cubic path through [points] (a Catmull-Rom curve): one vertex per point."""
    count = len(points)
    vertices = []
    ins = []
    outs = []
    for index in range(count):
        before = points[(index - 1) % count]
        after = points[(index + 1) % count]
        tangent_x = (after[0] - before[0]) / 6.0 * tension
        tangent_y = (after[1] - before[1]) / 6.0 * tension
        vertices.append([points[index][0], points[index][1]])
        ins.append([-tangent_x, -tangent_y])
        outs.append([tangent_x, tangent_y])
    return {'v': vertices, 'i': ins, 'o': outs, 'c': True}
