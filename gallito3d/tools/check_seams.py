"""Check that Gallito's clips join without a jump.

What this file does: for every mood chain of the app (a start, a loop, an end; a loop played again and again; a
one-shot and the mood it settles into) it compares the last frame of one part with the first frame of the next and
prints the largest distance between the two pictures' points, in canvas pixels. A distance under a pixel is a seamless
join. It checks the designers' files too, for comparison.

    python3 gallito3d/tools/check_seams.py <folder of clips> [<folder of the designers' clips>]

How it fits: run it after build.py; it uses lottie_reader.py (a copy of the app's engine).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from lottie_reader import Comp  # noqa: E402

# (first part, next part): the joins the app plays (GallitoMood.kt).
JOINS = []
for mood in ('avatar_talk', 'avatar_confused', 'listen_avatar', 'emotion_happy', 'emotion_cheer', 'emotion_clap',
             'emotion_joytears', 'loading_thinking'):
    JOINS.append((mood + '_start', mood + '_loop'))
    JOINS.append((mood + '_loop', mood + '_loop'))
    JOINS.append((mood + '_loop', mood + '_end'))
for loop in ('emotion_sad_loop_light', 'emotion_sad_loop_strong'):
    JOINS.append(('emotion_sad_start', loop))
    JOINS.append((loop, loop))
    JOINS.append((loop, 'emotion_sad_end'))
JOINS += [('avatar_idle_loop', 'avatar_idle_loop'), ('avatar_idle_long', 'avatar_idle_long'),
          ('avatar_dropin', 'avatar_wave'), ('avatar_wave', 'avatar_idle_loop'),
          ('emotion_mindblown', 'avatar_idle_loop')]
# His own moves on the Living stage (clips/stage.py; the designers have no such files): a turn into the walk, the walk
# again and again, a turn back; dozing off, sleeping, waking; and every one-shot back to back (each starts and ends
# at rest).
for side in ('left', 'right'):
    JOINS.append(('stage_walk_%s_in' % side, 'stage_walk_%s' % side))
    JOINS.append(('stage_walk_%s' % side, 'stage_walk_%s' % side))
    JOINS.append(('stage_walk_%s' % side, 'stage_walk_%s_out' % side))
    JOINS.append(('stage_walk_%s_out' % side, 'stage_peck'))
JOINS += [('stage_doze_off', 'stage_sleep'), ('stage_sleep', 'stage_sleep'), ('stage_sleep', 'stage_wake'),
          ('stage_wake', 'stage_look_left'), ('stage_look_left', 'stage_look_right'),
          ('stage_look_right', 'stage_peck'), ('stage_peck', 'stage_preen'), ('stage_preen', 'stage_doze_off'),
          ('stage_hop', 'stage_look_left'), ('stage_look_left', 'stage_hop')]
# The plays with the cards (clips/play.py): landing (stand, jump, the flight's flap, fall, plop, stand), leaning (rise,
# loop, leave)
# and digging (stand, dig, stand).
JOINS += [('play_stand', 'play_jump'), ('play_jump', 'flight_flap'), ('flight_flap', 'play_fall'),
          ('play_fall', 'play_plop'), ('play_plop', 'play_stand'), ('play_stand', 'play_stand'),
          ('play_lean_rise', 'play_lean_loop'), ('play_lean_loop', 'play_lean_loop'),
          ('play_lean_loop', 'play_lean_leave'), ('play_stand', 'play_dig'), ('play_dig', 'play_stand'),
          ('play_stand', 'play_dig_right'), ('play_dig_right', 'play_stand')]
# The worm snack (clips/bug.py; BugMove.kt plays them): from the idle loop, wait, notice, steps (or chasing hops),
# the catch, the chew, the gulp (or the stand, when the moment ends early), the hops home, and back to the idle loop.
# A step and a chasing hop end ahead of where they start (the app carries him on): those joins show the distance.
JOINS += [('avatar_idle_loop', 'bug_wait'), ('bug_wait', 'bug_notice'), ('bug_notice', 'bug_step'),
          ('bug_step', 'bug_step'), ('bug_step', 'bug_chase_hop'), ('bug_chase_hop', 'bug_chase_hop'),
          ('bug_chase_hop', 'bug_pounce'), ('bug_step', 'bug_pounce'), ('bug_pounce', 'bug_chew'),
          ('bug_chew', 'bug_gulp'), ('bug_step', 'bug_stand'), ('bug_stand', 'bug_hop'), ('bug_stand', 'bug_hop_on'),
          ('bug_gulp', 'bug_hop'), ('bug_gulp', 'bug_hop_on'), ('bug_hop_on', 'bug_hop'), ('bug_hop', 'avatar_idle_loop')]
# The perch shows (clips/idle.py; StageGallito plays them in place of a small idle): each starts and ends at rest,
# like the stage's one-shots (the idle loop is on another canvas, so they are checked against those).
for show in ('idle_yawn', 'idle_shake', 'idle_balance', 'idle_nod', 'idle_sneeze', 'idle_hum'):
    JOINS.append(('stage_peck', show))
    JOINS.append((show, 'stage_look_left'))
# The distractions (clips/critters.py; CritterMove.kt plays them): each from the rest pose and back to it (a peck
# starts and ends there, on the same canvas); the tail chase goes on to the dizzy pieces, which join on DIZZY_POSE.
for critter in ('critter_butterfly', 'critter_leaf', 'critter_ladybug', 'critter_bubble'):
    JOINS.append(('stage_peck', critter))
    JOINS.append((critter, 'stage_peck'))
JOINS += [('stage_peck', 'critter_tail'), ('critter_tail', 'dizzy'), ('dizzy', 'dizzy_shake_off'),
          ('dizzy_shake_off', 'stage_peck')]
# His reactions to the learner (clips/react.py; the moves of view/core/Reactions.kt play them): the wing-five (up, the wait, the five or
# the one he gives himself), the toss, the notes (in, held, writing, out), the welcome (the peek starts hidden behind
# his card, so only its end joins), the giggle and the spin (it joins the shared dizzy pieces); each from and back to the rest pose (the
# idle loop is on the avatar canvas, so the stage's peck, which starts and ends at rest, stands for it here).
JOINS += [('stage_peck', 'react_five_up'), ('react_five_up', 'react_five_wait'),
          ('react_five_wait', 'react_five_wait'), ('react_five_wait', 'react_five_slap'),
          ('react_five_wait', 'react_five_self'), ('react_five_slap', 'stage_peck'),
          ('react_five_self', 'stage_peck'), ('stage_peck', 'react_toss'), ('react_toss', 'stage_peck'),
          ('stage_peck', 'react_notes_start'), ('react_notes_start', 'react_notes_hold'),
          ('react_notes_hold', 'react_notes_hold'), ('react_notes_hold', 'react_notes_write'),
          ('react_notes_write', 'react_notes_write'), ('react_notes_write', 'react_notes_hold'),
          ('react_notes_write', 'react_notes_end'), ('react_notes_hold', 'react_notes_end'),
          ('react_notes_end', 'stage_peck'), ('react_peek', 'react_hop_up'), ('react_hop_up', 'react_hello'),
          ('react_hello', 'stage_peck'), ('stage_peck', 'react_giggle'), ('react_giggle', 'stage_peck'),
          ('stage_peck', 'react_spin'), ('react_spin', 'dizzy')]
# The hint "Peek, then lift" (clips/react.py): the peek over the key, the calm wait, the duck, and the hop-up onto his
# perch from behind his card (the move between the key and his card is hidden, but the pieces join all the same).
JOINS += [('hint_peek', 'hint_wait'), ('hint_wait', 'hint_wait'), ('hint_wait', 'hint_duck'), ('hint_peek', 'hint_duck'),
          ('hint_duck', 'react_hop_up'), ('hint_peek', 'react_hop_up')]

# The playful extras (clips/playful.py; KnockMove, TugMove and CrowMove play them from his perch): each starts and ends
# at rest, checked against the stage's one-shots (the idle loop is on another canvas); the tug also joins the hop that
# takes him to his spot and home.
for extra in ('playful_knock', 'playful_tug', 'playful_crow'):
    JOINS.append(('stage_peck', extra))
    JOINS.append((extra, 'stage_look_left'))
JOINS += [('stage_hop', 'playful_tug'), ('playful_tug', 'stage_hop')]


def shapes(comp, frame):
    """The shapes drawn at [frame], by name (their layer name and color; a part drawn twice keeps its first): their
    points and opacity."""
    result = {}
    for op in comp.frame(frame):
        key = (op['layer'], tuple(round(c, 3) for c in op['color']))
        if key in result:
            continue
        points = []
        for path_points, closed in op['paths']:
            points.extend(path_points)
        result[key] = (points, op['alpha'])
    return result


def gap(folder, first, second):
    """(largest distance, shape) between the last frame of clip [first] and the first frame of clip [second]: shapes
    of the same name are compared point by point; a shape that shows (opacity over 5 percent) in one picture only
    counts as a jump. None when the two clips have other canvases, 'no file' when a file is missing."""
    first_path = os.path.join(folder, 'gallito_%s.json' % first)
    second_path = os.path.join(folder, 'gallito_%s.json' % second)
    if not os.path.exists(first_path) or not os.path.exists(second_path):
        return 'no file'
    a = Comp(first_path)
    b = Comp(second_path)
    if a.w != b.w:
        return None
    end = shapes(a, a.op - a.ip - 0.001)
    start = shapes(b, 0.0)
    worst = (0.0, '')
    for key in set(end) | set(start):
        if key not in end or key not in start:
            alone = end.get(key, start.get(key))
            if alone[1] > 0.05:
                worst = max(worst, (999.0, key[0] + ' (only one side)'))
            continue
        points_end, alpha_end = end[key]
        points_start, alpha_start = start[key]
        if len(points_end) != len(points_start):
            worst = max(worst, (999.0, key[0] + ' (other outline)'))
            continue
        distance = 0.0
        for (x1, y1), (x2, y2) in zip(points_end, points_start):
            distance = max(distance, abs(x1 - x2), abs(y1 - y2))
        worst = max(worst, (distance, key[0]))
    return worst


def main():
    folders = sys.argv[1:]
    print('%-58s ' % 'join' + ' '.join('%24s' % os.path.basename(os.path.normpath(f)) for f in folders))
    for first, second in JOINS:
        values = []
        for folder in folders:
            value = gap(folder, first, second)
            if value == 'no file':
                values.append('%24s' % '(no file)')
            elif value is None:
                values.append('%24s' % '(other canvas)')
            else:
                values.append('%7.2f %-16s' % (value[0], value[1][:16]))
        print('%-58s ' % ('%s -> %s' % (first, second)) + ' '.join(values))


if __name__ == '__main__':
    main()
