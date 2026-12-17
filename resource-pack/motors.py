"""Event labels, synthesized horns and metro. Recorded road engines are supplied as finished mono Ogg files."""
from dataclasses import dataclass
from math import cos, exp, pi, sin, sqrt, tanh, tau
from random import Random

RATE = 22050
# The metro plays a new grain every 12 ticks. Road engines use 24 ticks plus a 160 ms fade.
STEP, FADE = .60, .12


@dataclass(frozen=True)
class Motor:
    names: tuple[str, str]
    horn: tuple[int, ...]


MOTORS = {
    'sedan': Motor(('La berline', 'Sedan'), (410, 510)),
    'motorbike': Motor(('La moto', 'Motorbike'), (660,)),
    'van': Motor(('La camionnette', 'Van'), (295, 373)),
    'jeep': Motor(('Le 4×4', '4x4'), (344, 435)),
}
ACTIONS = {
    'idle': ('tourne au ralenti', 'idles'), 'drive': ('roule', 'drives'),
    'rev': ('accélère', 'revs'), 'horn': ('klaxonne', 'honks'),
    'start': ('démarre', 'starts'), 'stop': ('s’éteint', 'engine cuts out'),
}
METRO = {
    'idle': ('Ventilation de la rame', 'Train ventilation'),
    'start': ('Le métro démarre', 'Train departs'),
    'drive': ('Le métro roule', 'Train rolls'),
    'stop': ('Le métro freine', 'Train brakes'),
}


def events():
    for name, motor in MOTORS.items():
        for action, verbs in ACTIONS.items():
            yield name, action, tuple(f'{n} {v}' for n, v in zip(motor.names, verbs))
    for action, labels in METRO.items():
        yield 'metro', action, labels


def resonator(hz, decay):
    """Damped, fixed-frequency body resonance excited by the pressure pulses."""
    r = exp(-1 / (RATE * decay))
    a, b = 2 * r * cos(tau * hz / RATE), r * r
    gain = sin(tau * hz / RATE)
    last = prev = 0.

    def step(x):
        nonlocal last, prev
        last, prev = gain * x + a * last - b * prev, last
        return last
    return step


def train(action, rng):
    tunnel = resonator(78, .032)
    vent = resonator(285, .006)
    wheel = resonator(670, .006)
    phase = 0.
    for i in range(round(RATE * (STEP + FADE))):
        t = i / RATE
        speed = {'start': t / .72, 'stop': 1 - t / .72, 'idle': 0., 'drive': 1.}[action]
        phase += tau * (56 + 124 * speed) / RATE
        air = rng.uniform(-1, 1)
        # Cooling fans and motor harmonics, then paired wheel impacts at rail joints.
        fan = .019 * vent(air) + .031 * air + .12 * sin(tau * 100 * t)
        traction = sin(phase) + .42 * sin(2 * phase) + .24 * sin(5 * phase) + .18 * sin(8 * phase)
        joint = exp(-48 * (t % .3)) + .7 * exp(-48 * ((t - .078) % .3))
        value = fan + speed * (.18 * traction + .014 * tunnel(air) + .085 * joint * wheel(air))
        if action == 'stop':
            value += (.39 * air + .12 * sin(tau * (1250*t - 154*t*t))) * sin(pi*t/.72)**2
        yield value


def honk(motor, rng):
    for i in range(round(RATE * .46)):
        t = i / RATE
        # Independently vibrating diaphragms, with a slight pitch sag at release.
        phase = tau * (t - .0006 * exp(-t * 85) - .24 * max(0, t - .35)**2)
        yield sum(sin(phase*f) + .66*sin(phase*f*2) + .33*sin(phase*f*3)
                  for f in motor.horn) + .052 * rng.uniform(-1, 1)


def samples(name, action):
    rng = Random(f'{name}.{action}')
    if name == 'metro':
        source = train(action, rng)
    elif action == 'horn':
        source = honk(MOTORS[name], rng)
    else:
        raise ValueError(f"Recorded engine sound: {name}/{action}")
    raw = list(source)
    # Centre, match the perceived level of successive grains, and reserve room for overlaps.
    dc = sum(raw) / len(raw)
    rms = sqrt(sum((x - dc)**2 for x in raw) / len(raw))
    gain = (.30 if action == 'horn' else .216) / rms
    attack = .015 if action in ('start', 'horn') else FADE
    release = .055 if action == 'horn' else FADE
    for i, x in enumerate(raw):
        fade = min(1., i / (RATE * attack), (len(raw) - i - 1) / (RATE * release))
        yield round(32767 * .79 * tanh(gain * (x - dc)) * sin(pi * .5 * fade)**1.55)
