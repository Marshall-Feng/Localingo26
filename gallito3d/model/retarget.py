"""Re-targeting: the designers' 2D motion, frame by frame, as poses of the 3D rig.

What this file does: the designers animated Gallito in 2D, bone by bone (their "body_lean" turns the body, their
"lid_L_move" group moves a lid ...). For any frame of one of their clips, retarget() reads each of their animated
properties and sets the matching channel of the 3D rig, as a change from their rest pose: a turn adds degrees, a
scale multiplies, a move adds pixels (their moves are in their bone's units, converted to canvas pixels). The 3D rig
uses the same pivots as theirs, so the motion is theirs, with their timing and easing. Two of their 2D tricks become
the 3D rig's own parts: the lower beak's drop opens the 3D jaw, and their face slide ("face_move") slides the 3D face.

Then add_depth() gives every clip the 3D motion the 2D files could not have, each in proportion to the designers' own
motion (so a loop stays seamless and a clip still starts and ends on its rest pose): he turns toward where his eyes
look, a rising wing swings toward the viewer, the body turns into its lean, and the tail, comb and wattles sway in
depth as they swing.

How it fits: a clip (clips/common.py) calls apply() and add_depth() for its frame, then adds its own 3D motion.
"""
import math

from engine.designers import DesignersClip

# The files whose first frame is the rest pose, searched in this order for a property's rest value: the rest file of
# the rig (full body or avatar), then the start files of the moods that have bones of their own.
FULL_BODY_RESTS = ['emotion_happy_start', 'loading_thinking_start', 'emotion_sad_start', 'emotion_mindblown',
                   'emotion_joytears_start', 'emotion_clap_start', 'emotion_cheer_start']
AVATAR_RESTS = ['avatar_idle_loop', 'listen_avatar_start', 'avatar_confused_start', 'avatar_dropin',
                'avatar_talk_start']

# The camera bone's pivot (canvas pixels): it must be the camera bone's pivot in model/gallito.py.
CAMERA_PIVOT = (500.0, 600.0)

# The jaw: a drop of the designers' lower beak by y pixels opens the 3D jaw by JAW_TURN * y degrees and lowers it by
# JAW_DROP * y pixels (the designers' own drop, so the mouth opens as they drew it).
JAW_TURN = 0.0
JAW_DROP = 1.0

# The 3D layer (add_depth), as gains on the designers' motion, all multiplied by DEPTH_AMOUNT (1 is the chosen amount;
# build.py --depth sets another, to compare):
# - the body (his head too) turns this many degrees per pixel the pupils look sideways (and nods this many per pixel
#   up or down);
LOOK_TURN = 0.9
LOOK_NOD = 0.5
# - a wing swings toward the viewer by this part of its turn in the screen's plane;
WING_SWING = 0.2
# - the body turns this many degrees per degree it leans;
LEAN_TURN = 0.6
# - the tail, comb and wattles swing in depth by these parts of their swing in the screen's plane.
TAIL_DEPTH = 1.0
COMB_DEPTH = 0.6
WATTLES_DEPTH = 0.6
DEPTH_AMOUNT = 1.0

# The designers frame Gallito closer in the thinking, sad and mind-blown clips (a close-up camera that never moves).
# True keeps that close-up; False leaves it out, so he has the same size in every clip. The design uses the same size
# for the Living stage, where he stands on the screens' cards and a close-up would make him jump in size
# and cut him at the canvas edge.
CLOSE_UP = False

# Turns, scales and moves: (their layer, their group or None, their property, our channel, kind). Kinds:
# "turn" adds the change of their rotation in degrees; "scale_x" / "scale_y" multiply our channel by the ratio of
# their scale to its rest value (x or y number); "move_x" / "move_y" add the change of their position, in pixels;
# "opacity" sets our part's opacity (0 to 1).
TABLE = [
    ('body_lean', None, 'r', 'body.rz', 'turn'),
    ('body_scale', None, 's', 'body.sx', 'scale_x'),
    ('body_scale', None, 's', 'body.sy', 'scale_y'),
    ('root_move', None, 'p', 'root.x', 'move_x'),
    ('root_move', None, 'p', 'root.y', 'move_y'),
    ('approach', None, 's', 'approach.sx', 'scale_x'),
    ('approach', None, 's', 'approach.sy', 'scale_y'),
    ('approach', None, 's', 'approach.sz', 'scale_x'),
    # The eyes: the whole eye, the lids, the pupils and glints, the closed lines and happy arches.
    ('eye_L_scale', None, 's', 'eye_L.sx', 'scale_x'),
    ('eye_L_scale', None, 's', 'eye_L.sy', 'scale_y'),
    ('eye_R_scale', None, 's', 'eye_R.sx', 'scale_x'),
    ('eye_R_scale', None, 's', 'eye_R.sy', 'scale_y'),
    ('eye_L_scale__sy', None, 's', 'eye_L.sy', 'scale_y'),
    ('eye_R_scale__sy', None, 's', 'eye_R.sy', 'scale_y'),
    ('eye_L_move', None, 'p', 'eye_L.x', 'move_x'),
    ('eye_L_move', None, 'p', 'eye_L.y', 'move_y'),
    ('eye_R_move', None, 'p', 'eye_R.x', 'move_x'),
    ('eye_R_move', None, 'p', 'eye_R.y', 'move_y'),
    ('lids_L', 'lid_L_move', 'p', 'lid_L.lx', 'move_x'),
    ('lids_L', 'lid_L_move', 'p', 'lid_L.ly', 'move_y'),
    ('lids_R', 'lid_R_move', 'p', 'lid_R.lx', 'move_x'),
    ('lids_R', 'lid_R_move', 'p', 'lid_R.ly', 'move_y'),
    ('lids_L', 'lid_L_rot', 'r', 'lid_L.lr', 'turn'),
    ('lids_R', 'lid_R_rot', 'r', 'lid_R.lr', 'turn'),
    ('lids_L', 'lowlid_L_move', 'p', 'lowlid_L.lx', 'move_x'),
    ('lids_L', 'lowlid_L_move', 'p', 'lowlid_L.ly', 'move_y'),
    ('lids_R', 'lowlid_R_move', 'p', 'lowlid_R.lx', 'move_x'),
    ('lids_R', 'lowlid_R_move', 'p', 'lowlid_R.ly', 'move_y'),
    ('lids_L', 'lowlid2_L_move', 'p', 'lowlid2_L.lx', 'move_x'),
    ('lids_L', 'lowlid2_L_move', 'p', 'lowlid2_L.ly', 'move_y'),
    ('lids_R', 'lowlid2_R_move', 'p', 'lowlid2_R.lx', 'move_x'),
    ('lids_R', 'lowlid2_R_move', 'p', 'lowlid2_R.ly', 'move_y'),
    ('eyeball_L', 'pupil_L_move', 'p', 'pupil_L.lx', 'move_x'),
    ('eyeball_L', 'pupil_L_move', 'p', 'pupil_L.ly', 'move_y'),
    ('eyeball_R', 'pupil_R_move', 'p', 'pupil_R.lx', 'move_x'),
    ('eyeball_R', 'pupil_R_move', 'p', 'pupil_R.ly', 'move_y'),
    ('eyeball_L', 'pupil_L_move_y', 'p', 'pupil_L.lx', 'move_x'),
    ('eyeball_L', 'pupil_L_move_y', 'p', 'pupil_L.ly', 'move_y'),
    ('eyeball_R', 'pupil_R_move_y', 'p', 'pupil_R.lx', 'move_x'),
    ('eyeball_R', 'pupil_R_move_y', 'p', 'pupil_R.ly', 'move_y'),
    ('eyeball_L', 'pupil_L_scale', 's', 'pupil_L.lsx', 'scale_x'),
    ('eyeball_L', 'pupil_L_scale', 's', 'pupil_L.lsy', 'scale_y'),
    ('eyeball_R', 'pupil_R_scale', 's', 'pupil_R.lsx', 'scale_x'),
    ('eyeball_R', 'pupil_R_scale', 's', 'pupil_R.lsy', 'scale_y'),
    ('eyeball_L', 'glint_L_scale', 's', 'glint_L.lsx', 'scale_x'),
    ('eyeball_L', 'glint_L_scale', 's', 'glint_L.lsy', 'scale_y'),
    ('eyeball_R', 'glint_R_scale', 's', 'glint_R.lsx', 'scale_x'),
    ('eyeball_R', 'glint_R_scale', 's', 'glint_R.lsy', 'scale_y'),
    ('lids_L', 'pool_L_move', 'p', 'pool_L.lx', 'move_x'),
    ('lids_L', 'pool_L_move', 'p', 'pool_L.ly', 'move_y'),
    ('lids_R', 'pool_R_move', 'p', 'pool_R.lx', 'move_x'),
    ('lids_R', 'pool_R_move', 'p', 'pool_R.ly', 'move_y'),
    ('lids_L', 'pool_L_scale', 's', 'pool_L.lsx', 'scale_x'),
    ('lids_L', 'pool_L_scale', 's', 'pool_L.lsy', 'scale_y'),
    ('lids_R', 'pool_R_scale', 's', 'pool_R.lsx', 'scale_x'),
    ('lids_R', 'pool_R_scale', 's', 'pool_R.lsy', 'scale_y'),
    ('closed_L', None, 'o', 'closed_L.o', 'opacity'),
    ('closed_R', None, 'o', 'closed_R.o', 'opacity'),
    ('arch_L', None, 'o', 'arch_L.o', 'opacity'),
    ('arch_R', None, 'o', 'arch_R.o', 'opacity'),
    # The beak and the wattles.
    ('beak_up_move', None, 'p', 'beak_top.y', 'move_y'),
    ('beak_lo_scale', None, 's', 'jaw.sx', 'scale_x'),
    ('mouth_scale', None, 's', 'mouth.sx', 'scale_x'),
    ('wattles_rot', None, 'r', 'wattles.rz', 'turn'),
    ('wattles_move', None, 'p', 'wattles.x', 'move_x'),
    ('wattles_move', None, 'p', 'wattles.y', 'move_y'),
    ('wattles_scale', None, 's', 'wattles.sx', 'scale_x'),
    ('wattles_scale', None, 's', 'wattles.sy', 'scale_y'),
    # The comb.
    ('comb_rot', None, 'r', 'comb.rz', 'turn'),
    ('comb_scale', None, 's', 'comb.sx', 'scale_x'),
    ('comb_scale', None, 's', 'comb.sy', 'scale_y'),
    ('comb_scale__sy', None, 's', 'comb.sy', 'scale_y'),
    ('comb_move', None, 'p', 'comb.x', 'move_x'),
    ('comb_move', None, 'p', 'comb.y', 'move_y'),
    ('comb', None, 'o', 'comb.o', 'opacity'),
    # The tail and its feathers.
    ('tail_rot', None, 'r', 'tail.rz', 'turn'),
    ('tail_scale', None, 's', 'tail.sx', 'scale_x'),
    ('tail_scale', None, 's', 'tail.sy', 'scale_y'),
    ('tail_move', None, 'p', 'tail.x', 'move_x'),
    ('tail_move', None, 'p', 'tail.y', 'move_y'),
    ('tail_1_rot', None, 'r', 'tail_1.rz', 'turn'),
    ('tail_2_rot', None, 'r', 'tail_2.rz', 'turn'),
    ('tail_3_rot', None, 'r', 'tail_3.rz', 'turn'),
    # The wings.
    ('wingL_front_rot', None, 'r', 'wing_L.rz', 'turn'),
    ('wingL_front_move', None, 'p', 'wing_L.x', 'move_x'),
    ('wingL_front_move', None, 'p', 'wing_L.y', 'move_y'),
    ('wing_L_front', None, 'o', 'wing_L.o', 'opacity'),
    ('wingR_rot', None, 'r', 'wing_R.rz', 'turn'),
    ('wingR_move', None, 'p', 'wing_R.x', 'move_x'),
    ('wingR_move', None, 'p', 'wing_R.y', 'move_y'),
    ('wingR_scale', None, 's', 'wing_R.sx', 'scale_x'),
    ('wingR_scale', None, 's', 'wing_R.sy', 'scale_y'),
    ('wing_R_rest', None, 'o', 'wing_R.o', 'opacity'),
    ('wing_R_curl1', None, 'o', 'wing_R_curl1.o', 'opacity'),
    ('wing_R_curl2', None, 'o', 'wing_R_curl2.o', 'opacity'),
    # The legs, the body's opacity (the mind-blown gag swaps it) and the shadow.
    ('leg_L_rot', None, 'r', 'leg_L.rz', 'turn'),
    ('leg_L_move', None, 'p', 'leg_L.x', 'move_x'),
    ('leg_L_move', None, 'p', 'leg_L.y', 'move_y'),
    ('leg_R_rot', None, 'r', 'leg_R.rz', 'turn'),
    ('leg_R_move', None, 'p', 'leg_R.x', 'move_x'),
    ('leg_R_move', None, 'p', 'leg_R.y', 'move_y'),
    ('body_base', None, 'o', 'body_base.o', 'opacity'),
    ('shadow', None, 'o', 'shadow.o', 'opacity'),
    ('shadow_scale', None, 's', 'shadow.s', 'scale_x'),
]


class Retargeter:
    """Re-targets one designers' clip [source] (a DesignersClip) onto the 3D rig. [avatar]: the clip is an avatar
    clip (its rest values come from the avatar rig)."""

    def __init__(self, source, avatar):
        self.source = source
        rest_names = AVATAR_RESTS if avatar else FULL_BODY_RESTS
        self.rests = [DesignersClip(name) for name in rest_names]
        self.rest_source = self.rests[0]
        # How big the designers' character is in their rest file (moves of closer-framed files are scaled to it).
        from engine.designers import matrix_scale
        self.rest_framing = matrix_scale(self.rest_source.world('char', 0.0)[0])
        # The rows of the table this clip animates, with their rest value and unit (pixels per unit of the move).
        # A property counts when it moves, or when it is held at another value than its rest for the whole clip (a
        # wing curled at the ear for all of a loop).
        self.rows = []
        for layer, group, key, channel, kind in TABLE:
            if not self.differs(layer, group, key):
                continue
            rest, unit = self.rest_of(layer, group, key)
            self.rows.append((layer, group, key, channel, kind, rest, unit))
        self.face = None
        if self.differs('face_move', None, 'p'):
            self.face = self.rest_of('face_move', None, 'p')
        self.jaw = None
        if self.differs('beak_lo_move', None, 'p'):
            self.jaw = self.rest_of('beak_lo_move', None, 'p')
        # A rig without the lower beak's bones (the sad, thinking and drop-in rigs) draws the lower beak at places of
        # its own: the jaw follows how far below the upper beak it is, frame by frame (compared with the rest file).
        self.jaw_gap_rest = None
        if not source.has('beak_lo_move') and source.has('beak_front_lower') and source.has('beak_front_upper'):
            self.jaw_gap_rest = self.lower_beak_gap(self.rest_source, 0.0)
            self.jaw_gap_unit = matrix_scale(self.rest_source.world('beak_front_upper', 0.0)[0])
        # The camera: where the designers' whole character ("char", under their stage and camera layers) is on the
        # canvas, compared with their rest file. Some clips frame him closer (sad, thinking, mind blown), some move the
        # camera (listening, the drop-in).
        self.character_rest = None
        if source.has('char') and self.rest_source.has('char'):
            self.character_rest = self.rest_source.world('char', 0.0)[0]

    def lower_beak_gap(self, clip, frame):
        """How far the lower beak's middle is from the upper beak's middle (the mean of their points), in a designers'
        file at [frame], in the upper beak's own units: the body's squash, a lean and the camera move both beaks
        together, so they do not change it (the rig makes those moves itself)."""
        from engine.geometry import affine_inverse, affine_multiply, affine_point

        def middle(layer, into):
            # The mean of the layer's points, carried into the space [into] (an affine map from the canvas).
            paths, color = clip.local_paths(layer)
            matrix = affine_multiply(into, clip.world(layer, frame)[0])
            total_x = 0.0
            total_y = 0.0
            count = 0
            for path in paths:
                for point in path['v']:
                    moved = affine_point(matrix, point[0], point[1])
                    total_x += moved[0]
                    total_y += moved[1]
                    count += 1
            return (total_x / count, total_y / count)

        into_upper = affine_inverse(clip.world('beak_front_upper', frame)[0])
        lower = middle('beak_front_lower', into_upper)
        upper = middle('beak_front_upper', into_upper)
        return math.hypot(lower[0] - upper[0], lower[1] - upper[1])

    def differs(self, layer, group, key):
        """True when the clip has the property and it moves, or stays at another value than its rest."""
        if self.source.is_animated(layer, key, group):
            return True
        value = self.source.value(layer, key, 0.0, group)
        if value is None:
            return False
        rest, unit = self.rest_of(layer, group, key)
        for index in range(min(len(value), len(rest))):
            if abs(value[index] - rest[index]) > 1e-6:
                return True
        return False

    def rest_of(self, layer, group, key):
        """(rest value, unit) of a property: its value at the first frame of the first rest file that has it, and the
        size in canvas pixels of one unit of a move of it there (the scale of the layer's parent space)."""
        for rest in self.rests:
            value = rest.value(layer, key, 0.0, group)
            if value is None:
                continue
            unit = 1.0
            if key == 'p':
                unit = parent_unit(rest, layer, group, self.rest_framing)
            return value, unit
        # A property no rest file has: its value at the clip's first frame stands for its rest.
        return self.source.value(layer, key, 0.0, group), parent_unit(self.source, layer, group, self.rest_framing)

    def apply(self, pose, frame):
        """Sets the channels of [pose] from the designers' clip at [frame]."""
        pose.source = self.source
        pose.frame = frame
        if self.character_rest is not None:
            self.apply_camera(pose, frame)
        for layer, group, key, channel, kind, rest, unit in self.rows:
            value = self.source.value(layer, key, frame, group)
            if kind == 'turn':
                pose.add(channel, value[0] - rest[0])
            elif kind == 'scale_x':
                pose.multiply(channel, ratio(value[0], rest[0]))
            elif kind == 'scale_y':
                pose.multiply(channel, ratio(value[min(1, len(value) - 1)], rest[min(1, len(rest) - 1)]))
            elif kind == 'move_x':
                pose.add(channel, (value[0] - rest[0]) * unit)
            elif kind == 'move_y':
                pose.add(channel, (value[1] - rest[1]) * unit)
            elif kind == 'opacity':
                pose.set(channel, value[0] / 100.0)
        # The face slid across the body: the same slide of the face bone, so the eyes, beak, brows and tears keep the
        # places the designers gave them (the 3D layer adds the head's turns).
        if self.face is not None:
            rest, unit = self.face
            value = self.source.value('face_move', 'p', frame)
            pose.add('face.x', (value[0] - rest[0]) * unit)
            pose.add('face.y', (value[1] - rest[1]) * unit)
        if self.jaw_gap_rest is not None:
            # The gap's change, in the upper beak's units, made canvas pixels at rest by its size in the rest file.
            change = self.lower_beak_gap(self.source, frame) - self.jaw_gap_rest
            pose.add('jaw.y', change * self.jaw_gap_unit)
        # The lower beak's drop opens the jaw.
        if self.jaw is not None:
            rest, unit = self.jaw
            value = self.source.value('beak_lo_move', 'p', frame)
            drop = (value[1] - rest[1]) * unit
            pose.add('jaw.rx', JAW_TURN * drop)
            pose.add('jaw.y', JAW_DROP * drop)


    def apply_camera(self, pose, frame):
        """Sets the camera bone so the 3D picture is framed as the designers frame their character at [frame]: the
        change from their rest framing, as a move, a turn and a scale (the same in every direction) of the camera
        about its pivot."""
        # Without the close-up (CLOSE_UP off: asked when the clip is built), the camera keeps the clip's own framing,
        # which never moves, so it does nothing.
        if drops_close_up(self.source, self.rest_source):
            return
        now = self.source.world('char', frame)[0]
        change = multiply_affine(now, invert_affine(self.character_rest))
        a, b, c, d, tx, ty = change
        scale = math.sqrt(abs(a * d - b * c))
        if abs(scale - 1.0) < 1e-9 and abs(b) < 1e-9 and abs(tx) < 1e-9 and abs(ty) < 1e-9:
            return
        turn = math.degrees(math.atan2(c, a))
        pivot = CAMERA_PIVOT
        # The camera sends p to pivot + move + (turn and scale)(p - pivot); the change sends p to (a b; c d) p + t.
        move_x = tx + a * pivot[0] + b * pivot[1] - pivot[0]
        move_y = ty + c * pivot[0] + d * pivot[1] - pivot[1]
        pose.add('camera.x', move_x)
        pose.add('camera.y', move_y)
        pose.add('camera.rz', turn)
        pose.multiply('camera.sx', scale)
        pose.multiply('camera.sy', scale)
        pose.multiply('camera.sz', scale)


def multiply_affine(first, second):
    """The affine map that applies [second] first, then [first]."""
    a1, b1, c1, d1, x1, y1 = first
    a2, b2, c2, d2, x2, y2 = second
    return (a1 * a2 + b1 * c2, a1 * b2 + b1 * d2, c1 * a2 + d1 * c2, c1 * b2 + d1 * d2,
            a1 * x2 + b1 * y2 + x1, c1 * x2 + d1 * y2 + y1)


def invert_affine(affine):
    """The inverse of an affine map."""
    a, b, c, d, tx, ty = affine
    determinant = a * d - b * c
    return (d / determinant, -b / determinant, -c / determinant, a / determinant,
            (b * ty - d * tx) / determinant, (c * tx - a * ty) / determinant)


def add_depth(pose):
    """Adds the 3D layer to a re-targeted [pose]: turns in depth that follow the designers' 2D motion."""
    # He turns toward where his eyes look: the pupils' look (the mean of both, in pixels) turns and nods his body,
    # which is his head too, so whatever touches his face (a wing at his ear, a hand at his chin) stays in place.
    amount = DEPTH_AMOUNT
    look_x = (pose.get('pupil_L.lx') + pose.get('pupil_R.lx')) / 2.0
    look_y = (pose.get('pupil_L.ly') + pose.get('pupil_R.ly')) / 2.0
    pose.add('body.ry', -LOOK_TURN * amount * look_x)
    pose.add('body.rx', LOOK_NOD * amount * look_y)
    # A wing turned up in the screen's plane also swings toward the viewer (both wings: a turn up is clockwise for
    # the left wing and counter-clockwise for the right one, and the swing follows the same sign rule). A wing that
    # touches the head (the right wing cupped at the ear: its curled shapes show instead of its rest shape) does not
    # swing, so it stays where the designers put it.
    for side in ('L', 'R'):
        free = pose.get('wing_%s.o' % side, 1.0)
        pose.add('wing_%s.ry' % side, -WING_SWING * amount * free * pose.get('wing_%s.rz' % side))
    # The body turns toward the side it leans to.
    pose.add('body.ry', -LEAN_TURN * amount * pose.get('body.rz'))
    # Soft parts swing in depth as they swing in the screen's plane.
    pose.add('tail.ry', TAIL_DEPTH * amount * pose.get('tail.rz'))
    pose.add('comb.ry', COMB_DEPTH * amount * pose.get('comb.rz'))
    pose.add('wattles.rx', WATTLES_DEPTH * amount * pose.get('wattles.rz'))


def drops_close_up(source, rest_source):
    """True when CLOSE_UP is off and the designers' clip [source] frames Gallito in a close-up: its camera never
    moves and shows him bigger than their rest file [rest_source] does. (A camera that only holds a move, as the
    listening loop's lean-in, is kept: its start and end move into it and out of it.)"""
    if CLOSE_UP or not source.has('char') or not rest_source.has('char'):
        return False
    first = source.world('char', 0.0)[0]
    rest = rest_source.world('char', 0.0)[0]
    frame = 0.0
    while frame <= source.frames:
        now = source.world('char', frame)[0]
        for index in range(6):
            if abs(now[index] - first[index]) > 1e-6:
                return False
        frame += 4.0
    from engine.designers import matrix_scale
    return abs(matrix_scale(first) / matrix_scale(rest) - 1.0) > 0.01


def parent_unit(clip, layer, group, rest_framing):
    """The size in pixels of the rest pose's canvas of one unit of a move of a layer (or of a group inside it): the
    scale of the space it moves in, at the clip's first frame. Some files frame Gallito closer than the rest file
    (sad, thinking, mind blown): their scale is divided by how much closer, so a move measured there is the same size
    in the rest pose (the camera bone adds their framing back once). [rest_framing] is the scale of the designers'
    character in the rest file."""
    from engine.designers import matrix_scale
    found = clip.layers.get(layer)
    if found is None:
        return 1.0
    closer = 1.0
    if clip.has('char'):
        closer = matrix_scale(clip.world('char', 0.0)[0]) / rest_framing
    if group is not None:
        # A group moves in its layer's own space.
        matrix, opacity = clip.world(layer, 0.0)
        return matrix_scale(matrix) / closer
    parent_index = found.get('parent')
    if parent_index is None:
        return 1.0
    for item in clip.layer_lists[layer]:
        if item['ind'] == parent_index:
            matrix, opacity = clip.world(item['nm'], 0.0)
            return matrix_scale(matrix) / closer
    return 1.0


def ratio(value, rest):
    """value / rest, or 1 when the rest is 0."""
    if rest == 0:
        return 1.0
    return value / rest
