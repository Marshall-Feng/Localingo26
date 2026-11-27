"""The emotion clips: Gallito's whole body, without his disc (happy, cheer, clap, joy tears, sad, mind blown).

What this file does: each clip rebuilds the designers' clip of the same name (their acting and timing, re-targeted on
the 3D rig, with the 3D layer that follows it: clips/common.py). Their effects (stars, dust, the clap's pops, the drops
of joy) are brought in as flat shapes that keep their motion and sit in front of Gallito.

How it fits: build.py lists CLIPS and bakes them.
"""
from clips.common import rebuild


def wings_forward(pose, frame):
    """The sad moods: as the wings rise to cover his face they also come forward, in front of his beak (the
    designers' wings cover the face; in 3D they must be nearer than the beak to do so). They do not swing toward the
    viewer as other raised wings do: that would narrow them and uncover the face. The right wing comes a little
    nearer than the left, so it always lies over the left wing (with the patch between them), as the designers
    layered them."""
    for side in ('L', 'R'):
        raised = min(1.0, abs(pose.get('wing_%s.rz' % side)) / 120.0)
        forward = WING_FORWARD[side]
        pose.add('wing_%s.z' % side, -forward * raised)
        pose.set('wing_%s.ry' % side, 0.0)


# How far each wing comes forward when fully raised (canvas pixels).
WING_FORWARD = {'L': 150.0, 'R': 190.0}


# The effects of each mood, as the designers' layer names (a clip brings in those it has).
JOY_STARS = ['joy_1_shape', 'joy_2_shape', 'joy_3_shape', 'joy_4_shape']
DUST = ['dust_L_shape', 'dust_R_shape']
CLAP_POPS = ['fx_pop', 'fx_pop_b']
JOY_DROPS = ['sweat_1_drop', 'sweat_1_hi', 'sweat_2_drop', 'sweat_2_hi', 'sweat_1_drop_b', 'sweat_1_hi_b',
             'sweat_2_drop_b', 'sweat_2_hi_b']

# The sad moods: the wing patch that closes the gap between his wings over his face; it lies just behind the right
# wing, as in the designers' layers.
SAD = ['wing_R_gap']
SAD_DEPTHS = {'wing_R_gap': ('wing_R', [656.0, 700.0, -95.0], 15.0)}
# The mind-blown gag: his opened head and its cap, the explosion, the steam, the sparks, the spiral eyes.
MIND_BLOWN = ['body_open', 'cap_collar_back', 'cap_shell', 'cap_collar', 'capcomb', 'squeeze_L', 'squeeze_R',
              'spiral_L_shape', 'spiral_R_shape', 'sweat_1_drop', 'sweat_1_hi', 'sweat_2_drop', 'sweat_2_hi',
              'stem_out', 'stem_mid', 'stem_core', 'mush_out', 'mush_mid', 'mush_core', 'ring_shape', 'flash_shape',
              'spark_1_shape', 'spark_2_shape', 'spark_3_shape', 'spark_4_shape', 'feather_1_shape',
              'feather_2_shape', 'feather_3_shape', 'poof_L_shape', 'poof_R_shape', 'wisp_1_shape', 'wisp_2_shape',
              'steam_1_back_shape', 'steam_1_shape', 'steam_2_back_shape', 'steam_2_shape', 'steam_3_back_shape',
              'steam_3_shape', 'steam_4_back_shape', 'steam_4_shape', 'steam_5_back_shape', 'steam_5_shape',
              'steam_6_back_shape', 'steam_6_shape', 'steam_7_back_shape', 'steam_7_shape']

CLIPS = [
    rebuild('emotion_happy_start', imports=JOY_STARS + DUST),
    rebuild('emotion_happy_loop', imports=JOY_STARS + DUST, loop=True),
    rebuild('emotion_happy_end', imports=JOY_STARS + DUST),
    rebuild('emotion_cheer_start', imports=JOY_STARS),
    rebuild('emotion_cheer_loop', imports=JOY_STARS, loop=True),
    rebuild('emotion_cheer_end', imports=JOY_STARS),
    rebuild('emotion_clap_start', imports=CLAP_POPS),
    rebuild('emotion_clap_loop', imports=CLAP_POPS, loop=True),
    rebuild('emotion_clap_end', imports=CLAP_POPS),
    rebuild('emotion_joytears_start', imports=JOY_DROPS),
    rebuild('emotion_joytears_loop', imports=JOY_DROPS, loop=True),
    rebuild('emotion_joytears_end', imports=JOY_DROPS),
    rebuild('emotion_sad_start', wings_forward, imports=SAD, depths=SAD_DEPTHS),
    rebuild('emotion_sad_loop_light', wings_forward, imports=SAD, loop=True, depths=SAD_DEPTHS),
    rebuild('emotion_sad_loop_strong', wings_forward, imports=SAD, loop=True, depths=SAD_DEPTHS),
    rebuild('emotion_sad_end', wings_forward, imports=SAD, depths=SAD_DEPTHS),
    rebuild('emotion_mindblown', imports=MIND_BLOWN, depths={'body_open': ('body', [500.0, 620.0, 0.0], 0.5)}),
]
