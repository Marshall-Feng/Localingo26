"""The loading clip: Gallito thinking while a model step runs (THINKING and WORKING).

What this file does: it rebuilds the designers' thinking clips (start, loop, end): his wing at his chin (their drawn
hand, brought in as a flat shape that replaces the wing), the raised brows (on the face rig's brows), and the thought
cloud with its three dots and two bubbles, kept as the designers drew them and placed beside his head.

How it fits: build.py lists CLIPS and bakes them.
"""
from clips.common import rebuild

# (The designers' brows move the face rig's brows: clips/common.py.)
THINKING = ['think_hand_shape', 'bubble_1_shade', 'bubble_1_shape', 'bubble_2_shade', 'bubble_2_shape', 'cloud_shade',
            'cloud_shape', 'dot_1_shape', 'dot_2_shape', 'dot_3_shape']

CLIPS = [
    rebuild('loading_thinking_start', imports=THINKING),
    rebuild('loading_thinking_loop', imports=THINKING, loop=True),
    rebuild('loading_thinking_end', imports=THINKING),
]
