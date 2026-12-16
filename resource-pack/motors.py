"""Original vehicle Foley. Mono sources at 22.05 kHz, without any recorded samples."""
from dataclasses import dataclass
from math import cos, exp, pi, sin, sqrt, tanh, tau
from random import Random

RATE = 22050
# The next grain starts after 12 Minecraft ticks at unit pitch. Tapered
# shoulders cover the join, even with a tick of network/scheduler jitter.
STEP, FADE = .60, .12


@dataclass(frozen=True)
class Motor:
    names: tuple[str, str]
    # Cylinder events per two revolutions, in crank degrees and relative exhaust pressure.
    pulses: tuple[tuple[int, float], ...]
    idle: int
    drive: int
    rev: int
    exhaust: int
    intake: int
    clatter: float
    horn: tuple[int, ...]


MOTORS = {
    # Smooth, muffled inline four.
    'sedan': Motor(('La berline', 'Sedan'), ((0, 1), (180, .91), (360, .96), (540, .88)),
                   800, 2000, 3200, 98, 395, .14, (410, 510)),
    # Offset twin with a distinct gap between pairs of exhaust beats.
    'motorbike': Motor(('La moto', 'Motorbike'), ((0, 1), (270, .89)),
                       1400, 3800, 6400, 168, 840, .42, (660,)),
    # Low, uneven diesel with sharp injector transients and a faint turbo.
    'van': Motor(('La camionnette', 'Van'), ((0, 1), (180, .78), (360, .91), (540, .82)),
                 800, 1600, 2400, 74, 275, 1.38, (295, 373)),
    # Cross-plane V8, one exhaust bank closer to the listener.
    'jeep': Motor(('Le 4×4', '4x4'), ((0, 1), (90, .43), (180, .39), (270, .97),
                                     (360, .55), (450, 1), (540, .9), (630, .43)),
                  600, 1800, 2800, 69, 222, .23, (344, 435)),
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


def combustion(motor, action, rng):
    exhaust = resonator(motor.exhaust, .009)
    pipe = resonator(motor.exhaust * 2.45, .005)
    intake = resonator(motor.intake, .002)
    valve = resonator(910, .002)
    crank = resonator(1570, .0014)
    rumble = resonator(122, .012)
    moving = action in ('drive', 'rev')
    rpm = getattr(motor, action) if moving else motor.idle
    angle = turbo = pressure = click = road = 0.
    # Offset the exhaust harmonics from the intake and vary muffling by throttle.
    induction = .24 if action == 'rev' else .18
    if motor is MOTORS['motorbike']:
        induction *= 1.65
    # Run in before the fade so the first sample already has an established rhythm.
    i, next_fire, period = 0, 0., 0
    for sample in range(-RATE // 8, round(RATE * (STEP + FADE))):
        t = sample / RATE
        rate = rpm * (1 + .012 * sin(tau * 3.3 * t) + .007 * sin(tau * 7.7 * t))
        starter = 0.
        if action == 'start':
            rate *= .29 + min(1., max(0., (t - .16) * 6)) * (1 + .43 * exp(-((t - .34) / .16)**2))
            starter = (sin(tau * (285*t + 130*t*t)) + rng.uniform(-.6, .6)) * max(0, 1 - t / .29)
        elif action == 'stop':
            rate *= max(0., 1 - 2.35*t)
        angle += rate * 6 / RATE
        shaft = angle * pi / 180
        tick = 0.
        if angle >= next_fire:
            pressure = motor.pulses[i][1] * rng.uniform(.87, 1.12)
            if action == 'start' and t < .17:
                pressure *= .23
            tick = click = pressure
            i = (i + 1) % len(motor.pulses)
            if not i:
                period += 1
            next_fire = period * 720 + motor.pulses[i][0] + rng.uniform(-2, 2)
        air = rng.uniform(-1, 1)
        impulse = pressure * (1 + .62 * air)
        # Falloff of the pressure wave is slower than the valve/injector tick.
        pressure *= .944
        click *= .977
        bass = exhaust(impulse) + .94 * pipe(impulse)
        rasp = intake(impulse + .8 * click * air + 1.2 * tick)
        rattle = valve(tick + .46 * click * air) + .62 * crank(click * air)
        value = tanh(.053 * bass + induction * rasp + motor.clatter * .36 * rattle)
        value += (.035 + motor.clatter * .19) * air * click
        if motor is MOTORS['jeep']:
            value += .28 * tanh(.45 * rasp + 1.5 * pressure)
        value += .35 * starter
        if moving:
            road = .84 * road + .16 * air
            value += .42 * road + .009 * rumble(air) + .029 * air
            # Gear mesh rises with the crank, while the exhaust cavity stays fixed.
            value += .075 * sin(shaft * 6) + .041 * sin(shaft * 12 + .45 * sin(shaft))
            if motor is MOTORS['van']:
                turbo += tau * (600 + rate * .37) / RATE
                value += .055 * sin(turbo)
        if sample >= 0:
            yield value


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
        source = combustion(MOTORS[name], action, rng)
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
