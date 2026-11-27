"""Gallito in 3D: his bones and his parts.

What this file does: it builds the 3D model of Gallito from the designers' rest drawing (designers_rest.json, canvas
pixels of their 1000 x 1000 full-body file). Every bone turns about the pivot the designers used, and every part keeps
the designers' outline and color, so the rest pose is their drawing. Depth comes from the 3D placement: the body is a
round egg (each horizontal slice is a circle as wide as the drawing), the eyes and belly are painted on it, the wings
lie against its sides, the tail and comb sit behind it, the beak sticks out of the face.

The bones, parents first: camera (moves the whole picture) > root (where he stands) > approach (leans him toward the
viewer) > body > face (slides and turns the eyes and beak on the round body) > beak_top, jaw, mouth (the mouth's top
edge: it widens with the lower beak), wattles; the body also carries the comb (as in the designers' rig: the face
slides under it), the wings and the tail (and its three feathers); the root carries the legs and feet.

Names: "L" and "R" are the left and right of the screen, as in the designers' files (so wing_L is on the left of the
screen, which is Gallito's right wing).

How it fits: build() is called by build.py for each clip; frame.py evaluates the parts in a pose.
"""
import json
import math
import os

from engine.geometry import affine_from_parts, affine_multiply, affine_translate, bounds_of, carry_path
from engine.parts import Billboard, Card, Imported, Plane, Shadow, Solid, Surface, SurfaceDecal
from engine.rig import Bone, Pose
from model import face, nightcap

HERE = os.path.dirname(os.path.abspath(__file__))

# The vertical axis of the body: x of its middle, in canvas pixels.
BODY_CENTER_X = 500.0

# The parts that are hidden at rest (the designers show them only in some moods).
HIDDEN_AT_REST = ['closed_L', 'closed_R', 'arch_L', 'arch_R', 'wing_R_curl1', 'wing_R_curl2']


def designers_shapes():
    """The designers' rest shapes by short name ("body_base", "wing_L_front", ...): (color, paths)."""
    with open(os.path.join(HERE, 'designers_rest.json')) as handle:
        data = json.load(handle)
    shapes = {}
    for shape in data['shapes']:
        short = shape['name'].split('>')[-1]
        if short not in shapes:
            shapes[short] = (shape['color'], shape['paths'])
    return shapes


def ring(center_x, center_y, z, radius_x, radius_y, count=16, tilt_z=0.0):
    """Points of an ellipse facing the viewer: [count] points around (center_x, center_y) at depth z. [tilt_z] moves
    the points nearer (negative) or farther with their height, to slope the ring."""
    points = []
    for index in range(count):
        angle = 2 * math.pi * index / count
        x = center_x + radius_x * math.cos(angle)
        y = center_y + radius_y * math.sin(angle)
        points.append([x, y, z + tilt_z * math.sin(angle)])
    return points


def ball(center_x, center_y, z, radius, count=12):
    """Points around a small ball (three rings), for a rounded tip."""
    points = []
    for index in range(count):
        angle = 2 * math.pi * index / count
        points.append([center_x + radius * math.cos(angle), center_y + radius * math.sin(angle), z])
        points.append([center_x + radius * math.cos(angle), center_y, z + radius * math.sin(angle)])
        points.append([center_x, center_y + radius * math.cos(angle), z + radius * math.sin(angle)])
    return points


def extended_down(paths, below, distance):
    """The paths with every vertex lower than [below] (a larger y) moved [distance] pixels further down: a hidden base
    for a piece whose bottom is behind the body at rest (the comb), so no edge shows when Gallito turns."""
    result = []
    for path in paths:
        vertices = []
        for point in path['v']:
            if point[1] > below:
                vertices.append([point[0], point[1] + distance])
            else:
                vertices.append([point[0], point[1]])
        result.append({'v': vertices, 'i': path['i'], 'o': path['o'], 'c': path['c']})
    return result


def grown_paths(paths, factor):
    """The paths scaled by [factor] about the middle of their box."""
    left, top, right, bottom = bounds_of(paths)
    center_x = (left + right) / 2.0
    center_y = (top + bottom) / 2.0
    affine = affine_multiply(affine_from_parts(center_x, center_y, 0.0, factor, factor),
                             affine_translate(-center_x, -center_y))
    return [carry_path(path, affine) for path in paths]


def rest_sad_shapes(layer, group, rest_source):
    """Shapes only the designers' sad file has (the tear pools below the eyes, a second glint), at rest, in the rest
    pose's canvas pixels: that file frames Gallito closer, so its shapes are carried back by the change between its
    framing and the rest one. Gives back (list of (paths, color, opacity), the lowest first; the group's pivot)."""
    from engine.designers import DesignersClip
    from engine.geometry import affine_inverse, affine_point
    sad = DesignersClip('emotion_sad_start')
    found, pivot = sad.group_shapes(layer, group)
    back = affine_multiply(rest_source.world('char', 0.0)[0], affine_inverse(sad.world('char', 0.0)[0]))
    carried = []
    for paths, color, opacity in found:
        carried.append(([carry_path(path, back) for path in paths], color, opacity))
    return carried, affine_point(back, pivot[0], pivot[1])


def rest_pose():
    """The rest pose: the designers' first frame. Only the hidden shapes need a value, the face parts (hidden, or
    at scale 0: model/face.py) and the nightcap (hidden: model/nightcap.py)."""
    pose = Pose()
    for name in HIDDEN_AT_REST:
        pose.set(name + '.o', 0.0)
    for channel, value in face.REST_VALUES.items():
        pose.set(channel, value)
    for name in nightcap.NIGHTCAP_PARTS:
        pose.set(name + '.o', 0.0)
    return pose


class Model:
    """Gallito's [bones] (parents first) and [parts]; [bones_by_name] for lookups; [surface] is his round body;
    [attach_points]: name -> (bone, rest point [x, y, z]), the places a carried object can be pinned to."""

    def __init__(self, bones, parts, surface, attach_points=None):
        self.bones = bones
        self.parts = parts
        self.surface = surface
        if attach_points is None:
            attach_points = {}
        self.attach_points = attach_points
        self.bones_by_name = {}
        for bone in bones:
            self.bones_by_name[bone.name] = bone


def build(in_disc=False, source=None, rest_source=None, imports=(), depths=None, carry=None):
    """Builds the model.

    - [in_disc]: for the avatar clips: the avatar rig's second lower lids are in. (Every clip has his legs and his
      ground shadow, also those the designers drew without them, the avatar files and the close-ups: on the living
      stage he always stands on a card.)
    - [imports]: names of the designers' layers to bring in from [source] (their clip being rebuilt) as flat shapes
      that keep their motion (a brow, a question mark, a tear), with [rest_source] their rest file;
    - [depths]: for imported shapes, layer name -> (bone, rest point, bias): where they measure their depth instead;
    - [carry]: for imported shapes, layer name -> our bone that carries them instead of the one their designers' bone
      says (a question mark floating by the head rides the body, so it turns with him).
    """
    shapes = designers_shapes()
    body_color, body_paths = shapes['body_base']
    surface = Surface(body_paths, BODY_CENTER_X)

    # The depth of the body's front surface under the shoulders (where the wings lie) and at the beak.
    shoulder_z = surface.front_z(344.0, 630.0) + 8.0
    face_front_z = surface.front_z(500.0, 590.0)

    bones = [
        Bone('camera', None, [500.0, 600.0, 0.0]),
        Bone('root', 'camera', [500.0, 930.0, 0.0]),
        Bone('approach', 'root', [500.0, 736.2, 0.0]),
        Bone('body', 'approach', [500.0, 852.0, 0.0]),
        Bone('face', 'body', [500.0, 560.0, 0.0]),
        Bone('beak_top', 'face', [500.0, 575.0, face_front_z]),
        Bone('jaw', 'face', [500.0, 591.0, face_front_z - 4.0]),
        Bone('mouth', 'face', [500.0, 586.0, face_front_z - 8.0]),
        Bone('comb', 'body', [514.0, 423.0, 6.0]),
        Bone('wattles', 'face', [501.0, 600.0, face_front_z - 6.0]),
        Bone('wing_L', 'body', [344.0, 630.0, shoulder_z], order='yzx'),
        Bone('wing_R', 'body', [656.0, 630.0, shoulder_z], order='yzx'),
        Bone('tail', 'body', [644.0, 695.0, 50.0]),
        Bone('tail_1', 'tail', [644.0, 675.0, 58.0]),
        Bone('tail_2', 'tail', [647.0, 714.0, 54.0]),
        Bone('tail_3', 'tail', [644.0, 748.0, 50.0]),
        Bone('leg_L', 'root', [454.0, 821.0, 12.0]),
        Bone('leg_R', 'root', [546.0, 821.0, 12.0]),
        Bone('foot_L', 'leg_L', [453.0, 902.0, 12.0]),
        Bone('foot_R', 'leg_R', [547.0, 902.0, 12.0]),
    ]
    parts = []

    # The shadow and the legs, behind everything else, in every clip (his disc, where there is one, hides them).
    color, paths = shapes['shadow']
    parts.append(Shadow('shadow', color, paths, 'root'))
    for side in ('L', 'R'):
        color, paths = shapes['shin_' + side]
        parts.append(Billboard('shin_' + side, color, paths, 'leg_' + side, aspect=0.3, depth_z=12.0))
        color, paths = shapes['foot_' + side]
        parts.append(Card('foot_' + side, color, paths, 'foot_' + side, plane_z=6.0))

    # The tail feathers and the comb, behind the body. Their order is fixed: the feathers share the tail's depth (one
    # step apart, the lowest feather in front) and the comb is measured at the body's middle, just behind it.
    tail_anchor = ('tail', [644.0, 695.0, 50.0])
    for index, plane_z in ((1, 62.0), (2, 56.0), (3, 50.0)):
        color, paths = shapes['tail_%d' % index]
        parts.append(Card('tail_%d' % index, color, paths, 'tail_%d' % index, plane_z=plane_z,
                          depth_anchor=tail_anchor, depth_bias=4.0 - index))
    color, paths = shapes['comb']
    parts.append(Card('comb', color, extended_down(paths, 400.0, 40.0), 'comb', plane_z=6.0,
                      depth_anchor=('body', [500.0, 620.0, 0.0]), depth_bias=5.0))

    # The body: an egg seen from any side about its vertical axis.
    parts.append(Billboard('body_base', body_color, body_paths, 'body', aspect=376.0 / 464.0, depth_z=0.0))

    # The body's front: the belly, painted on the body and clipped by its outline (group "front").
    color, paths = shapes['belly']
    parts.append(SurfaceDecal('belly', color, paths, 'body', surface, group='front', depth_bias=0.0,
                              local_pivot=(500.0, 753.9)))
    # The face's skin: an unseen copy of the body's outline at the depth of his face. It carries the eyes (group
    # "face"), so they are drawn over his left wing and under his right wing and his beak, as the designers layered
    # them (his left wing wipes a tear behind his eye); wings that come forward over his face (sad) cover them.
    parts.append(Billboard('face_skin', body_color, body_paths, 'body', aspect=376.0 / 464.0, depth_z=0.0,
                           depth_anchor=('body', [500.0, 540.0, FACE_SKIN_Z]), hidden=True))
    order = 1.0
    for side in ('L', 'R'):
        mirror = 1.0 if side == 'L' else -1.0
        # The eye's holder squashes or moves the whole eye; the designers' pivots of the eye, the lid's turn and
        # the pupil's scale (mirrored for the right eye).
        eye_pivot = (500.0 - 69.0 * mirror, 539.0)
        lid_pivot = (500.0 - 69.4 * mirror, 522.7)
        pupil_pivot = (500.0 - 65.3 * mirror, 544.4)
        holder = ('eye_' + side, eye_pivot)
        sclera_color, sclera_paths = shapes['sclera_' + side]
        sclera = SurfaceDecal('sclera_' + side, sclera_color, sclera_paths, 'face', surface, group='face',
                              depth_bias=order, holder=holder)
        parts.append(sclera)
        # The lids are the body's color: their clip is the eye's white grown a little, so they cover its soft edge.
        grown = grown_paths(sclera_paths, 1.03)
        glint_color, glint_paths = shapes['glint_' + side]
        glint_left, glint_top, glint_right, glint_bottom = bounds_of(glint_paths)
        glint_pivot = ((glint_left + glint_right) / 2.0, (glint_top + glint_bottom) / 2.0)
        layered = [
            ('pupil_' + side, sclera_paths, [('pupil_' + side, pupil_pivot)]),
            ('glint_' + side, sclera_paths, [('pupil_' + side, pupil_pivot), ('glint_' + side, glint_pivot)]),
            ('lid_' + side, grown, [('lid_' + side, lid_pivot)]),
            ('lowlid_' + side, grown, None),
        ]
        if in_disc:
            layered.append(('lowlid2_' + side, grown, None))
        layered.append(('closed_' + side, None, None))
        layered.append(('arch_' + side, None, None))
        for name, mask, chain in layered:
            order += 0.01
            color, paths = shapes[name]
            parts.append(SurfaceDecal(name, color, paths, 'face', surface, plane_of=sclera, group='face',
                                      mask=mask, depth_bias=order, holder=holder, local_chain=chain))
        # The sad moods' eyes have a second, small glint that moves with the pupil.
        if source is not None and source.has('eyeball_' + side) and source.property_of('eyeball_' + side,
                                                                                       'glint2_' + side, 'p'):
            glint_shapes, unused = rest_sad_shapes('eyeball_' + side, 'glint2_' + side, rest_source)
            for paths, color, opacity in glint_shapes:
                order += 0.01
                parts.append(SurfaceDecal('glint2_' + side, color, paths, 'face', surface, plane_of=sclera,
                                          group='face', mask=sclera_paths, depth_bias=order, holder=holder,
                                          local_chain=[('pupil_' + side, pupil_pivot)]))
        # The sad moods' tears pool up from below the eye: inside the lower lid's move, clipped by the eye's white.
        if source is not None and source.has('lids_' + side) and source.property_of('lids_' + side,
                                                                                    'pool_%s_move' % side, 'p'):
            lowlid_part = None
            for part in parts:
                if part.name == 'lowlid_' + side:
                    lowlid_part = part
            pool_shapes, pool_pivot = rest_sad_shapes('lids_' + side, 'pool_%s_scale' % side, rest_source)
            for index, (paths, color, opacity) in enumerate(pool_shapes):
                order += 0.01
                chain = [('lowlid_' + side, lowlid_part.local_pivot), ('pool_' + side, pool_pivot)]
                parts.append(SurfaceDecal('pool_%s_%d' % (side, index), color, paths, 'face', surface,
                                          plane_of=sclera, group='face', mask=sclera_paths, depth_bias=order,
                                          holder=holder, local_chain=chain, alpha=opacity))
        order += 1.0

    # The wings, lying against the body's sides, in front of it. The right wing has the designers' two curled shapes
    # (a wing cupped at the ear), shown instead of its rest shape in some moods.
    color, paths = shapes['wing_L_front']
    parts.append(Card('wing_L', color, paths, 'wing_L', plane_z=shoulder_z))
    wing_anchor = ('wing_R', [656.0, 700.0, shoulder_z])
    for name, shape_name in (('wing_R', 'wing_R_rest'), ('wing_R_curl1', 'wing_R_curl1'),
                             ('wing_R_curl2', 'wing_R_curl2')):
        color, paths = shapes[shape_name]
        parts.append(Card(name, color, paths, 'wing_R', plane_z=shoulder_z, depth_anchor=wing_anchor,
                          depth_bias=WING_R_NEARER))

    # The beak: two small solids out of the face, the mouth and tongue inside them, and the wattles under them. They
    # keep their order whatever the turn: one depth anchor, a step of bias each.
    beak_z = face_front_z
    upper_points = (ring(500.0, 574.0, beak_z + 6.0, 38.0, 13.0, 20, tilt_z=-4.0)
                    + ring(500.0, 590.0, beak_z - 20.0, 27.0, 9.0, 16)
                    + ball(500.0, 607.0, beak_z - 36.0, 6.0))
    # The lower beak is a small bowl: wide at its top edge, rounded below.
    lower_points = (ring(500.0, 600.0, beak_z + 2.0, 23.0, 6.0, 16)
                    + ring(500.0, 610.0, beak_z - 8.0, 20.0, 5.0, 12)
                    + ball(500.0, 616.0, beak_z - 14.0, 10.0))
    # The mouth's top edge is under the upper beak and its bottom edge on the jaw, so it opens as the jaw drops. Both
    # edges are as wide as the designers' mouth and widen together with the lower beak, so the open mouth is a box with
    # straight sides between the two beaks, as they drew it. The tongue lies on the jaw just above the lower beak's
    # edge, so it shows when the mouth is open.
    mouth_top = ring(500.0, 586.0, beak_z - 8.0, 21.0, 6.0, 12)
    mouth_bottom = ring(500.0, 600.0, beak_z - 8.0, 21.0, 6.0, 12)
    tongue_points = ring(500.0, 590.0, beak_z - 10.0, 15.0, 8.0, 12)
    anchor = ('face', [500.0, 590.0, beak_z - 10.0])
    color, paths = shapes['wattles']
    parts.append(Card('wattles', color, paths, 'wattles', plane_z=beak_z - 8.0, depth_anchor=anchor, depth_bias=0.0))
    parts.append(Solid('mouth', shapes['mouth'][0], [('mouth', mouth_top), ('jaw', mouth_bottom)],
                       vertex_count=16, depth_anchor=anchor, depth_bias=-1.0))
    parts.append(Solid('tongue', shapes['tongue'][0], [('jaw', tongue_points)], vertex_count=10, depth_anchor=anchor,
                       depth_bias=-2.0))
    parts.append(Solid('beak_lower', shapes['beak_front_lower'][0], [('jaw', lower_points)], vertex_count=12,
                       depth_anchor=anchor, depth_bias=-3.0))
    parts.append(Solid('beak_upper', shapes['beak_front_upper'][0], [('beak_top', upper_points)], vertex_count=14,
                       depth_anchor=anchor, depth_bias=-4.0))

    # Shapes brought in from the designers' clip, each carried by the 3D plane that stands for its designers' bone. The
    # planes are the same for every clip (fitted to the face under the eyes, or to the body under the belly), so a
    # shape does not jump where a start, a loop and an end join.
    planes = {
        'face': surface.fit_plane(shapes['sclera_L'][1] + shapes['sclera_R'][1], (500.0, 539.0)) + ((500.0, 539.0),),
        'body': surface.fit_plane(shapes['belly'][1], (500.0, 751.0)) + ((500.0, 751.0),),
    }

    # The face rig's parts (model/face.py): brows on the face's plane, blush on each eye's, the cheeks' pouches.
    eye_planes = {}
    for part in parts:
        if part.name in ('sclera_L', 'sclera_R'):
            eye_planes[part.name[-1]] = part
    face.add_face_parts(parts, shapes, surface, planes['face'], FACE_SKIN_Z, eye_planes)
    for layer in imports:
        carrier_override = None
        if carry is not None and layer in carry:
            carrier_override = carry[layer]
        part = imported_part(layer, source, rest_source, planes, shoulder_z, carrier_override, face_front_z)
        if depths is not None and layer in depths:
            bone, point, bias = depths[layer]
            part.depth_anchor = (bone, point)
            part.depth_bias = bias
        parts.append(part)

    # The attach points: where a carried object can be pinned (a later feature: Gallito carries a button). Every clip
    # writes them as null layers named attach_<name>; the app reads them with RigEvaluator.attachPoint.
    attach_points = {
        'beak': ('beak_top', [504.0, 612.0, beak_z - 36.0]),
        'wing_L_tip': ('wing_L', [338.0, 798.0, shoulder_z]),
        'wing_R_tip': ('wing_R', [662.0, 798.0, shoulder_z]),
        'foot_L': ('foot_L', [449.0, 940.0, 6.0]),
        'foot_R': ('foot_R', [551.0, 940.0, 6.0]),
    }
    # The nightcap (model/nightcap.py): on his head in every clip, hidden at rest; the app shows it late at night.
    nightcap.add_nightcap(bones, parts)
    return Model(bones, parts, surface, attach_points)


# Which 3D bone carries a designers' bone, for imported shapes: their bone name -> (our bone, where its plane is).
# "surface": the plane fits the body's front under the shape; "shoulder": the wing's plane; a number: a flat plane at
# that depth. A shape under none of them stays on the canvas, where the designers drew it.
CARRIERS = {
    'face_move': ('face', 'surface'),
    'body_scale': ('body', 'surface'),
    'body_lean': ('body', 'surface'),
    'approach': ('approach', 0.0),
    'root_move': ('root', 0.0),
    'wingR_scale': ('wing_R', 'shoulder'),
    'wingR_rot': ('wing_R', 'shoulder'),
    'wingL_front_rot': ('wing_L', 'shoulder'),
}

# The depth of the face's skin, which carries the eyes (canvas pixels at rest; the beak stands out at about -194, the
# wings at rest lie at about -76 to -105).
FACE_SKIN_Z = -170.0

# How much nearer than its shoulder the right wing is drawn: the designers draw it over his face and beak.
WING_R_NEARER = -220.0

# For a shape carried by one of our bones on request (build()'s [carry]): the designers' layer for that bone.
OVERRIDE_PARENTS = {'body': 'body_scale', 'face': 'face_move'}

# Where each kind of imported shape sits in the drawing order, relative to its plane (negative is nearer).
IMPORT_DEPTH = {'face': -20.0, 'body': -40.0, 'canvas': -400.0}


def imported_part(layer, source, rest_source, planes, shoulder_z, carrier_override=None, front_z=0.0):
    """A designers' layer brought in as a flat shape: the nearest of their bones above it that we carry decides the
    plane it rides on; with none, it stays on the canvas where they drew it, in front of Gallito. Imported shapes keep
    the designers' order among themselves (a drop's highlight stays on the drop): a tiny depth step per place in their
    layer list."""
    order_step = 0.01 * source.layer_lists[layer].index(source.layers[layer])
    if carrier_override is None:
        part = imported_part_on_plane(layer, source, rest_source, planes, shoulder_z)
    else:
        # Carried by our bone [carrier_override] on a plane facing the viewer at the face's front. Its motion is the
        # designers' motion relative to their layer for that bone, so it moves with our bone, 3D turns included; it
        # stays in front of him, where the designers drew it.
        parent_layer = OVERRIDE_PARENTS[carrier_override]
        plane = Plane(carrier_override, front_z, 0.0, 0.0, (500.0, 500.0))
        part = Imported(layer, layer, source, rest_source, parent_layer, plane, depth_bias=IMPORT_DEPTH['canvas'],
                        depth_anchor=(carrier_override, DEPTH_POINTS.get(carrier_override, [500.0, 600.0, 0.0])))
    part.depth_bias += order_step
    return part


def imported_part_on_plane(layer, source, rest_source, planes, shoulder_z):
    """The imported shape of imported_part(), on the plane of its nearest carried bone."""
    parent_name = None
    carrier = None
    current = source.layers[layer]
    while True:
        parent_index = current.get('parent')
        if parent_index is None:
            break
        parents = [item for item in source.layer_lists[layer] if item['ind'] == parent_index]
        if not parents:
            break
        current = parents[0]
        if current['nm'] in CARRIERS:
            parent_name = current['nm']
            carrier = CARRIERS[current['nm']]
            break
    if carrier is None:
        from model.retarget import drops_close_up
        if drops_close_up(source, rest_source):
            # The close-up is left out: a shape the designers drew on their canvas (a thought bubble, sparks) is
            # carried back to the rest framing with Gallito, on the camera bone.
            plane = Plane('camera', 0.0, 0.0, 0.0, (500.0, 500.0))
            return Imported(layer, layer, source, rest_source, 'char', plane, depth_bias=IMPORT_DEPTH['canvas'])
        return Imported(layer, layer, source, rest_source, None, Plane(), depth_bias=IMPORT_DEPTH['canvas'])
    bone, where = carrier
    center = (500.0, 600.0)
    if where == 'surface':
        plane_z, slope_x, slope_y, center = planes[bone]
        plane = Plane(bone, plane_z, slope_x, slope_y, center)
        if bone == 'face':
            bias = IMPORT_DEPTH['face']
        else:
            bias = IMPORT_DEPTH['body']
    elif where == 'shoulder':
        plane = Plane(bone, shoulder_z, 0.0, 0.0, center)
        bias = -1.0
    else:
        plane = Plane(bone, where, 0.0, 0.0, center)
        bias = IMPORT_DEPTH['body']
    # Shapes carried by the same bone share one depth point (the body's front surface for the face and the body), so
    # only their bias and the designers' order decide between them.
    depth_point = DEPTH_POINTS.get(bone, [500.0, 600.0, 0.0])
    return Imported(layer, layer, source, rest_source, parent_name, plane, depth_bias=bias,
                    depth_anchor=(bone, depth_point))


# Where imported shapes measure their depth, by the bone that carries them (canvas pixels at rest).
DEPTH_POINTS = {
    'face': [500.0, 540.0, -185.0],
    'body': [500.0, 650.0, -185.0],
    'wing_L': [330.0, 700.0, -95.0],
    'wing_R': [670.0, 700.0, -95.0],
}
