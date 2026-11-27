"""Gallito's face clips: his expressions and blinks, written as face controls, and helpers for other clips' authors.

What this file does: an expression is a list of keys: (seconds, face state, how the move into this key eases). A face
state is written in face controls (below); the first and last keys are the rest face. FACE_CLIPS lists the clips the
app plays over any body clip; engine/face_writer.py writes each as res/raw/gallito_face_<name>.json, with only the face
channels it moves, its hold (how much of the face it takes, rising over its first move and falling over its last) and,
for an expression that holds or loops, the part that repeats. The helpers (apply_controls, blink, look, wide_eyes,
expression) set the same channels in a pose, for a clip that bakes a face into its own motion (the bug's chew, a move).

Face controls, per side (L and R are the screen's left and right; "inner" is toward the beak), all 0 at rest:
- lid: the upper lid, -1 wide open, 1 half way, 2.27 all the way down (shut, or under the happy arch);
- lidTurn: the upper lid's edge in degrees, + inner corner down (cross), - inner corner up (soft); -10 is level;
- low: the lower lid, -1 out of view, 1 raised to the eye's middle;
- lookX, lookY: the pupils' move in canvas pixels; pupil: the pupils' size (-0.3 small, +0.1 big);
- closed, arch: the closed line and the happy arch (0 or 1);
- wide: the whole eye bigger (0.12 is 12 percent); squash: the whole eye flatter (0.1);
- brow: 0 hidden, 1 shown; browY: canvas pixels, - up; browTurn: degrees, + inner end down;
- cheek: the cheeks' puff (0 to 1.3); cheekX, cheekY: their move; cheekFlat: their flattening (0.1);
- blush: 0 to 1;
and for the whole bird: tilt (degrees, + clockwise, about his feet) and bob (canvas pixels, + down).
A state may set one side alone: "lid_L", "cheek_R".

How it fits: build.py writes FACE_CLIPS with engine/face_writer.py; the app's face layer plays them
.
"""
import math

SIDES = ('L', 'R')
SIDE_CONTROLS = ('lid', 'lidTurn', 'low', 'lookX', 'lookY', 'pupil', 'closed', 'arch', 'wide', 'squash', 'brow',
                 'browY', 'browTurn', 'cheek', 'cheekX', 'cheekY', 'cheekFlat', 'blush')
WHOLE_CONTROLS = ('tilt', 'bob')

# Canvas pixels of lid travel per unit of lid (1 is half way; the full-body clips shut an eye at 102 pixels).
LID_STEP = 45.0
SHUT_LID = 102.0 / LID_STEP

# The designers' full-body closed eye (as clips/stage.py closes it): the eye 3 percent flatter, the closed line from
# half way.
SHUT_SQUASH = 0.03
SHUT_FROM = 0.5


# ---------------------------------------------------------------------------------------------------------------------
# Face states

def full_state(state):
    """A face state written briefly ({'lid': 0.5, 'lid_R': 1, 'tilt': 6}) as every control: (sides, whole), with
    sides[side][control] and whole[control]."""
    sides = {}
    for side in SIDES:
        sides[side] = {}
        for control in SIDE_CONTROLS:
            sides[side][control] = 0.0
    whole = {'tilt': 0.0, 'bob': 0.0}
    for name, value in state.items():
        if name in WHOLE_CONTROLS:
            whole[name] = value
        elif name in SIDE_CONTROLS:
            for side in SIDES:
                sides[side][name] = value
    # Values for one side come last, so they win over the value for both.
    for name, value in state.items():
        if name[-2:] in ('_L', '_R') and name[:-2] in SIDE_CONTROLS:
            sides[name[-1]][name[:-2]] = value
    return sides, whole


def mixed_state(first, second, amount):
    """The state between two full states at [amount] (0 is [first])."""
    sides = {}
    for side in SIDES:
        sides[side] = {}
        for control in SIDE_CONTROLS:
            start = first[0][side][control]
            sides[side][control] = start + (second[0][side][control] - start) * amount
    whole = {}
    for control in WHOLE_CONTROLS:
        start = first[1][control]
        whole[control] = start + (second[1][control] - start) * amount
    return sides, whole


def merged(*parts):
    """One brief state from several (later ones win)."""
    result = {}
    for part in parts:
        for name, value in part.items():
            result[name] = value
    return result


def ease(kind, t):
    """The eased progress of a move at [t] (0 to 1): "io" eases in and out, "out" eases out, "in" eases in, "lin" is
    straight."""
    if kind == 'io':
        return t * t * (3.0 - 2.0 * t)
    if kind == 'out':
        return 1.0 - (1.0 - t) ** 3
    if kind == 'in':
        return t * t
    return t


class Expression:
    """An expression: [keys] (seconds, brief state, ease of the move into it); [loop] (seconds from, to) for one that
    holds or loops that part; [still]: the key shown with Remove animations (by default the first key after rest)."""

    def __init__(self, name, keys, loop=None, still=1):
        self.name = name
        self.keys = keys
        self.loop = loop
        self.still = still
        self.full = [full_state(key[1]) for key in keys]
        self.seconds = keys[-1][0]

    def state_at(self, seconds):
        """The full state at [seconds]."""
        keys = self.keys
        if seconds <= keys[0][0]:
            return self.full[0]
        for index in range(len(keys) - 1):
            start = keys[index][0]
            end = keys[index + 1][0]
            if start <= seconds < end:
                kind = 'io'
                if len(keys[index + 1]) > 2:
                    kind = keys[index + 1][2]
                amount = ease(kind, (seconds - start) / (end - start))
                return mixed_state(self.full[index], self.full[index + 1], amount)
        return self.full[-1]

    def hold_at(self, seconds):
        """How much of the face the expression takes at [seconds] (0 to 1): rising over its first move, falling over
        its last."""
        rise = self.keys[1][0]
        fall = self.seconds - self.keys[-2][0]
        up = ease('io', min(1.0, max(0.0, seconds / rise)))
        down = ease('io', min(1.0, max(0.0, (self.seconds - seconds) / fall)))
        return min(up, down)


# ---------------------------------------------------------------------------------------------------------------------
# Face controls -> the pipeline's channels

def apply_controls(pose, state):
    """Sets in [pose] the face channels of a full [state] (as full_state() gives), from rest. The channels are the
    model's: <part>.lx, .ly, .lr, .lsx, .lsy (a part's own move), <part>.o, eye_L.sx, .sy (the eye's holder). The
    whole bird's tilt and bob are not channels of the model (they are the app's head_tilt bone): see head_values()."""
    sides, whole = state
    for side in SIDES:
        mirror = 1.0 if side == 'L' else -1.0
        c = sides[side]
        pose.set('lid_%s.ly' % side, LID_STEP * c['lid'])
        pose.set('lid_%s.lr' % side, mirror * c['lidTurn'])
        pose.set('lowlid_%s.ly' % side, -LID_STEP * c['low'])
        pose.set('lowlid2_%s.ly' % side, -LID_STEP * c['low'])
        pose.set('pupil_%s.lx' % side, c['lookX'])
        pose.set('pupil_%s.ly' % side, c['lookY'])
        pose.set('pupil_%s.lsx' % side, 1.0 + c['pupil'])
        pose.set('pupil_%s.lsy' % side, 1.0 + c['pupil'])
        pose.set('closed_%s.o' % side, c['closed'])
        pose.set('arch_%s.o' % side, c['arch'])
        pose.set('eye_%s.sx' % side, 1.0 + c['wide'])
        pose.set('eye_%s.sy' % side, (1.0 + c['wide']) * (1.0 - c['squash']))
        shown = min(1.0, max(0.0, c['brow']))
        pose.set('brow_%s.o' % side, shown)
        pose.set('brow_%s.ly' % side, c['browY'] + (1.0 - shown) * 12.0)
        pose.set('brow_%s.lr' % side, mirror * c['browTurn'])
        pose.set('brow_%s.lsy' % side, 0.35 + 0.65 * shown)
        pose.set('cheek_%s.lsx' % side, c['cheek'])
        pose.set('cheek_%s.lsy' % side, c['cheek'] * (1.0 - c['cheekFlat']))
        pose.set('cheek_%s.lx' % side, c['cheekX'])
        pose.set('cheek_%s.ly' % side, c['cheekY'])
        pose.set('blush_%s.o' % side, min(1.0, max(0.0, c['blush'])))


def head_values(state):
    """The whole bird's (tilt in degrees, bob in canvas pixels) of a full state."""
    return state[1]['tilt'], state[1]['bob']


# ---------------------------------------------------------------------------------------------------------------------
# Helpers for other clips' authors (a clip that bakes a face into its own motion)

def blink(pose, amount):
    """Closes both eyes by [amount] (0 open, 1 shut) the way the full-body clips do: from half way the eyes are shut,
    with the closed line and the eye a little flatter, so no white shows at the corners."""
    shut = 0.0
    if amount >= SHUT_FROM:
        shut = 1.0
        amount = 1.0
    for side in SIDES:
        pose.set('lid_%s.ly' % side, LID_STEP * SHUT_LID * amount)
        pose.set('eye_%s.sy' % side, 1.0 - SHUT_SQUASH * amount)
        pose.set('closed_%s.o' % side, shut)


def look(pose, x, y):
    """Both pupils look [x] canvas pixels sideways (below 0: the screen's left) and [y] up or down (below 0: up)."""
    for side in SIDES:
        pose.set('pupil_%s.lx' % side, x)
        pose.set('pupil_%s.ly' % side, y)


def wide_eyes(pose, amount):
    """Wide eyes by [amount] (0 rest, 1 the surprise): eyes bigger, lids out of the way, small pupils, brows up."""
    apply_controls(pose, mixed_state(full_state({}), full_state(WIDE), amount))


def expression(pose, name, seconds):
    """Sets in [pose] the face channels of the expression [name] at [seconds] (absolute, from rest)."""
    apply_controls(pose, EXPRESSIONS[name].state_at(seconds))


# ---------------------------------------------------------------------------------------------------------------------
# The expressions (the chosen designs)

SQUINT = {'lid': 0.3, 'lidTurn': -7, 'low': 0.26, 'squash': 0.03, 'lookY': 2}
WIDE = {'lid': -1.15, 'lidTurn': -10, 'low': -0.9, 'wide': 0.12, 'pupil': -0.3, 'brow': 1, 'browY': -24, 'browTurn': -6}
HAPPY = {'lid': SHUT_LID, 'arch': 1, 'low': 0.3}
LISTEN = {'lid': 0.1, 'lidTurn': -10, 'low': 0.04, 'lookX': 9, 'lookY': -3, 'pupil': 0.06}
OPEN = {'lid': -0.9, 'lidTurn': -10, 'low': -0.6}
SIDE_EYE = merged(SQUINT, {'brow': 1, 'browY': 26, 'browTurn': 10})
LEANING = merged(LISTEN, {'tilt': 8, 'lookX': 12, 'pupil': 0.08})
CHEEKY = {'lid_R': SHUT_LID, 'closed_R': 1, 'low_R': 0.35, 'cheek_R': 0.32, 'squash_R': 0.1,
          'brow_L': 1, 'browY_L': -18, 'browTurn_L': -6, 'lid_L': -0.3, 'lidTurn_L': -9, 'tilt': -5}
DROWSY = {'lid': 0.62, 'lidTurn': -14, 'low': 0.02, 'lookY': 7}
LOOK_ONE_WAY = merged(OPEN, {'lid': -0.5, 'low': -0.3, 'lookX': 12, 'tilt': 10, 'brow': 1, 'browY': -16,
                             'browTurn': -6})
LOOK_OTHER_WAY = merged(OPEN, {'lid': -0.7, 'low': -0.4, 'lookX': -12, 'tilt': -11, 'pupil': 0.1, 'brow': 1,
                               'browY': -22, 'browTurn': -8})
PUFFED = {'cheek': 1.0, 'low': 0.6, 'lid': 0.1, 'squash': 0.05, 'lidTurn': -12}
CHEWING = {'low': 0.62, 'lidTurn': -14, 'lid': 0.12}


def chewing_keys():
    """Two chews a second (fewer than three a second), the left and the right cheek in turn."""
    keys = [(0.0, {})]
    seconds = 0.2
    for index in range(6):
        left = index % 2 == 0
        keys.append((seconds, merged(CHEWING, {'cheek_L': 1.0 if left else 0.78, 'cheek_R': 0.78 if left else 1.0,
                                               'bob': 4})))
        keys.append((seconds + 0.2, merged(CHEWING, {'cheek_L': 0.9 if left else 0.86,
                                                     'cheek_R': 0.86 if left else 0.9, 'bob': 0})))
        seconds += 0.4
    keys.append((seconds + 0.3, {}))
    return keys


EXPRESSIONS = {}
for expression_item in [
    # The suspicious squint: side-eye (lids and brows down, a slow look one way, then the other).
    Expression('squint', [
        (0.0, {}), (0.28, SIDE_EYE, 'out'), (0.7, SIDE_EYE), (1.0, merged(SIDE_EYE, {'lookX': -15})),
        (1.8, merged(SIDE_EYE, {'lookX': -15})), (2.15, merged(SIDE_EYE, {'lookX': 15})),
        (3.0, merged(SIDE_EYE, {'lookX': 15})), (3.7, {})], still=3),
    # Surprise: wide eyes that pop open.
    Expression('surprise', [
        (0.0, {}), (0.12, merged(WIDE, {'wide': 0.18, 'pupil': -0.36}), 'out'), (0.3, WIDE), (1.6, WIDE),
        (2.3, {})], still=2),
    # A short surprise, for the flights (a tap on him in the air).
    Expression('surprise_quick', [
        (0.0, {}), (0.08, merged(WIDE, {'wide': 0.18, 'pupil': -0.36}), 'out'), (0.28, WIDE), (0.42, {})], still=2),
    # The happy closed-eye smile: the designers' arches.
    Expression('happy', [
        (0.0, {}), (0.14, merged(HAPPY, {'bob': -8}), 'out'), (0.34, merged(HAPPY, {'bob': 0})), (1.8, HAPPY),
        (2.4, {})], still=2),
    # A short happy look, for the top of a flight's loop.
    Expression('happy_quick', [(0.0, {}), (0.1, HAPPY, 'out'), (0.5, HAPPY), (0.7, {})], still=2),
    # Arches and blush, for the face-to-face close-up of a big moment.
    Expression('happy_blush', [
        (0.0, {}), (0.14, merged(HAPPY, {'bob': -8, 'blush': 0.6}), 'out'),
        (0.4, merged(HAPPY, {'bob': 0, 'blush': 1})), (1.8, merged(HAPPY, {'blush': 1})), (2.4, {})], still=2),
    # The cheeky wink: a closed line, the cheek up, the other brow up.
    Expression('wink', [(0.0, {}), (0.13, CHEEKY, 'out'), (1.2, CHEEKY), (1.8, {})]),
    # Sleepy: heavy lids that droop, nearly close, wake a little and droop again (it loops while he is sleepy).
    Expression('sleepy', [
        (0.0, {}), (1.4, DROWSY), (3.2, merged(DROWSY, {'lid': 0.86, 'low': 0.18}), 'lin'),
        (3.45, merged(DROWSY, {'lid': 0.3, 'low': 0.05, 'lookY': 0}), 'out'), (5.0, DROWSY), (6.4, {})],
        loop=(1.4, 5.0)),
    # Listening, leaning in (the close-up holds it while the learner speaks).
    Expression('listen', [
        (0.0, {}), (0.6, LEANING), (1.8, LEANING), (2.05, merged(LEANING, {'bob': 6})),
        (2.4, merged(LEANING, {'bob': 0})), (3.9, LEANING), (4.6, {})], loop=(0.6, 3.9)),
    # The curious double take: a tilt one way, then the other.
    Expression('curious', [
        (0.0, {}), (0.3, LOOK_ONE_WAY, 'out'), (1.2, LOOK_ONE_WAY), (1.5, LOOK_OTHER_WAY, 'out'),
        (2.7, LOOK_OTHER_WAY), (3.4, {})], still=3),
    # Puffed cheeks: they balloon, hold, let go.
    Expression('puff', [
        (0.0, {}), (0.2, merged(PUFFED, {'cheek': 1.1, 'squash': 0.06, 'bob': 4}), 'out'), (0.38, PUFFED),
        (1.9, merged(PUFFED, {'cheek': 1.02})), (2.1, {'bob': -6}, 'out'), (2.6, {})], still=2),
    # Chewing (the bug moment), left and right in turn.
    Expression('chew', chewing_keys()),
    # A mouthful: a big puff with wide eyes.
    Expression('mouthful', [
        (0.0, {}), (0.2, merged(WIDE, {'brow': 0, 'cheek': 1.2, 'low': 0.1, 'pupil': -0.32}), 'out'),
        (0.4, merged(WIDE, {'brow': 0, 'cheek': 1.12, 'low': 0.1})),
        (2.1, merged(WIDE, {'brow': 0, 'cheek': 1.12, 'low': 0.1})), (2.3, {'cheek': 0, 'bob': -8}, 'out'),
        (2.8, {})], still=2),
]:
    EXPRESSIONS[expression_item.name] = expression_item


def blink_keys(closings):
    """A blink's keys: for each (start, close, hold, open) in seconds, the eyes shut (the full-body closed eye) and open
    again. Every key's state is written in face controls."""
    shut = {'lid': SHUT_LID, 'closed': 1, 'squash': SHUT_SQUASH}
    half = {'lid': SHUT_LID * SHUT_FROM - 0.01, 'squash': SHUT_SQUASH * SHUT_FROM}
    keys = [(0.0, {})]
    for start, close, hold, opening in closings:
        # Closing: eased in up to half way, then shut at once (the closed line appears), held, then opening eased out.
        keys.append((start + close * 0.7, half, 'in'))
        keys.append((start + close, shut, 'lin'))
        keys.append((start + close + hold, shut, 'lin'))
        keys.append((start + close + hold + 0.001, half, 'lin'))
        keys.append((start + close + hold + opening, {}, 'out'))
    return keys


# The blinks (the face layer picks one at random every 2.2 to 5.5 seconds, about one in five a double).
BLINKS = {
    'blink': blink_keys([(0.0, 0.08, 0.04, 0.13)]),
    'blink_double': blink_keys([(0.0, 0.07, 0.03, 0.11), (0.36, 0.07, 0.03, 0.13)]),
    'blink_slow': blink_keys([(0.0, 0.19, 0.17, 0.30)]),
}
for blink_name, blink_key_list in BLINKS.items():
    EXPRESSIONS[blink_name] = Expression(blink_name, blink_key_list, still=0)


class FaceClip:
    """A face clip to write: the expression [name] at 60 frames a second."""

    def __init__(self, name):
        self.name = name
        self.expression = EXPRESSIONS[name]
        self.frames = int(math.ceil(self.expression.seconds * 60.0))


# The face clips the app plays: res/raw/gallito_face_<name>.json.
FACE_CLIPS = [FaceClip(name) for name in ['blink', 'blink_double', 'blink_slow', 'squint', 'surprise',
                                          'surprise_quick', 'happy', 'happy_quick', 'happy_blush', 'wink', 'sleepy',
                                          'listen', 'curious', 'puff', 'chew', 'mouthful']]
