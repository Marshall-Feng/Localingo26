"""The avatar clips: Gallito in his disc (idle, long idle, wave, drop-in, talk, listen, confused).

What this file does: each clip rebuilds the designers' clip of the same name (their acting and timing, re-targeted on
the 3D rig: clips/common.py) and adds what the 3D rig can do. Every clip starts and ends on the pose its mood chain
expects (the rest pose, or the loop's pose), so the moods chain without a seam; a loop's last frame is its first.

How it fits: build.py lists CLIPS and bakes them.
"""
from clips.common import rebuild

# Confused: the question mark; it floats by his head, so it rides his body. (The designers' brows move the face rig's
# brows: clips/common.py.)
CONFUSED = ['q_shade', 'q_mark']
QUESTION_MARK = {'q_shade': 'body', 'q_mark': 'body'}

CLIPS = [
    rebuild('avatar_idle_loop', loop=True),
    rebuild('avatar_idle_long', loop=True),
    rebuild('avatar_wave'),
    rebuild('avatar_dropin', imports=['feather', 'feather_rachis']),
    rebuild('avatar_talk_start'),
    rebuild('avatar_talk_loop', loop=True),
    rebuild('avatar_talk_end'),
    rebuild('listen_avatar_start', imports=['fx_pop']),
    rebuild('listen_avatar_loop', loop=True),
    rebuild('listen_avatar_end', imports=['fx_pop']),
    rebuild('avatar_confused_start', imports=CONFUSED, carry=QUESTION_MARK),
    rebuild('avatar_confused_loop', imports=CONFUSED, loop=True, carry=QUESTION_MARK),
    rebuild('avatar_confused_end', imports=CONFUSED, carry=QUESTION_MARK),
]
